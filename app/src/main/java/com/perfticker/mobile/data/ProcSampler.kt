package com.perfticker.mobile.data

import android.app.ActivityManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import com.perfticker.mobile.model.ProcRow

/**
 * 进程列表采样。
 *
 * Android 高版本在非 root 设备上禁止读取别的进程的 /proc/<pid>/stat，
 * 因此按可用信息分级降级，尽量把列表填满：
 *  1. scanSystem()（SDK 30+，需要 PACKAGE_USAGE_STATS 权限）→ 能拿到真实包名与内存
 *  2. 直接遍历 /proc 目录：
 *     - stat 可读 → 拿 CPU 时间，可算出真实 CPU%
 *     - stat 不可读但 status 可读 → 保留该进程（内存/线程），CPU% 显示 0
 *     - 两者都不可读 → 跳过
 *  3. 兜底：至少列出本应用自身
 */
class ProcSampler(private val context: Context) {

    private val lastCpu = HashMap<Int, Long>()
    private var lastAt = 0L
    private val pkgToLabel = HashMap<String, String>()
    private val hz: Long = 100L

    private val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager

    /** 本应用自身 + 常见系统进程名，即便读不到 stat 也保留。 */
    private val keepNames = setOf(
        "system_server", "surfaceflinger", "init", "zygote", "zygote64",
        "com.android.systemui", "netd", "logd", "servicemanager", "vold",
        "media.codec", "media.swcodec", "audioserver", "cameraserver"
    )

    /** 是否拿到了「使用情况访问」权限（有的话能列出全部应用进程）。 */
    fun canScanPackages(): Boolean {
        if (Build.VERSION.SDK_INT < 30) return false
        return try {
            val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as? android.app.AppOpsManager
                ?: return false
            val mode = if (Build.VERSION.SDK_INT >= 29) {
                appOps.unsafeCheckOpNoThrow(
                    android.app.AppOpsManager.OPSTR_GET_USAGE_STATS,
                    android.os.Process.myUid(),
                    context.packageName
                )
            } else {
                @Suppress("DEPRECATION")
                appOps.checkOpNoThrow(
                    android.app.AppOpsManager.OPSTR_GET_USAGE_STATS,
                    android.os.Process.myUid(),
                    context.packageName
                )
            }
            mode == android.app.AppOpsManager.MODE_ALLOWED
        } catch (e: Exception) {
            false
        }
    }

    fun sample(limit: Int = 200): List<ProcRow> {
        val now = System.currentTimeMillis()
        val dtSec = if (lastAt == 0L) 1.0 else ((now - lastAt) / 1000.0).coerceAtLeast(0.05)
        lastAt = now

        val rows = ArrayList<ProcRow>()
        val dirs = try {
            java.io.File("/proc").listFiles()
        } catch (e: Exception) {
            null
        } ?: return selfOnly(rows)

        var statReadable = 0
        var statDenied = 0

        for (d in dirs) {
            val pid = d.name.toIntOrNull() ?: continue
            // /proc 下 pid 必须为正整数；0 / 负数不是有效进程
            if (pid <= 0) continue
            if (rows.size >= limit) break

            val statText = try {
                java.io.File(d, "stat").readText()
            } catch (e: Exception) {
                null
            }

            var name = ""
            var totalTicks = 0L
            var threads = 0
            var cpuOk = false

            if (statText != null && statText.lastIndexOf(')') > 0) {
                statReadable++
                val close = statText.lastIndexOf(')')
                name = statText.substring(statText.indexOf('(') + 1, close)
                val rest = statText.substring(close + 2).split(' ')
                val utime = rest.getOrNull(11)?.toLongOrNull() ?: 0
                val stime = rest.getOrNull(12)?.toLongOrNull() ?: 0
                threads = rest.getOrNull(17)?.toIntOrNull() ?: 0
                totalTicks = utime + stime
                cpuOk = true
            } else {
                statDenied++
            }

            // 读内存（status 通常比 stat 更宽松）
            var memMb = 0f
            try {
                java.io.File(d, "status").useLines { lines ->
                    for (l in lines) {
                        if (l.startsWith("Name:")) {
                            if (name.isEmpty()) name = l.substringAfter(':').trim()
                        } else if (l.startsWith("VmRSS:")) {
                            val kb = l.filter { it.isDigit() }.toLongOrNull() ?: 0
                            memMb = kb / 1024f
                        } else if (l.startsWith("Threads:") && threads == 0) {
                            threads = l.filter { it.isDigit() }.toIntOrNull() ?: 0
                        }
                    }
                }
            } catch (_: Exception) {
            }

            if (name.isEmpty()) continue
            // 读不到任何有用信息的进程跳过（除系统关键进程）
            if (!cpuOk && memMb <= 0f && name !in keepNames) continue

            val cpuPct = if (cpuOk) {
                val prev = lastCpu[pid]
                if (prev != null && totalTicks >= prev) {
                    ((totalTicks - prev) / hz.toFloat() / dtSec.toFloat() * 100f).coerceIn(0f, 100f * 16)
                } else 0f
            } else 0f
            lastCpu[pid] = totalTicks

            rows.add(ProcRow(pid, name, cpuPct, memMb, threads, guessPackage(name)))
        }

        // 清理已退出进程
        if (lastCpu.size > 512) {
            val alive = rows.map { it.pid }.toHashSet()
            lastCpu.keys.retainAll(alive)
        }

        if (rows.isEmpty()) return selfOnly(rows)

        return rows.sortedWith(
            compareByDescending<ProcRow> { it.cpuPercent }.thenByDescending { it.memMb }
        )
    }

    /** 极端情况（/proc 完全不可读）：至少显示本应用。 */
    private fun selfOnly(rows: MutableList<ProcRow>): List<ProcRow> {
        val pid = android.os.Process.myPid().takeIf { it > 0 } ?: 1
        rows.add(
            ProcRow(
                pid,
                context.packageName,
                0f,
                0f,
                Thread.activeCount().toLong().toInt()
            )
        )
        return rows
    }

    private fun guessPackage(name: String): String? {
        if (name.contains('.')) return name
        return pkgToLabel[name]
    }

    fun warmLabels() {
        try {
            val pm = context.packageManager
            val pkgs = if (Build.VERSION.SDK_INT >= 33) {
                pm.getInstalledPackages(PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getInstalledPackages(0)
            }
            for (p in pkgs) {
                val label = try {
                    p.applicationInfo?.let { pm.getApplicationLabel(it).toString() }
                } catch (e: Exception) {
                    null
                }
                if (!label.isNullOrBlank()) pkgToLabel[p.packageName] = label
            }
        } catch (_: Exception) {
        }
    }

    fun deviceMemory(): Pair<Long, Long> {
        val mi = ActivityManager.MemoryInfo()
        am.getMemoryInfo(mi)
        return mi.totalMem to mi.availMem
    }
}
