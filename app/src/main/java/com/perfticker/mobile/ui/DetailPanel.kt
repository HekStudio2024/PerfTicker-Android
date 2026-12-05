package com.perfticker.mobile.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.perfticker.mobile.model.Bar
import com.perfticker.mobile.model.Quote
import com.perfticker.mobile.model.SystemSnapshot
import kotlin.math.abs

/**
 * 主详情面板：标题 + 大价格 + 统计行 + K 线 + 成交量。
 */
@Composable
fun DetailPanel(
    quote: Quote,
    price: Float,
    change: Float,
    changePct: Float,
    decimals: Int,
    bars: List<Bar>,
    ma5: List<Float>,
    ma10: List<Float>,
    ma20: List<Float>,
    colors: TerminalColors,
    compact: Boolean,
    modifier: Modifier = Modifier
) {
    var cursorX by remember { mutableFloatStateOf(-1f) }
    var crossIdx by remember { mutableIntStateOf(-1) }
    var chartW by remember { mutableFloatStateOf(1f) }

    val upColor = if (change > 0) colors.up else if (change < 0) colors.down else colors.flat
    val hi = bars.maxOfOrNull { it.high } ?: price
    val lo = bars.minOfOrNull { it.low } ?: price
    val avg = if (bars.isEmpty()) price else bars.map { it.close }.average().toFloat()
    val amplitude = if (lo > 0) (hi - lo) / lo * 100f else 0f

    Column(modifier.fillMaxSize()) {
        // 标题行
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(quote.name, color = colors.text, fontSize = if (compact) 14.sp else 15.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            Spacer(Modifier.width(6.dp))
            Text(quote.code, color = colors.gold, fontSize = 9.sp, fontFamily = Mono)
            Spacer(Modifier.width(6.dp))
            Box(
                Modifier
                    .background_rounded(colors.gold.copy(alpha = 0.14f), RoundedCornerShape(2.dp))
                    .border1(colors.goldDim.copy(alpha = 0.5f), RoundedCornerShape(2.dp))
                    .padding(horizontal = 4.dp, vertical = 1.dp)
            ) {
                Text("大盘", color = colors.gold, fontSize = 8.sp, maxLines = 1)
            }
        }

        // 大价格行
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 10.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            Text(
                fmtNum(price, decimals),
                color = if (abs(change) < 1e-6f) colors.gold else upColor,
                fontSize = if (compact) 26.sp else 30.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = Mono,
                maxLines = 1
            )
            Text(quote.unit, color = colors.textDim, fontSize = 10.sp, fontFamily = Mono, modifier = Modifier.padding(start = 3.dp, bottom = 5.dp))
            Spacer(Modifier.width(10.dp))
            Column(Modifier.padding(bottom = 4.dp)) {
                Text(fmtSigned(change, decimals), color = upColor, fontSize = 12.sp, fontFamily = Mono, fontWeight = FontWeight.Bold)
                Box(
                    Modifier
                        .padding(top = 2.dp)
                        .background_rounded(upColor.copy(alpha = 0.16f), RoundedCornerShape(2.dp))
                        .padding(horizontal = 5.dp, vertical = 1.dp)
                ) {
                    Text(fmtSigned(changePct, 2, "%"), color = upColor, fontSize = 9.sp, fontFamily = Mono)
                }
            }
        }

        // 统计行
        Spacer(Modifier.height(4.dp))
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(if (compact) 10.dp else 14.dp)
        ) {
            StatChip("开盘", fmtNum(bars.lastOrNull()?.open ?: price, decimals), colors)
            StatChip("最高", fmtNum(hi, decimals), colors)
            StatChip("最低", fmtNum(lo, decimals), colors)
            StatChip("均价", fmtNum(avg, decimals), colors)
            StatChip("振幅", fmtNum(amplitude, 2) + "%", colors)
        }

        // 均线图例
        Spacer(Modifier.height(4.dp))
        Row(Modifier.padding(horizontal = 10.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            MaLegend("MA5", ma5.lastOrNull(), colors.ma5, colors, decimals)
            MaLegend("MA10", ma10.lastOrNull(), colors.ma10, colors, decimals)
            MaLegend("MA20", ma20.lastOrNull(), colors.ma20, colors, decimals)
        }

        Spacer(Modifier.height(2.dp))

        // K 线主体
        Box(
            Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(start = 10.dp, end = 4.dp, bottom = 2.dp)
        ) {
            Canvas(
                Modifier
                    .fillMaxSize()
                    .pointerInput(bars.size, quote.code) {
                        detectDragGestures(
                            onDragStart = { cursorX = it.x },
                            onDragEnd = { cursorX = -1f },
                            onDragCancel = { cursorX = -1f }
                        ) { change2, _ -> cursorX = change2.position.x }
                    }
                    .pointerInput(bars.size, quote.code) {
                        detectTapGestures(
                            onPress = { cursorX = it.x },
                            onTap = { cursorX = -1f }
                        )
                    }
            ) {
                chartW = size.width
                drawCandles(this, bars, ma5, ma10, ma20, colors)
                if (cursorX >= 0f && bars.isNotEmpty()) {
                    val slot = size.width / bars.size
                    crossIdx = (cursorX / slot).toInt().coerceIn(0, bars.lastIndex)
                    val cx = crossIdx * slot + slot / 2f
                    drawLine(
                        colors.textDim.copy(alpha = 0.55f),
                        Offset(cx, 0f),
                        Offset(cx, size.height),
                        strokeWidth = 1f
                    )
                }
            }

            // 十字光标信息卡
            val b = bars.getOrNull(crossIdx)
            if (cursorX >= 0f && b != null) {
                val alignEnd = cursorX > chartW * 0.55f
                Box(
                    Modifier
                        .align(if (alignEnd) Alignment.TopStart else Alignment.TopEnd)
                        .padding(6.dp)
                        .width(118.dp)
                        .background_rounded(colors.bgRaised.copy(alpha = 0.96f), RoundedCornerShape(3.dp))
                        .border1(colors.border, RoundedCornerShape(3.dp))
                        .padding(horizontal = 7.dp, vertical = 5.dp)
                ) {
                    Column {
                        Text(
                            formatClockShort(b.timeMs) + " · " + quote.name,
                            color = colors.textDim,
                            fontSize = 7.5.sp,
                            fontFamily = Mono,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(2.dp))
                        CrossRow("开盘", fmtNum(b.open, decimals), colors)
                        CrossRow("最高", fmtNum(b.high, decimals), colors)
                        CrossRow("最低", fmtNum(b.low, decimals), colors)
                        CrossRow("收盘", fmtNum(b.close, decimals), colors)
                        val diff = b.close - b.open
                        val pct = if (b.open != 0f) diff / b.open * 100f else 0f
                        CrossRow("涨跌", fmtSigned(diff, decimals) + " (" + fmtSigned(pct, 2, "%") + ")", colors, if (b.isUp) colors.up else colors.down)
                    }
                }
            }
        }
    }
}

@Composable
private fun CrossRow(label: String, value: String, colors: TerminalColors, vColor: Color? = null) {
    Row(Modifier.fillMaxWidth()) {
        Text(label, color = colors.textFaint, fontSize = 7.5.sp, fontFamily = Mono)
        Spacer(Modifier.weight(1f))
        Text(value, color = vColor ?: colors.text, fontSize = 7.5.sp, fontFamily = Mono, maxLines = 1)
    }
}

private fun formatClockShort(ms: Long): String {
    val f = java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.getDefault())
    return f.format(java.util.Date(ms))
}

@Composable
private fun StatChip(label: String, value: String, colors: TerminalColors) {
    Row {
        Text(label, color = colors.textFaint, fontSize = 8.sp, maxLines = 1)
        Spacer(Modifier.width(3.dp))
        Text(value, color = colors.textDim, fontSize = 8.sp, fontFamily = Mono, maxLines = 1)
    }
}

@Composable
private fun MaLegend(label: String, v: Float?, color: Color, colors: TerminalColors, decimals: Int) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = color, fontSize = 8.sp, fontFamily = Mono)
        Spacer(Modifier.width(3.dp))
        Text(if (v == null) "--" else fmtNum(v, decimals), color = colors.textDim, fontSize = 8.sp, fontFamily = Mono)
    }
}

/**
 * 营收中心：把系统负载折算成「营收」数字，是原版的核心趣味。
 */
@Composable
fun EconomyPanel(
    snap: SystemSnapshot?,
    revenue: Double,
    change: Double,
    colors: TerminalColors,
    compact: Boolean,
    modifier: Modifier = Modifier
) {
    if (snap == null) {
        Box(modifier)
        return
    }
    Column(modifier.padding(horizontal = 10.dp, vertical = 3.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("营收中心", color = colors.text, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(5.dp))
            Text("REVENUE", color = colors.textFaint, fontSize = 7.sp, letterSpacing = 0.8.sp, fontFamily = Mono)
            Spacer(Modifier.weight(1f))
            Box(
                Modifier
                    .border1(colors.border, RoundedCornerShape(2.dp))
                    .padding(horizontal = 5.dp, vertical = 1.dp)
            ) {
                Text("归零", color = colors.textFaint, fontSize = 7.sp)
            }
        }
        Spacer(Modifier.height(2.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text("¥", color = colors.gold, fontSize = 12.sp, fontFamily = Mono, modifier = Modifier.padding(bottom = 2.dp))
            Text(
                formatMoney(revenue),
                color = colors.gold,
                fontSize = if (compact) 17.sp else 19.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = Mono,
                maxLines = 1
            )
        }
    }
}

fun formatMoney(v: Double): String {
    val neg = v < 0
    val a = abs(v)
    val s = String.format("%,.2f", a)
    return if (neg) "-$s" else s
}

@Composable
fun EconomyBars(
    snap: SystemSnapshot,
    colors: TerminalColors,
    modifier: Modifier = Modifier
) {
    Row(modifier.padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        EcoBar("CPU 综合", snap.cpuLoad, snap.cpuLoad >= 50, colors, Modifier.weight(1f), "%.1f%%".format(snap.cpuLoad))
        EcoBar("GPU 引擎", snap.gpuLoad ?: 0f, (snap.gpuLoad ?: 0f) >= 50, colors, Modifier.weight(1f), if (snap.gpuLoad == null) "--" else "%.1f%%".format(snap.gpuLoad))
        EcoBar("内存", snap.memPercent, snap.memPercent >= 50, colors, Modifier.weight(1f), "%.1f%%".format(snap.memPercent))
        EcoBar("磁盘 IO", snap.diskIoMb, snap.diskIoMb >= 20f, colors, Modifier.weight(1f), "%.1f".format(snap.diskIoMb))
        EcoBar("网络", snap.netRxMb, snap.netRxMb >= 5f, colors, Modifier.weight(1f), "%.2f".format(snap.netRxMb))
    }
}

@Composable
private fun EcoBar(label: String, value: Float, positive: Boolean, colors: TerminalColors, modifier: Modifier, text: String) {
    val c = if (positive) colors.up else colors.down
    Column(modifier.padding(horizontal = 4.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(label, color = colors.textFaint, fontSize = 7.5.sp, maxLines = 1, modifier = Modifier.weight(1f))
            Text(text, color = c, fontSize = 7.5.sp, fontFamily = Mono, maxLines = 1)
        }
        Spacer(Modifier.height(2.dp))
        Box(Modifier.fillMaxWidth().height(2.dp).background_rounded(colors.border, RoundedCornerShape(1.dp))) {
            Box(
                Modifier
                    .fillMaxWidth((value / 100f).coerceIn(0.02f, 1f))
                    .fillMaxHeight()
                    .background_rounded(c, RoundedCornerShape(1.dp))
            )
        }
    }
}
