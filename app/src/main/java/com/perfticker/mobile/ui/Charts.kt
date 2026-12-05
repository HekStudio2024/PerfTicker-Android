package com.perfticker.mobile.ui

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import com.perfticker.mobile.model.Bar
import kotlin.math.max
import kotlin.math.min

/**
 * 迷你走势图（自选列表行内的小 K 线 + 虚线参考）。
 * 复刻原版每行的「走势」列。
 */
@Composable
fun Sparkline(
    bars: List<Bar>,
    colors: TerminalColors,
    modifier: Modifier = Modifier
) {
    Canvas(modifier) {
        drawSpark(this, bars, colors)
    }
}

fun drawSpark(scope: DrawScope, bars: List<Bar>, colors: TerminalColors) {
    val w = scope.size.width
    val h = scope.size.height
    if (w <= 0 || h <= 0) return

    // 中点虚线参考
    val dashY = h * 0.5f
    var x = 0f
    while (x < w) {
        scope.drawLine(colors.textFaint.copy(alpha = 0.45f), Offset(x, dashY), Offset(min(x + 3f, w), dashY), strokeWidth = 1f)
        x += 6f
    }

    val data = bars.takeLast(if (w > 90) 26 else 16)
    if (data.isEmpty()) return

    var hi = data.maxOf { it.high }
    var lo = data.minOf { it.low }
    if (hi - lo < 1e-4f) { hi += 1f; lo -= 1f }
    val pad = (hi - lo) * 0.12f
    hi += pad; lo -= pad
    val range = hi - lo

    val slot = w / data.size
    val bodyW = max(1.6f, slot * 0.62f)

    data.forEachIndexed { i, b ->
        val cx = i * slot + slot / 2f
        val yHigh = h - (b.high - lo) / range * h
        val yLow = h - (b.low - lo) / range * h
        val yOpen = h - (b.open - lo) / range * h
        val yClose = h - (b.close - lo) / range * h
        val col = if (b.isUp) colors.up else colors.down
        scope.drawLine(col.copy(alpha = 0.85f), Offset(cx, yHigh), Offset(cx, yLow), strokeWidth = 1f)
        val top = min(yOpen, yClose)
        val bh = max(1.2f, kotlin.math.abs(yClose - yOpen))
        scope.drawRect(col, Offset(cx - bodyW / 2f, top), Size(bodyW, bh))
    }
}

/**
 * 主图：蜡烛 + 均线 + 网格 + 右侧价格轴 + 成交量柱。
 */
fun drawCandles(
    scope: DrawScope,
    bars: List<Bar>,
    ma5: List<Float>,
    ma10: List<Float>,
    ma20: List<Float>,
    colors: TerminalColors,
    area: Size = scope.size,
    showVolume: Boolean = true
) {
    val w = area.width
    val h = area.height
    if (w <= 0 || h <= 0 || bars.isEmpty()) {
        // 空态：画一个十字
        scope.drawLine(colors.grid, Offset(w * 0.1f, h / 2), Offset(w * 0.9f, h / 2), 1f)
        return
    }

    val volH = if (showVolume) h * 0.20f else 0f
    val priceH = h - volH

    var hi = bars.maxOf { max(it.high, max(it.open, it.close)) }
    var lo = bars.minOf { min(it.low, min(it.open, it.close)) }
    for (list in listOf(ma5, ma10, ma20)) for (v in list) if (v > 0) { hi = max(hi, v); lo = min(lo, v) }
    if (hi - lo < 1e-4f) { hi += 1f; lo -= 1f }
    val pad = (hi - lo) * 0.08f
    hi += pad; lo -= pad
    val range = hi - lo

    fun yOf(v: Float) = priceH - (v - lo) / range * priceH

    // 横向网格 5 条
    val gridN = 4
    for (i in 0..gridN) {
        val y = priceH * i / gridN
        scope.drawLine(colors.grid.copy(alpha = 0.75f), Offset(0f, y), Offset(w, y), 1f)
    }
    // 纵向网格
    val vN = 6
    for (i in 0..vN) {
        val xx = w * i / vN
        scope.drawLine(colors.grid.copy(alpha = 0.55f), Offset(xx, 0f), Offset(xx, priceH), 1f)
    }

    val slot = w / bars.size
    val bodyW = max(1.4f, slot * 0.58f)

    // 成交量
    if (showVolume) {
        val maxVol = bars.maxOfOrNull { it.volume }?.coerceAtLeast(1e-3f) ?: 1f
        val volTop = priceH + 4f
        val volArea = volH - 6f
        bars.forEachIndexed { i, b ->
            val cx = i * slot + slot / 2f
            val bh = max(1f, (b.volume / maxVol) * volArea)
            val col = if (b.isUp) colors.up.copy(alpha = 0.75f) else colors.down.copy(alpha = 0.75f)
            scope.drawRect(col, Offset(cx - bodyW / 2f, volTop + volArea - bh), Size(bodyW, bh))
        }
        scope.drawLine(colors.border, Offset(0f, priceH + 2f), Offset(w, priceH + 2f), 1f)
    }

    // 蜡烛
    bars.forEachIndexed { i, b ->
        val cx = i * slot + slot / 2f
        val col = if (b.isUp) colors.up else colors.down
        scope.drawLine(col, Offset(cx, yOf(b.high)), Offset(cx, yOf(b.low)), strokeWidth = 1f)
        val yO = yOf(b.open)
        val yC = yOf(b.close)
        val top = min(yO, yC)
        val bh = max(1.4f, kotlin.math.abs(yC - yO))
        scope.drawRect(col, Offset(cx - bodyW / 2f, top), Size(bodyW, bh))
    }

    // 均线
    drawLineSeries(scope, ma5, slot, colors.ma5, ::yOf)
    drawLineSeries(scope, ma10, slot, colors.ma10, ::yOf)
    drawLineSeries(scope, ma20, slot, colors.ma20, ::yOf)

    // 最新价标牌
    val last = bars.last().close
    val ly = yOf(last)
    scope.drawLine(colors.accent.copy(alpha = 0.4f), Offset(0f, ly), Offset(w, ly), 1f)
}

private fun drawLineSeries(
    scope: DrawScope,
    values: List<Float>,
    slot: Float,
    color: Color,
    yOf: (Float) -> Float
) {
    if (values.size < 2) return
    val path = Path()
    var started = false
    values.forEachIndexed { i, v ->
        val cx = i * slot + slot / 2f
        val y = yOf(v)
        if (y.isNaN() || y.isInfinite()) return@forEachIndexed
        if (!started) { path.moveTo(cx, y); started = true } else path.lineTo(cx, y)
    }
    if (started) scope.drawPath(path, color, style = Stroke(width = 1.3f))
}
