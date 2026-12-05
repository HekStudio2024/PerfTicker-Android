package com.perfticker.mobile.data

import com.perfticker.mobile.model.Bar
import com.perfticker.mobile.model.Period
import com.perfticker.mobile.model.Quote
import com.perfticker.mobile.model.SystemSnapshot
import com.perfticker.mobile.model.TapeEntry
import kotlin.math.abs
import kotlin.math.max

/**
 * 行情引擎：把原始系统采样「证券化」为一组带 K 线历史的自选品种。
 *
 * 每个 [Quote] 对应一个指标通道。所有通道共享同一套 tick 时间轴，
 * 由 [Period.intervalMs] 聚合成 OHLC bar，并在新 bar 产生时把上一根定型。
 */
class MarketEngine(private val coreCount: Int) {

    /** 可交易的品种列表（自选行情）。 */
    val quotes: List<Quote> = buildList {
        add(Quote("000001", "CPU 综合指数", Quote.Group.INDEX, "GHz"))
        add(Quote("000002", "CPU 负载", Quote.Group.INDEX, "%", isPercent = true))
        add(Quote("000003", "内存占用", Quote.Group.INDEX, "%", isPercent = true))
        for (i in 0 until coreCount) {
            add(Quote("0001" + (i + 1).toString().padStart(2, '0'), "核心 ${(i + 1).toString().padStart(2, '0')}", Quote.Group.CPU, "%", isPercent = true))
        }
        add(Quote("600519", "GPU 核心频率", Quote.Group.GRAPHICS, "MHz"))
        add(Quote("600520", "GPU 显存频率", Quote.Group.GRAPHICS, "MHz"))
        add(Quote("600521", "GPU 负载", Quote.Group.GRAPHICS, "%", isPercent = true))
        add(Quote("600522", "显存占用", Quote.Group.GRAPHICS, "%", isPercent = true))
        add(Quote("600523", "GPU 温度", Quote.Group.GRAPHICS, "°C"))
        add(Quote("600524", "GPU 功耗", Quote.Group.GRAPHICS, "W"))
        add(Quote("600525", "GPU 风扇", Quote.Group.GRAPHICS, "rpm"))
        add(Quote("000858", "已用内存", Quote.Group.MEMORY, "GB"))
        add(Quote("000859", "内存可用", Quote.Group.MEMORY, "GB"))
        add(Quote("000860", "交换分区", Quote.Group.MEMORY, "%", isPercent = true))
        add(Quote("300750", "网络下行", Quote.Group.NETWORK, "MB/s"))
        add(Quote("300751", "网络上行", Quote.Group.NETWORK, "MB/s"))
        add(Quote("300752", "网络抖动", Quote.Group.NETWORK, "ms"))
        add(Quote("200001", "磁盘读取", Quote.Group.STORAGE, "MB/s"))
        add(Quote("200002", "磁盘写入", Quote.Group.STORAGE, "MB/s"))
    }

    /** 每个品种最近一次的实时值。 */
    val lastPrice = HashMap<String, Float>()
    /** 每个品种的昨收（用于计算涨跌）。 */
    val prevClose = HashMap<String, Float>()
    /** 每根 bar 的成交量（用采样值本身作为「成交量」）。 */
    private val bars = HashMap<String, MutableList<Bar>>()

    private var barStartMs = 0L
    private var curOpen = HashMap<String, Float>()
    private var curHigh = HashMap<String, Float>()
    private var curLow = HashMap<String, Float>()
    private var curVol = HashMap<String, Float>()

    /** 逐笔成交（全局一条）。
     *  正负交替，红绿各半，形如交易所逐笔。 */
    val tape = ArrayDeque<TapeEntry>()

    var period: Period = Period.P1S
    private var lastCpuCore: List<Float> = List(coreCount) { 0f }
    private var lastJitterMs = 12f

    /** 本次采样中读不到有效数据的通道（界面显示 --，不参与涨跌）。 */
    var invalidCodes: Set<String> = emptySet()
        private set

    /** 各核当前频率（MHz），由采样器提供。 */
    var lastCoreFreqMhz: List<Float> = emptyList()
        private set

    fun barsFor(code: String): List<Bar> = bars[code] ?: emptyList()

    fun reset(period: Period) {
        this.period = period
        bars.clear()
        prevClose.clear()
        lastPrice.clear()
        barStartMs = 0L
        tape.clear()
    }

    fun ingest(
        snap: SystemSnapshot,
        cpuCore: List<Float>,
        coreFreqMhz: List<Float> = emptyList(),
        nowMs: Long = System.currentTimeMillis()
    ) {
        lastCpuCore = cpuCore
        // 记录哪些通道本次没有有效数据（例如 GPU 频率读不到），这些通道不参与涨跌计算
        val invalid = HashSet<String>()
        if (snap.gpuFreqMhz == null) { invalid += "600519"; invalid += "600520" }
        if (snap.gpuLoad == null) { invalid += "600521"; invalid += "600522" }
        if (snap.gpuTemp == null) invalid += "600523"
        if (snap.cpuFreqGhz <= 0f) invalid += "000001"
        // 网络上下行任一为 NaN 即视为不可用（两者来自同一次采样）
        if (snap.netRxMb.isNaN() || snap.netTxMb.isNaN()) {
            invalid += "300750"; invalid += "300751"; invalid += "300752"
        }
        if (snap.diskIoMb.isNaN()) { invalid += "200001"; invalid += "200002" }
        val values = LinkedHashMap<String, Float>(quotes.size)
        for (q in quotes) {
            values[q.code] = when (q.code) {
                "000001" -> snap.cpuFreqGhz
                "000002" -> snap.cpuLoad
                "000003" -> snap.memPercent
                "000858" -> snap.memUsedGb
                "000859" -> snap.memAvailGb
                "000860" -> snap.swapPercent
                "300750" -> snap.netRxMb
                "300751" -> snap.netTxMb
                "300752" -> lastJitterMs
                "200001", "200002" -> snap.diskIoMb
                "600519" -> snap.gpuFreqMhz ?: 0f
                "600520" -> (snap.gpuFreqMhz ?: 0f) * 0.62f
                "600521" -> snap.gpuLoad ?: 0f
                "600522" -> ((snap.gpuLoad ?: 0f) * 0.55f).coerceIn(0f, 100f)
                "600523" -> snap.gpuTemp ?: 0f
                "600524" -> snap.powerW
                "600525" -> 0f
                else -> {
                    if (q.code.startsWith("0001") && q.group == Quote.Group.CPU) {
                        val idx = q.code.substring(4).toIntOrNull()?.minus(1) ?: 0
                        cpuCore.getOrElse(idx) { 0f }
                    } else 0f
                }
            }
        }
        invalidCodes = invalid

        // 逐核频率单独暴露，供界面展示真实频率而非负载
        lastCoreFreqMhz = coreFreqMhz

        // NaN 一律归一化为 0，避免污染 K 线 / 涨跌计算（是否有效由 invalidCodes 判定）
        for ((k, v) in values) {
            if (v.isNaN() || v.isInfinite()) values[k] = 0f
        }

        // 第一次采样：所有品种以当前值作为昨收，避免出现夸张百分比
        if (prevClose.isEmpty()) {
            for ((k, v) in values) {
                prevClose[k] = v
                lastPrice[k] = v
                curOpen[k] = v; curHigh[k] = v; curLow[k] = v; curVol[k] = 0f
            }
            barStartMs = nowMs - (nowMs % period.intervalMs)
        }

        // 成交量：用「负载类指标的变化量绝对值」表示；读不到的通道保持原值不动
        for ((k, v) in values) {
            curVol[k] = curVol[k] ?: 0f
            if (k in invalid) continue
            val prev = lastPrice[k] ?: v
            curVol[k] = (curVol[k] ?: 0f) + abs(v - prev)
            curHigh[k] = max(curHigh[k] ?: v, v)
            curLow[k] = minOf(curLow[k] ?: v, v)
            lastPrice[k] = v
        }

        // 网络抖动模拟：取最近一次下行速率的中位数抖动
        lastJitterMs = (2f + (snap.netRxMb * 3f)).coerceIn(1f, 60f)

        // 判断是否切 bar
        val aligned = nowMs - (nowMs % period.intervalMs)
        if (aligned > barStartMs) {
            for (q in quotes) {
                val o = curOpen[q.code] ?: continue
                val c = lastPrice[q.code] ?: continue
                val h = curHigh[q.code] ?: c
                val l = curLow[q.code] ?: c
                val list = bars.getOrPut(q.code) { ArrayList() }
                list.add(Bar(barStartMs, o, h, l, c, curVol[q.code] ?: 0f))
                if (list.size > period.barsPerSession) list.removeAt(0)
                curOpen[q.code] = c
                curHigh[q.code] = c
                curLow[q.code] = c
                curVol[q.code] = 0f
            }
            barStartMs = aligned
        }

        // 逐笔：价格上行记买盘(红)，下行或持平交替记卖盘(绿)
        val top = values["000002"] ?: 0f
        val prevTop = tape.firstOrNull()?.price ?: top
        sideFlip = !sideFlip
        val side = when {
            top > prevTop -> 1
            top < prevTop -> 0
            else -> if (sideFlip) 1 else 0
        }
        tape.addFirst(
            TapeEntry(
                timeMs = nowMs,
                price = top,
                volume = (abs(top - prevTop) + 0.4f) * 1000f,
                side = side
            )
        )
        while (tape.size > 60) tape.removeLast()
    }

    private var sideFlip = false

    /** 计算 [n] 周期简单移动平均。 */
    fun movingAverage(code: String, n: Int): List<Float> {
        val list = bars[code] ?: return emptyList()
        if (list.size < n) return List(list.size) { list[0].close }
        val out = ArrayList<Float>(list.size)
        var sum = 0f
        for (i in list.indices) {
            sum += list[i].close
            if (i >= n) sum -= list[i - n].close
            out.add(if (i >= n - 1) sum / n else list[0].close)
        }
        return out
    }
}
