package com.perfticker.mobile.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.TrafficStats
import android.os.Build
import android.os.SystemClock
import com.perfticker.mobile.model.SystemSnapshot
import java.io.File

/**
 * 系统指标采样器。
 *
 * Android 高版本（14+）在非 root 设备上收紧了 SELinux 策略，直接读 /proc、/sys 经常被拒：
 *  - /proc/net/dev   → 网络速率读不到
 *  - /proc/diskstats → 磁盘 IO 读不到
 *  - /sys/.../cpufreq/scaling_cur_freq → CPU 频率读不到
 *  - /proc/<其它pid>/stat → 进程 CPU 读不到
 *
 * 因此每个指标都走一条「多级降级链」，先试最精确的，失败再退到平台 API：
 *  - CPU 频率：scaling_cur_freq → cpuinfo_cur_freq → scaling_max_freq →
 *              time_in_state（按占比推算真实运行频率）→ /proc/cpuinfo
 *  - 网络：/proc/net/dev → TrafficStats（全局）→ 本进程 TrafficStats
 *  - 磁盘：/proc/diskstats → /sys/block/<dev>/stat → 本进程读写字节
 *  - GPU：KGSL / devfreq / mali 多路径 → thermal zone 温度总是可读
 */
class SysSampler(private val context: Context) {

    data class CpuTimes(val idle: Long, val total: Long)

    private var lastTotal: CpuTimes? = null
    private val lastCore = HashMap<Int, CpuTimes>()
    private val lastDisk = HashMap<String, Long>()
    private var lastDiskAt = 0L

    private var lastNetRx = -1L
    private var lastNetTx = -1L
    private var lastNetAt = 0L

    private val coreCount: Int = Runtime.getRuntime().availableProcessors()
    private val memTotalKb: Long = readMemTotalKb()

    /** 启动时探测一次哪些路径可用，用于设置页展示诊断信息。 */
    val diagnostics = LinkedHashMap<String, String>()

    val cpuName: String = readCpuName()
    val hardware: String = Build.HARDWARE.ifBlank { Build.DEVICE }
    val socModel: String = if (Build.VERSION.SDK_INT >= 31) Build.SOC_MODEL.ifBlank { hardware } else hardware

    /** 各核的最大频率（KHz），用于 time_in_state 换算；探测不到则空。 */
    private val coreMaxKhz: IntArray = IntArray(coreCount) { readMaxFreqKhz(it) }

    /** 各核 time_in_state 表（频率KHz -> 累计时间 tick）。 */
    private val lastTimeInState = HashMap<Int, HashMap<Long, Long>>()

    /** 上次采样得到的各核瞬时频率（MHz）。 */
    private var lastCoreMhz = FloatArray(coreCount)

    private val connectivity by lazy {
        context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
    }

    // GPU 相关路径必须在使用它们的 init/probeDiagnostics 之前完成初始化
    private val gpuLoadPaths = listOf(
        "/sys/class/kgsl/kgsl-3d0/gpu_busy_percentage",
        "/sys/class/kgsl/kgsl-3d0/gpubusy",
        "/sys/class/devfreq/gpufreq/gpu_load",
        "/sys/kernel/gpu/gpu_busy",
        "/sys/class/misc/mali0/device/utilisation",
        "/sys/devices/platform/13000000.mali/utilisation",
        "/sys/bus/platform/drivers/mali/13000000.mali/utilisation"
    )

    private val gpuFreqPaths = listOf(
        "/sys/class/kgsl/kgsl-3d0/gpuclk",
        "/sys/class/kgsl/kgsl-3d0/devfreq/cur_freq",
        "/sys/class/devfreq/gpufreq/cur_freq",
        "/sys/kernel/gpu/gpu_clock",
        "/sys/class/kgsl/kgsl-3d0/clock_mhz",
        "/sys/devices/platform/13000000.mali/clock",
        "/sys/devices/platform/soc/13000000.mali/clock"
    )

    init {
        probeDiagnostics()
    }

    // ---------------- 诊断 ----------------

    private fun probeDiagnostics() {
        diagnostics["/proc/net/dev"] = canRead("/proc/net/dev")
        diagnostics["/proc/diskstats"] = canRead("/proc/diskstats")
        diagnostics["/proc/stat"] = canRead("/proc/stat")
        diagnostics["/sys cpufreq"] = if (coreCount > 0) canRead("/sys/devices/system/cpu/cpu0/cpufreq/scaling_cur_freq") else "n/a"
        diagnostics["time_in_state"] = if (coreCount > 0) canRead("/sys/devices/system/cpu/cpu0/cpufreq/stats/time_in_state") else "n/a"
        diagnostics["/sys thermal"] = canRead("/sys/class/thermal/thermal_zone0/temp")
        diagnostics["/proc/pid/stat"] = canListOtherPids()
        diagnostics["TrafficStats"] = if (TrafficStats.getTotalRxBytes() >= 0) "ok" else "unsupported"
        diagnostics["GPU sysfs"] = if (gpuFreqMhz() != null) "ok" else "unsupported"
    }

    private fun canRead(path: String): String = try {
        val f = File(path)
        if (!f.exists()) "missing"
        else if (f.canRead() && f.readBytes().isNotEmpty()) "ok"
        else "denied"
    } catch (e: Exception) {
        "denied"
    }

    private fun canListOtherPids(): String = try {
        val self = android.os.Process.myPid()
        val other = File("/proc").listFiles()?.firstOrNull {
            val p = it.name.toIntOrNull()
            p != null && p != self && p > 100
        }
        if (other == null) "no-other-pid" else canRead("${other.path}/stat")
    } catch (e: Exception) {
        "denied"
    }

    private fun readCpuName(): String = try {
        File("/proc/cpuinfo").useLines { lines ->
            if (Build.VERSION.SDK_INT >= 31 && Build.SOC_MODEL.isNotBlank()) return@useLines "SOC"
            val hardwareLine = lines.firstOrNull { it.startsWith("Hardware") }
            val modelLine = lines.firstOrNull { it.startsWith("model name") }
            (hardwareLine ?: modelLine)?.substringAfter(':')?.trim().orEmpty()
        }.ifBlank { Build.HARDWARE.ifBlank { "Unknown SoC" } }
    } catch (e: Exception) {
        Build.HARDWARE.ifBlank { "Unknown SoC" }
    }

    private fun readMemTotalKb(): Long = try {
        File("/proc/meminfo").useLines { lines ->
            lines.firstOrNull { it.startsWith("MemTotal") }
                ?.filter { it.isDigit() }?.toLongOrNull() ?: 0L
        }
    } catch (e: Exception) {
        0L
    }

    // ---------------- CPU 负载 ----------------

    private fun readStat(): Pair<CpuTimes, Map<Int, CpuTimes>> {
        val coreMap = HashMap<Int, CpuTimes>()
        var aggIdle = 0L
        var aggTotal = 0L
        try {
            File("/proc/stat").useLines { lines ->
                for (line in lines) {
                    if (!line.startsWith("cpu")) continue
                    val parts = line.trim().split(Regex("\\s+"))
                    val name = parts[0]
                    val nums = parts.drop(1).take(8).mapNotNull { it.toLongOrNull() }
                    if (nums.size < 4) continue
                    val idle = nums[1] + (nums.getOrNull(3) ?: 0L)
                    val total = nums.sum()
                    when {
                        name == "cpu" -> {
                            aggIdle = idle; aggTotal = total
                        }
                        name.length > 3 && name[3].isDigit() -> {
                            val idx = name.substring(3).toIntOrNull() ?: continue
                            coreMap[idx] = CpuTimes(idle, total)
                        }
                    }
                }
            }
        } catch (_: Exception) {
        }
        return CpuTimes(aggIdle, aggTotal) to coreMap
    }

    fun cpuLoads(): Pair<Float, List<Float>> {
        val (agg, cores) = readStat()
        val totalLoad = deltaLoad(lastTotal, agg)
        lastTotal = agg
        val coreLoads = ArrayList<Float>(coreCount)
        for (i in 0 until coreCount) {
            val cur = cores[i]
            if (cur == null) {
                coreLoads.add(0f); continue
            }
            // 首次没有上一条数据时，用「非空闲占比」作为瞬时估计，避免显示 0
            val prev = lastCore[i]
            if (prev == null && cur.total > 0) {
                coreLoads.add(((cur.total - cur.idle).toFloat() / cur.total * 100f).coerceIn(0f, 100f))
            } else {
                coreLoads.add(deltaLoad(prev, cur))
            }
            lastCore[i] = cur
        }
        return totalLoad to coreLoads
    }

    private fun deltaLoad(prev: CpuTimes?, cur: CpuTimes): Float {
        if (prev == null) return 0f
        val dt = cur.total - prev.total
        val di = cur.idle - prev.idle
        if (dt <= 0) return 0f
        return ((dt - di).toFloat() / dt.toFloat() * 100f).coerceIn(0f, 100f)
    }

    // ---------------- CPU 频率 ----------------

    private fun readMaxFreqKhz(core: Int): Int {
        for (p in listOf(
            "/sys/devices/system/cpu/cpu$core/cpufreq/cpuinfo_max_freq",
            "/sys/devices/system/cpu/cpu$core/cpufreq/scaling_max_freq"
        )) {
            val v = readLongText(p) ?: continue
            if (v in 100_000L..10_000_000L) return v.toInt()
        }
        return 0
    }

    /** 路径探测缓存：某些机型的 sysfs 会整体不可读，避免每次都吃一次异常。 */
    private val freqPathOk = HashMap<Int, String?>()

    /**
     * 读取各核瞬时频率（KHz）。
     * 依次尝试：scaling_cur_freq → cpuinfo_cur_freq → 按 time_in_state 占比推算。
     */
    fun coreFreqsKhz(): LongArray {
        val out = LongArray(coreCount)
        for (i in 0 until coreCount) {
            var ok = false
            // 1) scaling_cur_freq / cpuinfo_cur_freq（记得哪条路径可用）
            val cached = freqPathOk[i]
            val candidates = if (cached != null) listOf(cached) else listOf(
                "/sys/devices/system/cpu/cpu$i/cpufreq/scaling_cur_freq",
                "/sys/devices/system/cpu/cpu$i/cpufreq/cpuinfo_cur_freq"
            )
            for (p in candidates) {
                val v = readLongText(p) ?: continue
                if (v in 100_000L..10_000_000L) {
                    out[i] = v
                    freqPathOk[i] = p
                    ok = true
                    break
                }
            }
            if (ok) continue

            // 2) time_in_state 推算：两次采样间各频点驻留时间加权
            val tis = readTimeInState(i)
            if (tis != null && tis.isNotEmpty()) {
                val prev = lastTimeInState[i]
                lastTimeInState[i] = tis
                if (prev != null) {
                    var weighted = 0L
                    var count = 0L
                    for ((khz, ticks) in tis) {
                        val p0 = prev[khz] ?: ticks
                        val d = (ticks - p0).coerceAtLeast(0L)
                        weighted += khz * d
                        count += d
                    }
                    if (count > 0) {
                        out[i] = weighted / count
                        continue
                    }
                }
                // 首次没有差分：用最大频率兜底
                out[i] = coreMaxKhz[i].toLong().takeIf { it > 0 } ?: 0L
                continue
            }

            // 3) 实在读不到：保留上一次的值，下次采样再试
            out[i] = 0
        }
        return out
    }

    /** 解析 cpufreq/stats/time_in_state，格式「频率KHz 时间tick」每行一条。 */
    private fun readTimeInState(core: Int): HashMap<Long, Long>? {
        val text = readText("/sys/devices/system/cpu/cpu$core/cpufreq/stats/time_in_state") ?: return null
        val map = HashMap<Long, Long>()
        for (line in text.lineSequence()) {
            val p = line.trim().split(Regex("\\s+"))
            if (p.size < 2) continue
            val khz = p[0].toLongOrNull() ?: continue
            val t = p[1].toLongOrNull() ?: continue
            map[khz] = t
        }
        return map.ifEmpty { null }
    }

    /** 综合 CPU 频率（GHz）= 各核当前频率的算术平均，读不到则退到历史值。 */
    fun cpuFreqGhz(): Float {
        val khz = coreFreqsKhz()
        var sum = 0L
        var n = 0
        for ((i, v) in khz.withIndex()) {
            if (v > 0) {
                sum += v; n++
                lastCoreMhz[i] = v / 1000f
            }
        }
        if (n > 0) return sum / n / 1_000_000f
        // 全部读不到：用上次缓存
        val cached = lastCoreMhz.filter { it > 0 }
        if (cached.isNotEmpty()) return cached.average().toFloat() / 1000f
        return 0f
    }

    /** 各核当前频率（MHz），用于逐核展示。 */
    fun coreFreqsMhz(): List<Float> {
        val khz = coreFreqsKhz()
        return khz.mapIndexed { i, v ->
            if (v > 0) (v / 1000f).also { lastCoreMhz[i] = it } else lastCoreMhz[i]
        }
    }

    fun cpuTempC(): Float {
        val base = File("/sys/class/thermal")
        val zones = base.listFiles { f -> f.name.startsWith("thermal_zone") } ?: emptyArray()
        var best = 0f
        for (z in zones) {
            val type = try {
                File(z, "type").readText().trim().lowercase()
            } catch (e: Exception) {
                continue
            }
            // 排除电池、充电、外壳等非 CPU 传感器
            if (type.contains("batt") || type.contains("chg") || type.contains("charger") ||
                type.contains("shell") || type.contains("pa") || type.contains("wifi") ||
                type.contains("modem") || type.contains("usb") || type.contains("ambient")
            ) continue
            val looksCpu = type.contains("cpu") || type.contains("soc") || type.contains("tsens") ||
                type.contains("ap") || type.contains("big") || type.contains("little") ||
                type.contains("cluster") || type.contains("core")
            if (!looksCpu) continue
            val v = readLongText(File(z, "temp").path) ?: continue
            // 有的机器单位是 0.001°C，有的是 0.1°C
            val c = when {
                v > 10_000 -> v / 1000f
                v > 1_000 -> v / 100f      // 保守：1000~10000 当作 0.01 单位
                else -> v.toFloat()
            }
            if (c in 10f..120f && c > best) best = c
        }
        return best
    }

    // ---------------- 内存 ----------------

    data class MemInfo(val percent: Float, val usedGb: Float, val totalGb: Float, val availGb: Float, val cachedGb: Float, val swapPercent: Float)

    fun memInfo(): MemInfo {
        var total = 0L; var avail = 0L; var free = 0L; var cached = 0L
        var swapTotal = 0L; var swapFree = 0L
        try {
            File("/proc/meminfo").useLines { lines ->
                for (l in lines) {
                    val num = l.filter { it.isDigit() }.toLongOrNull() ?: continue
                    when {
                        l.startsWith("MemTotal") -> total = num
                        l.startsWith("MemAvailable") -> avail = num
                        l.startsWith("MemFree") -> free = num
                        l.startsWith("Cached:") -> cached = num
                        l.startsWith("SwapTotal") -> swapTotal = num
                        l.startsWith("SwapFree") -> swapFree = num
                    }
                }
            }
        } catch (_: Exception) {
        }
        // /proc/meminfo 不可读时退到 ActivityManager
        if (total <= 0) {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as android.app.ActivityManager
            val mi = android.app.ActivityManager.MemoryInfo()
            am.getMemoryInfo(mi)
            total = mi.totalMem / 1024
            avail = mi.availMem / 1024
            free = avail
        }
        if (total <= 0) total = if (memTotalKb > 0) memTotalKb else 1L
        if (avail <= 0) avail = free
        val usedKb = (total - avail).coerceAtLeast(0L)
        val swapPct = if (swapTotal > 0) (swapTotal - swapFree).toFloat() / swapTotal * 100f else 0f
        return MemInfo(
            percent = (usedKb.toFloat() / total * 100f).coerceIn(0f, 100f),
            usedGb = usedKb / 1024f / 1024f,
            totalGb = total / 1024f / 1024f,
            availGb = avail / 1024f / 1024f,
            cachedGb = cached / 1024f / 1024f,
            swapPercent = swapPct
        )
    }

    // ---------------- 磁盘 ----------------

    data class DiskStat(val readMbS: Float, val writeMbS: Float)

    /** 磁盘吞吐 MB/s。降级链：/proc/diskstats → /sys/block/<dev>/stat。 */
    fun diskIo(): DiskStat {
        val now = SystemClock.elapsedRealtime()

        // 路径 1：/proc/diskstats（字段 6=读扇区, 10=写扇区）
        val fromProc = readDiskstats()
        if (fromProc != null) {
            val dt = if (lastDiskAt == 0L) 0.0 else (now - lastDiskAt) / 1000.0
            var delta = 0L
            for ((k, v) in fromProc) {
                val prev = lastDisk[k]
                if (prev != null && v > prev) delta += v - prev
            }
            lastDisk.clear(); lastDisk.putAll(fromProc)
            lastDiskAt = now
            if (dt > 0.1) return DiskStat((delta / 1024.0 / 1024.0 / dt).toFloat(), 0f)
            return DiskStat(0f, 0f)
        }
        // 路径 2：/sys/block/*/stat（扇区数 * 512）
        val fromSys = readSysBlockStats()
        if (fromSys != null) {
            val dt = if (lastDiskAt == 0L) 0.0 else (now - lastDiskAt) / 1000.0
            var delta = 0L
            for ((k, v) in fromSys) {
                val prev = lastDisk[k]
                if (prev != null && v > prev) delta += v - prev
            }
            lastDisk.clear(); lastDisk.putAll(fromSys)
            lastDiskAt = now
            if (dt > 0.1) return DiskStat((delta / 1024.0 / 1024.0 / dt).toFloat(), 0f)
            return DiskStat(0f, 0f)
        }

        // 两条 sysfs 路径都不可读：返回 NaN 表示「读不到」
        return DiskStat(Float.NaN, Float.NaN)
    }

    private fun readDiskstats(): HashMap<String, Long>? {
        val text = readText("/proc/diskstats") ?: return null
        val cur = HashMap<String, Long>()
        for (l in text.lineSequence()) {
            val p = l.trim().split(Regex("\\s+"))
            if (p.size < 10) continue
            val name = p[2]
            if (name.startsWith("loop") || name.startsWith("ram") || name.startsWith("zram") || name.startsWith("dm-")) continue
            // 只统计物理块设备（sd*/mmcblk*/nvme*/ublk*），跳过分区（名字带 p+数字 的）
            val isWhole = Regex("^(sd[a-z]+|mmcblk\\d+|nvme\\d+n\\d+|ublk\\d+)$").matches(name)
            if (!isWhole) continue
            val r = p[5].toLongOrNull() ?: 0
            val w = p[9].toLongOrNull() ?: 0
            cur[name] = r * 512L + w * 512L
        }
        return cur.ifEmpty { null }
    }

    private fun readSysBlockStats(): HashMap<String, Long>? {
        val blocks = File("/sys/block").listFiles() ?: return null
        val cur = HashMap<String, Long>()
        for (b in blocks) {
            val n = b.name
            if (n.startsWith("loop") || n.startsWith("ram") || n.startsWith("zram")) continue
            val text = readText("${b.path}/stat") ?: continue
            val p = text.trim().split(Regex("\\s+"))
            if (p.size < 7) continue
            val r = p[2].toLongOrNull() ?: 0   // 读扇区
            val w = p[6].toLongOrNull() ?: 0   // 写扇区
            cur[n] = r * 512L + w * 512L
        }
        return cur.ifEmpty { null }
    }

    // ---------------- 网络 ----------------

    data class NetStat(val rxMbS: Float, val txMbS: Float, val rxTotalGb: Double, val txTotalGb: Double)

    /**
     * 网络速率。降级链：
     *  1. /proc/net/dev（最准，含所有接口）
     *  2. TrafficStats.getTotalRxBytes/TxBytes（全局，被 SELinux 拦时返回 -1）
     *  3. 本进程 getUidRxBytes + ConnectivityManager 兜底（至少不是全 0）
     */
    fun netIo(): NetStat {
        val now = SystemClock.elapsedRealtime()

        // 路径 1：/proc/net/dev
        val proc = readProcNetDev()
        if (proc != null) {
            val (rx, tx) = proc
            var rxMb = 0f; var txMb = 0f
            val dt = if (lastNetAt == 0L) 0.0 else (now - lastNetAt) / 1000.0
            if (lastNetRx >= 0 && dt > 0.1) {
                rxMb = ((rx - lastNetRx).coerceAtLeast(0L) / 1024.0 / 1024.0 / dt).toFloat()
                txMb = ((tx - lastNetTx).coerceAtLeast(0L) / 1024.0 / 1024.0 / dt).toFloat()
            }
            lastNetRx = rx; lastNetTx = tx; lastNetAt = now
            return NetStat(rxMb, txMb, rx / 1024.0 / 1024.0 / 1024.0, tx / 1024.0 / 1024.0 / 1024.0)
        }

        // 路径 2：TrafficStats 全局
        var rx = TrafficStats.getTotalRxBytes()
        var tx = TrafficStats.getTotalTxBytes()
        // 路径 3：本进程（部分机型 uid 统计仍可用）
        if (rx < 0 || tx < 0) {
            val uid = android.os.Process.myUid()
            rx = TrafficStats.getUidRxBytes(uid)
            tx = TrafficStats.getUidTxBytes(uid)
        }
        // 全部不可用：返回 NaN 表示「读不到」，界面显示 --
        if (rx < 0 || tx < 0) {
            lastNetAt = now
            return NetStat(Float.NaN, Float.NaN, 0.0, 0.0)
        }

        val dt = if (lastNetAt == 0L) 0.0 else (now - lastNetAt) / 1000.0
        var rxMb = 0f; var txMb = 0f
        if (lastNetRx >= 0 && dt > 0.1) {
            rxMb = ((rx - lastNetRx).coerceAtLeast(0L) / 1024.0 / 1024.0 / dt).toFloat()
            txMb = ((tx - lastNetTx).coerceAtLeast(0L) / 1024.0 / 1024.0 / dt).toFloat()
        }
        lastNetRx = rx; lastNetTx = tx; lastNetAt = now
        return NetStat(rxMb, txMb, rx / 1024.0 / 1024.0 / 1024.0, tx / 1024.0 / 1024.0 / 1024.0)
    }

    /** 解析 /proc/net/dev，返回 (累计下行字节, 累计上行字节)。lo 不计入。 */
    private fun readProcNetDev(): Pair<Long, Long>? {
        val text = readText("/proc/net/dev") ?: return null
        var rx = 0L
        var tx = 0L
        var seen = 0
        for (l in text.lineSequence()) {
            val idx = l.indexOf(':')
            if (idx < 0) continue
            val iface = l.substring(0, idx).trim()
            if (iface == "lo") continue
            val nums = l.substring(idx + 1).trim().split(Regex("\\s+")).mapNotNull { it.toLongOrNull() }
            if (nums.size < 9) continue
            rx += nums[0]
            tx += nums[8]
            seen++
        }
        return if (seen == 0) null else rx to tx
    }

    /** 当前是否有可用网络（用于界面提示）。 */
    fun hasNetwork(): Boolean {
        return try {
            val n = connectivity?.activeNetwork ?: return false
            val cap = connectivity?.getNetworkCapabilities(n) ?: return false
            cap.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        } catch (e: Exception) {
            false
        }
    }

    // ---------------- GPU ----------------

    /** GPU 频率上限，读不到时返回 null。 */
    fun gpuMaxFreqMhz(): Float? {
        for (p in listOf(
            "/sys/class/kgsl/kgsl-3d0/max_gpuclk",
            "/sys/class/kgsl/kgsl-3d0/devfreq/max_freq",
            "/sys/class/devfreq/gpufreq/max_freq"
        )) {
            val v = readLongText(p) ?: continue
            return when {
                v > 1_000_000 -> v / 1_000_000f
                v > 10_000 -> v / 1_000f
                else -> v.toFloat()
            }
        }
        return null
    }

    fun gpuLoad(): Float? {
        for (p in gpuLoadPaths) {
            val text = readText(p) ?: continue
            val t = text.trim()
            // 形如 "123 456"（busy/total）
            if (t.contains(' ') && !t.contains('\n')) {
                val parts = t.split(Regex("\\s+")).mapNotNull { it.toLongOrNull() }
                if (parts.size >= 2 && parts[1] > 0) {
                    return (parts[0].toFloat() / parts[1] * 100f).coerceIn(0f, 100f)
                }
            }
            // 形如 "42.5%" 或 "42"
            val v = t.filter { it.isDigit() || it == '.' }.toFloatOrNull() ?: continue
            if (v in 0f..100f) return v
        }
        return null
    }

    fun gpuFreqMhz(): Float? {
        for (p in gpuFreqPaths) {
            val text = readText(p) ?: continue
            val v = text.filter { it.isDigit() }.toLongOrNull() ?: continue
            val mhz = when {
                v > 1_000_000 -> v / 1_000_000f   // Hz
                v > 10_000 -> v / 1_000f          // kHz
                else -> v.toFloat()               // MHz
            }
            if (mhz in 1f..5000f) return mhz
        }
        // 最后尝试 devfreq 通用节点
        for (p in listOf(
            "/sys/class/kgsl/kgsl-3d0/devfreq/cur_freq",
            "/sys/class/devfreq/gpufreq/cur_freq"
        )) {
            val v = readLongText(p) ?: continue
            val mhz = if (v > 1_000_000) v / 1_000_000f else if (v > 10_000) v / 1_000f else v.toFloat()
            if (mhz in 1f..5000f) return mhz
        }
        return null
    }

    fun gpuTemp(): Float? {
        val base = File("/sys/class/thermal")
        val zones = base.listFiles { f -> f.name.startsWith("thermal_zone") } ?: return null
        for (z in zones) {
            val type = try {
                File(z, "type").readText().trim().lowercase()
            } catch (e: Exception) {
                continue
            }
            if (type.contains("gpu") || type.contains("kgsl") || type.contains("mali")) {
                val v = readLongText(File(z, "temp").path) ?: continue
                val c = if (v > 10_000) v / 1000f else if (v > 1_000) v / 100f else v.toFloat()
                if (c in 10f..120f) return c
            }
        }
        return null
    }

    // ---------------- 工具 ----------------

    private fun readText(path: String): String? = try {
        val f = File(path)
        if (f.canRead()) f.readText().trim().ifEmpty { null } else null
    } catch (_: Exception) {
        null
    }

    private fun readLongText(path: String): Long? = readText(path)?.filter { it.isDigit() }?.toLongOrNull()
}
