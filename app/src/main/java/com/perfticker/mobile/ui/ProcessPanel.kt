package com.perfticker.mobile.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.perfticker.mobile.model.ProcRow

/**
 * 进程列表（原版底部「个股列表」）。
 */
@Composable
fun ProcessPanel(
    procs: List<ProcRow>,
    query: String,
    onQuery: (String) -> Unit,
    colors: TerminalColors,
    modifier: Modifier = Modifier,
    compact: Boolean = false
) {
    val filtered = if (query.isBlank()) procs else procs.filter {
        it.name.contains(query, true) || it.pid.toString() == query || (it.pkg?.contains(query, true) == true)
    }
    Column(modifier.fillMaxSize().background_rounded(colors.panel, RoundedCornerShape(0.dp))) {
        // 头
        Row(
            Modifier.fillMaxWidth().height(26.dp).padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.width(3.dp).height(12.dp).background_rounded(colors.accent, RoundedCornerShape(1.dp)))
            Spacer(Modifier.width(6.dp))
            Text("个股列表", color = colors.text, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(6.dp))
            Text("进程", color = colors.textFaint, fontSize = 8.sp)
            Text("${procs.size} 只", color = colors.textDim, fontSize = 8.sp, fontFamily = Mono, modifier = Modifier.padding(start = 3.dp))
            Spacer(Modifier.weight(1f))
            // 搜索框
            Box(
                Modifier
                    .width(if (compact) 96.dp else 130.dp)
                    .height(18.dp)
                    .background_rounded(colors.panelAlt, RoundedCornerShape(3.dp))
                    .border1(colors.border, RoundedCornerShape(3.dp))
                    .padding(horizontal = 5.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                if (query.isEmpty()) {
                    Text("搜索进程 / PID", color = colors.textFaint, fontSize = 7.5.sp, maxLines = 1)
                }
                BasicTextField(
                    value = query,
                    onValueChange = onQuery,
                    singleLine = true,
                    textStyle = TextStyle(color = colors.text, fontSize = 8.sp, fontFamily = Mono)
                )
            }
        }
        // 表头
        Row(
            Modifier.fillMaxWidth().height(15.dp).padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("名称 / 进程", color = colors.textFaint, fontSize = 7.5.sp, modifier = Modifier.weight(1f))
            Text("PID", color = colors.textFaint, fontSize = 7.5.sp, modifier = Modifier.width(44.dp), textAlign = TextAlign.End)
            Text("现价 CPU%", color = colors.textFaint, fontSize = 7.5.sp, modifier = Modifier.width(58.dp), textAlign = TextAlign.End)
            Text("内存", color = colors.textFaint, fontSize = 7.5.sp, modifier = Modifier.width(50.dp), textAlign = TextAlign.End)
            Text("线程", color = colors.textFaint, fontSize = 7.5.sp, modifier = Modifier.width(32.dp), textAlign = TextAlign.End)
            Text("走势", color = colors.textFaint, fontSize = 7.5.sp, modifier = Modifier.width(40.dp), textAlign = TextAlign.Center)
        }
        Box(Modifier.fillMaxWidth().height(0.6.dp).background(colors.border))
        LazyColumn(Modifier.fillMaxSize()) {
            items(filtered, key = { it.pid }) { p ->
                ProcItem(p, colors)
            }
        }
    }
}

@Composable
private fun ProcItem(p: ProcRow, colors: TerminalColors) {
    val cpuColor = when {
        p.cpuPercent >= 25f -> colors.up
        p.cpuPercent >= 5f -> colors.gold
        else -> colors.textDim
    }
    Row(
        Modifier.fillMaxWidth().height(17.dp).padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            p.name,
            color = colors.text,
            fontSize = 8.sp,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(p.pid.toString(), color = colors.textFaint, fontSize = 8.sp, fontFamily = Mono, modifier = Modifier.width(44.dp), textAlign = TextAlign.End)
        Text(fmtNum(p.cpuPercent, 1), color = cpuColor, fontSize = 8.sp, fontFamily = Mono, modifier = Modifier.width(58.dp), textAlign = TextAlign.End)
        Text(fmtNum(p.memMb, 1), color = colors.textDim, fontSize = 8.sp, fontFamily = Mono, modifier = Modifier.width(50.dp), textAlign = TextAlign.End)
        Text(p.threads.toString(), color = colors.textFaint, fontSize = 8.sp, fontFamily = Mono, modifier = Modifier.width(32.dp), textAlign = TextAlign.End)
        Canvas(Modifier.width(40.dp).height(9.dp)) {
            // 简易柱状走势，用 CPU 与内存成正比
            val n = 8
            val slotW = size.width / n
            for (i in 0 until n) {
                val v = ((p.cpuPercent / 100f) * (0.45f + 0.55f * ((i * 37 + p.pid) % 11) / 10f)).coerceIn(0.05f, 1f)
                val hh = size.height * v
                drawRect(
                    if (i % 2 == 0) colors.up.copy(alpha = 0.8f) else colors.down.copy(alpha = 0.8f),
                    Offset(i * slotW + 0.5f, size.height - hh),
                    Size(slotW - 1.4f, hh)
                )
            }
        }
    }
}
