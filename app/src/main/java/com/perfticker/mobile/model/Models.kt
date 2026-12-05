package com.perfticker.mobile.model

/**
 * 行情 K 线（对应 PerfTicker 的 OHLC bar）。
 */
data class Bar(
    val timeMs: Long,
    val open: Float,
    val high: Float,
    val low: Float,
    val close: Float,
    val volume: Float
) {
    val isUp: Boolean get() = close >= open
}

/**
 * 自选行情中的一个「品种」。
 * 每个品种是一个采样通道，例如 CPU 负载 / 内存占用 / GPU 负载。
 */
data class Quote(
    val code: String,
    val name: String,
    val group: Group,
    val unit: String,
    /** 该品种是否是百分比类指标（0~100） */
    val isPercent: Boolean = false
) {
    enum class Group(val label: String) {
        INDEX("指数"),
        CPU("处理器"),
        GRAPHICS("图形"),
        MEMORY("内存"),
        NETWORK("网络"),
        STORAGE("存储")
    }
}

/**
 * 一条行情的实时快照。
 */
data class Tick(
    val code: String,
    val price: Float,
    val prevClose: Float
) {
    val change: Float get() = price - prevClose
    val changePct: Float get() = if (prevClose == 0f) 0f else change / prevClose * 100f
}

/**
 * 周期枚举，对应标题栏「周期 0.5s / 1s / 2s / 5s / 10s」。
 * Android 版本每一根 K 线聚合 [intervalMs] 的采样。
 */
enum class Period(val label: String, val intervalMs: Long, val barsPerSession: Int) {
    P500MS("0.5秒K", 500, 240),
    P1S("1秒K", 1_000, 240),
    P2S("2秒K", 2_000, 180),
    P5S("5秒K", 5_000, 144),
    P10S("10秒K", 10_000, 120),
    P30S("30秒K", 30_000, 96),
    P1M("1分K", 60_000, 90);

    val windowMs: Long get() = intervalMs * 60L
}

/**
 * 采样数据源总体情况。
 */
data class SystemSnapshot(
    val cpuLoad: Float,
    val cpuTemp: Float,
    val cpuFreqGhz: Float,
    val memPercent: Float,
    val memUsedGb: Float,
    val memTotalGb: Float,
    /** 无 GPU 时为 null */
    val gpuLoad: Float?,
    val gpuTemp: Float?,
    val gpuFreqMhz: Float?,
    val diskIoMb: Float,
    val netRxMb: Float,
    val netTxMb: Float,
    val batteryPercent: Int,
    val batteryTemp: Float,
    val powerW: Float,
    val cpuCoreCount: Int,
    val memAvailGb: Float,
    val memCachedGb: Float,
    val swapPercent: Float,
    val uptimeMs: Long,
    val rxTotalGb: Double,
    val txTotalGb: Double
)

/**
 * 一条逐笔成交（右侧「逐笔」面板）。
 */
data class TapeEntry(
    val timeMs: Long,
    val price: Float,
    val volume: Float,
    val side: Int // 1 买盘(红) / 0 卖盘(绿)
)

/**
 * 五档买卖盘（右侧「主力」面板）。
 */
data class BookLevel(
    val label: String,
    val value: Float,
    val ratio: Float
)

/**
 * 进程列表一行。
 */
data class ProcRow(
    val pid: Int,
    val name: String,
    val cpuPercent: Float,
    val memMb: Float,
    val threads: Int,
    val pkg: String? = null
)
