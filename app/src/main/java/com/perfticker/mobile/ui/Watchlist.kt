package com.perfticker.mobile.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.perfticker.mobile.model.Bar
import com.perfticker.mobile.model.Quote
import kotlin.math.abs

/** 一个列表项的渲染数据。 */
data class WatchItem(
    val quote: Quote,
    val price: Float,
    val change: Float,
    val changePct: Float,
    val unit: String,
    val decimals: Int,
    val bars: List<Bar>,
    val spark: List<Bar>,
    /** 本设备该指标是否可读；false 时显示 -- */
    val valid: Boolean = true,
    /** 逐核行情附带的附加信息（如当前频率），显示在名称右侧 */
    val extra: String? = null
)

@Composable
fun WatchlistPanel(
    title: String,
    subtitle: String,
    count: Int,
    items: List<WatchItem>,
    selected: String,
    colors: TerminalColors,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
    dense: Boolean = false
) {
    Column(modifier.fillMaxSize().background_rounded(colors.panel, RoundedCornerShape(0.dp))) {
        // 面板头
        Row(
            Modifier
                .fillMaxWidth()
                .height(30.dp)
                .padding(start = 8.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // 金色左侧竖条
            Box(Modifier.width(3.dp).height(13.dp).background_rounded(colors.gold, RoundedCornerShape(1.dp)))
            Spacer(Modifier.width(6.dp))
            Text(title, color = colors.text, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            Spacer(Modifier.width(6.dp))
            Text(subtitle, color = colors.textFaint, fontSize = 8.sp, letterSpacing = 0.8.sp, fontFamily = Mono, maxLines = 1)
            Spacer(Modifier.weight(1f))
            Text("$count 项", color = colors.textDim, fontSize = 9.sp, fontFamily = Mono, maxLines = 1)
        }
        // 表头
        Row(
            Modifier
                .fillMaxWidth()
                .height(18.dp)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("代码 / 名称", color = colors.textFaint, fontSize = 8.sp, modifier = Modifier.weight(1f))
            Text("走势", color = colors.textFaint, fontSize = 8.sp, modifier = Modifier.width(52.dp), textAlign = TextAlign.Center)
            Text("现价", color = colors.textFaint, fontSize = 8.sp, modifier = Modifier.width(50.dp), textAlign = TextAlign.End)
            Text("涨跌", color = colors.textFaint, fontSize = 8.sp, modifier = Modifier.width(54.dp), textAlign = TextAlign.End)
        }
        Box(Modifier.fillMaxWidth().height(0.6.dp).background(colors.border))

        LazyColumn(Modifier.fillMaxSize()) {
            // 按 group 分组渲染
            val groups = items.groupBy { it.quote.group }
            for ((group, list) in groups) {
                item(key = "hdr_${group.name}") {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .height(if (dense) 18.dp else 20.dp)
                            .padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(Modifier.width(2.5.dp).height(9.dp).background_rounded(colors.textFaint, RoundedCornerShape(1.dp)))
                        Spacer(Modifier.width(5.dp))
                        Text(group.label, color = colors.textDim, fontSize = 9.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                        Spacer(Modifier.weight(1f))
                        Text("${list.size}", color = colors.textFaint, fontSize = 8.sp, fontFamily = Mono)
                    }
                }
                items(list, key = { it.quote.code }) { it ->
                    WatchRow(
                        item = it,
                        selected = it.quote.code == selected,
                        colors = colors,
                        onClick = { onSelect(it.quote.code) },
                        dense = dense
                    )
                }
            }
        }
    }
}

@Composable
private fun WatchRow(
    item: WatchItem,
    selected: Boolean,
    colors: TerminalColors,
    onClick: () -> Unit,
    dense: Boolean
) {
    val upColor = if (!item.valid) colors.textFaint
    else if (item.change > 0) colors.up
    else if (item.change < 0) colors.down
    else colors.flat
    Row(
        Modifier
            .fillMaxWidth()
            .height(if (dense) 21.dp else 24.dp)
            .background_rounded(if (selected) colors.panelAlt else Color.Transparent, RoundedCornerShape(0.dp))
            .clickableNoRipple(onClick)
            .padding(start = 4.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // 选中指示条
        Box(
            Modifier
                .width(2.dp)
                .height(if (selected) (if (dense) 11.dp else 13.dp) else 0.dp)
                .background_rounded(if (selected) colors.gold else Color.Transparent, RoundedCornerShape(1.dp))
        )
        Spacer(Modifier.width(4.dp))
        Text(
            item.quote.code,
            color = if (selected) colors.gold else colors.textFaint,
            fontSize = 8.5.sp,
            fontFamily = Mono,
            modifier = Modifier.width(42.dp),
            maxLines = 1
        )
        Text(
            item.quote.name,
            color = if (!item.valid) colors.textFaint else if (selected) colors.text else colors.textDim,
            fontSize = 9.5.sp,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        // 逐核频率等附加信息
        if (item.extra != null) {
            Text(
                item.extra,
                color = colors.textFaint,
                fontSize = 7.5.sp,
                fontFamily = Mono,
                maxLines = 1,
                modifier = Modifier.padding(end = 3.dp)
            )
        }
        // 走势迷你图
        Canvas(
            Modifier
                .width(52.dp)
                .height(if (dense) 9.dp else 11.dp)
        ) { drawSpark(this, item.spark, colors) }
        Text(
            if (item.valid) fmtNum(item.price, item.decimals) else "--",
            color = if (!item.valid) colors.textFaint else if (selected) colors.gold else colors.text,
            fontSize = 9.5.sp,
            fontFamily = Mono,
            modifier = Modifier.width(50.dp),
            textAlign = TextAlign.End,
            maxLines = 1
        )
        Text(
            if (item.valid) fmtSigned(item.change, item.decimals) + item.unit else "--",
            color = upColor,
            fontSize = 8.5.sp,
            fontFamily = Mono,
            modifier = Modifier.width(54.dp),
            textAlign = TextAlign.End,
            maxLines = 1
        )
    }
}

/** 右侧逐笔成交。 */
@Composable
fun TapePanel(
    entries: List<com.perfticker.mobile.model.TapeEntry>,
    colors: TerminalColors,
    modifier: Modifier = Modifier
) {
    Column(modifier.background_rounded(colors.panel, RoundedCornerShape(0.dp))) {
        Row(
            Modifier
                .fillMaxWidth()
                .height(30.dp)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.width(3.dp).height(13.dp).background_rounded(colors.accent, RoundedCornerShape(1.dp)))
            Spacer(Modifier.width(6.dp))
            Text("逐笔", color = colors.text, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
        Box(Modifier.fillMaxWidth().height(0.6.dp).background(colors.border))
        LazyColumn(Modifier.fillMaxSize()) {
            items(entries) { e ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .height(17.dp)
                        .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        formatClock(e.timeMs),
                        color = colors.textFaint,
                        fontSize = 8.sp,
                        fontFamily = Mono,
                        modifier = Modifier.width(52.dp)
                    )
                    Text(
                        fmtNum(e.price, 2),
                        color = if (e.side == 1) colors.up else colors.down,
                        fontSize = 8.5.sp,
                        fontFamily = Mono,
                        modifier = Modifier.weight(1f),
                        textAlign = TextAlign.End
                    )
                    Text(
                        if (e.side == 1) "B" else "S",
                        color = if (e.side == 1) colors.up else colors.down,
                        fontSize = 8.sp,
                        fontFamily = Mono,
                        modifier = Modifier.width(14.dp),
                        textAlign = TextAlign.End
                    )
                }
            }
        }
    }
}

private fun formatClock(ms: Long): String {
    val d = java.util.Date(ms)
    val f = java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.getDefault())
    return f.format(d)
}

/** 五档盘口（主力）。 */
@Composable
fun BookPanel(
    levels: List<com.perfticker.mobile.model.BookLevel>,
    colors: TerminalColors,
    modifier: Modifier = Modifier
) {
    Column(modifier.background_rounded(colors.panel, RoundedCornerShape(0.dp))) {
        Row(
            Modifier.fillMaxWidth().height(30.dp).padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.width(3.dp).height(13.dp).background_rounded(colors.up, RoundedCornerShape(1.dp)))
            Spacer(Modifier.width(6.dp))
            Text("主力", color = colors.text, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
        Box(Modifier.fillMaxWidth().height(0.6.dp).background(colors.border))
        Spacer(Modifier.height(4.dp))
        levels.forEachIndexed { i, lv ->
            val isSell = i < levels.size / 2
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(17.dp)
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // 背景深度条
                Box(
                    Modifier
                        .width((lv.ratio.coerceIn(0f, 1f) * 40).dp)
                        .height(12.dp)
                        .background_rounded(
                            if (isSell) colors.up.copy(alpha = 0.16f) else colors.down.copy(alpha = 0.16f),
                            RoundedCornerShape(2.dp)
                        )
                )
                Spacer(Modifier.width(3.dp))
                Text(lv.label, color = colors.textFaint, fontSize = 7.5.sp, fontFamily = Mono, maxLines = 1)
                Spacer(Modifier.weight(1f))
                Text(
                    fmtNum(lv.value, 2),
                    color = if (isSell) colors.up else colors.down,
                    fontSize = 8.sp,
                    fontFamily = Mono,
                    maxLines = 1
                )
            }
        }
    }
}
