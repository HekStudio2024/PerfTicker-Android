package com.perfticker.mobile.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.perfticker.mobile.model.Bar
import com.perfticker.mobile.model.Period
import kotlin.math.abs

/** 等宽字体，保证行情跳动时不抖动。 */
val Mono = androidx.compose.ui.text.font.FontFamily.Monospace

fun fmtNum(v: Float, decimals: Int = 2): String {
    if (v.isNaN() || v.isInfinite()) return "--"
    return String.format("%.${decimals}f", v)
}

fun fmtSigned(v: Float, decimals: Int = 2, suffix: String = ""): String {
    if (v.isNaN() || v.isInfinite()) return "--"
    val s = if (v >= 0) "+" else ""
    return s + String.format("%.${decimals}f", v) + suffix
}

@Composable
fun TopBar(
    colors: TerminalColors,
    period: Period,
    paused: Boolean,
    economyOn: Boolean,
    tickMs: Long,
    onPeriod: (Period) -> Unit,
    onPause: () -> Unit,
    onEconomy: () -> Unit,
    onSettings: () -> Unit,
    compact: Boolean
) {
    Column(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(if (compact) 42.dp else 40.dp)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Logo：金色方块 + 柱状文字
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .background_rounded(colors.gold, RoundedCornerShape(5.dp)),
                contentAlignment = Alignment.Center
            ) {
                Canvas(Modifier.fillMaxSize().padding(4.dp)) {
                    val gap = size.width * 0.1f
                    val bw = (size.width - gap * 4) / 5f
                    val heights = floatArrayOf(0.55f, 0.8f, 0.5f, 0.95f, 0.7f)
                    heights.forEachIndexed { i, f ->
                        val hh = size.height * f
                        drawRect(
                            colors.bg,
                            topLeft = Offset(i * (bw + gap), size.height - hh),
                            size = Size(bw, hh)
                        )
                    }
                }
            }
            Spacer(Modifier.width(7.dp))
            Column {
                Text(
                    "性能行情终端",
                    color = colors.text,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
                Text(
                    "PERF TERMINAL",
                    color = colors.goldDim,
                    fontSize = 7.sp,
                    letterSpacing = 1.6.sp,
                    fontFamily = Mono,
                    maxLines = 1
                )
            }

            Spacer(Modifier.weight(1f))

            // 横屏时周期条内联在标题栏
            if (!compact) {
                PeriodRow(colors, period, onPeriod)
                Spacer(Modifier.width(10.dp))
            }

            // 实时采样指示灯
            Canvas(Modifier.size(7.dp)) {
                drawCircle(if (paused) colors.textFaint else colors.accent)
            }
            Spacer(Modifier.width(5.dp))
            Text(
                if (paused) "已暂停" else "实时采样 ${tickMs / 1000.0}s",
                color = colors.textDim,
                fontSize = 10.sp,
                fontFamily = Mono,
                maxLines = 1
            )

            Spacer(Modifier.width(8.dp))
            SmallButton(if (economyOn) "营收" else "省电", colors, onEconomy)
            Spacer(Modifier.width(4.dp))
            SmallButton(if (paused) "继续" else "暂停", colors, onPause)
            Spacer(Modifier.width(4.dp))
            SmallButton("设置", colors, onSettings)
        }

        if (compact) {
            // 竖屏：周期切换单独一行，避免挤压标题栏
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(26.dp)
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("周期", color = colors.textFaint, fontSize = 9.sp)
                Spacer(Modifier.width(6.dp))
                PeriodChips(colors, period, onPeriod, compact = true)
            }
        }
    }
}

@Composable
private fun PeriodChips(colors: TerminalColors, period: Period, onPeriod: (Period) -> Unit, compact: Boolean) {
    val list = if (compact) listOf(Period.P1S, Period.P2S, Period.P5S, Period.P10S, Period.P30S, Period.P1M)
    else listOf(Period.P500MS, Period.P1S, Period.P2S, Period.P5S, Period.P10S, Period.P1M)
    Row(verticalAlignment = Alignment.CenterVertically) {
        list.forEach { p ->
            val sel = p == period
            Box(
                modifier = Modifier
                    .padding(horizontal = 1.dp)
                    .background_rounded(
                        if (sel) colors.gold else colors.panelAlt,
                        RoundedCornerShape(3.dp)
                    )
                    .border1(if (sel) colors.gold else colors.border, RoundedCornerShape(3.dp))
                    .clickableNoRipple { onPeriod(p) }
                    .padding(horizontal = 7.dp, vertical = 3.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    p.label,
                    color = if (sel) colors.bg else colors.textDim,
                    fontSize = 9.sp,
                    fontFamily = Mono,
                    fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
fun SmallButton(text: String, colors: TerminalColors, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .height(22.dp)
            .background_rounded(colors.panelAlt, RoundedCornerShape(3.dp))
            .border1(colors.border, RoundedCornerShape(3.dp))
            .clickableNoRipple(onClick)
            .padding(horizontal = 7.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = colors.textDim, fontSize = 9.sp, maxLines = 1)
    }
}

/**
 * 头部指标卡：标题 + 大数字 + 迷你 K 线 + 涨跌。
 */
@Composable
fun IndexCard(
    title: String,
    value: String,
    unit: String,
    delta: Float,
    deltaUnit: String,
    polarity: Float,
    bars: List<Bar>,
    colors: TerminalColors,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    deltaDec: Int = 2
) {
    val valColor = if (abs(polarity) < 1e-6f) colors.gold else if (polarity > 0) colors.up else colors.down
    Column(
        modifier = modifier
            .fillMaxHeight()
            .padding(horizontal = if (compact) 4.dp else 7.dp, vertical = 3.dp)
    ) {
        Text(
            title,
            color = colors.textDim,
            fontSize = if (compact) 7.5.sp else 9.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(1.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.weight(1f, fill = false)) {
                Text(
                    value,
                    color = valColor,
                    fontSize = if (compact) 13.sp else 19.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = Mono,
                    maxLines = 1
                )
                Text(
                    unit,
                    color = colors.textDim,
                    fontSize = 7.sp,
                    fontFamily = Mono,
                    modifier = Modifier.padding(start = 1.dp, bottom = 2.dp),
                    maxLines = 1
                )
            }
            if (!compact) {
                Spacer(Modifier.width(5.dp))
                Canvas(Modifier.width(52.dp).height(17.dp)) { drawSpark(this, bars, colors) }
            }
        }
        Text(
            fmtSigned(delta, deltaDec, deltaUnit),
            color = if (abs(polarity) < 1e-6f) colors.textFaint else valColor,
            fontSize = if (compact) 7.sp else 9.sp,
            fontFamily = Mono,
            maxLines = 1
        )
    }
}

/** 横屏标题栏内的周期条（供 TerminalContent 使用）。 */
@Composable
fun PeriodRow(colors: TerminalColors, period: Period, onPeriod: (Period) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("周期", color = colors.textFaint, fontSize = 9.sp, modifier = Modifier.padding(end = 5.dp))
        PeriodChips(colors, period, onPeriod, compact = false)
    }
}
