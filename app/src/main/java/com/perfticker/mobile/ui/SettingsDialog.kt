package com.perfticker.mobile.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * 设置面板：主题、采样间隔、关于。
 * 对应原版设置里的 ThemeMode / IntervalMs / 关于信息。
 */
@Composable
fun SettingsDialog(
    colors: TerminalColors,
    themeMode: Int,
    tickMs: Long,
    deviceName: String,
    socName: String,
    cpuName: String,
    androidVer: String,
    coreCount: Int,
    showEconomy: Boolean,
    onShowEconomy: (Boolean) -> Unit,
    bgmEnabled: Boolean,
    bgmTrackId: String,
    bgmTracks: List<com.perfticker.mobile.audio.BgmPlayer.Track>,
    onBgmEnabled: (Boolean) -> Unit,
    onBgmTrack: (String) -> Unit,
    diagnostics: List<Pair<String, String>>,
    onTheme: (Int) -> Unit,
    onTick: (Long) -> Unit,
    onCheckUpdate: () -> Unit,
    updateChecking: Boolean,
    updateMessage: String?,
    currentVersion: String,
    onDismiss: () -> Unit
) {
    Box(
        Modifier
            .fillMaxSize()
            .background(Color(0xB3000000))
            .clickableNoRipple(onDismiss),
        contentAlignment = Alignment.Center
    ) {
        Column(
            Modifier
                .widthIn(max = 420.dp)
                .fillMaxWidth(0.92f)
                .fillMaxHeight(0.86f)
                .background_rounded(colors.bgRaised, RoundedCornerShape(6.dp))
                .border1(colors.border, RoundedCornerShape(6.dp))
                .clickableNoRipple { }
                .verticalScroll(rememberScrollState())
                .padding(14.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.width(3.dp).height(14.dp).background_rounded(colors.gold, RoundedCornerShape(1.dp)))
                Spacer(Modifier.width(7.dp))
                Text("终端设置", color = colors.text, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.weight(1f))
                Text("关闭", color = colors.textDim, fontSize = 10.sp, modifier = Modifier.clickableNoRipple(onDismiss))
            }
            Spacer(Modifier.height(12.dp))

            SettingLabel("主题配色", colors)
            Spacer(Modifier.height(5.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Themes.all.forEachIndexed { i, t ->
                    val sel = i == themeMode
                    Row(
                        Modifier
                            .background_rounded(if (sel) t.gold.copy(alpha = 0.16f) else colors.panelAlt, RoundedCornerShape(3.dp))
                            .border1(if (sel) t.gold else colors.border, RoundedCornerShape(3.dp))
                            .clickableNoRipple { onTheme(i) }
                            .padding(horizontal = 8.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(Modifier.size(8.dp).background_rounded(t.gold, RoundedCornerShape(2.dp)))
                        Spacer(Modifier.width(5.dp))
                        Text(t.name, color = if (sel) colors.text else colors.textDim, fontSize = 10.sp)
                    }
                }
            }

            Spacer(Modifier.height(14.dp))
            SettingLabel("采样间隔", colors)
            Spacer(Modifier.height(5.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(500L, 1000L, 2000L, 5000L).forEach { ms ->
                    val sel = ms == tickMs
                    Box(
                        Modifier
                            .background_rounded(if (sel) colors.gold else colors.panelAlt, RoundedCornerShape(3.dp))
                            .border1(if (sel) colors.gold else colors.border, RoundedCornerShape(3.dp))
                            .clickableNoRipple { onTick(ms) }
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        Text(
                            "${ms / 1000.0}s",
                            color = if (sel) colors.bg else colors.textDim,
                            fontSize = 10.sp,
                            fontFamily = Mono,
                            fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal
                        )
                    }
                }
            }

            Spacer(Modifier.height(14.dp))
            SettingLabel("显示", colors)
            Spacer(Modifier.height(5.dp))
            ToggleRow(
                colors = colors,
                checked = showEconomy,
                title = "营收中心",
                subtitle = "在底部显示营收数字与负载进度条",
                onToggle = { onShowEconomy(!showEconomy) }
            )

            Spacer(Modifier.height(14.dp))
            SettingLabel("背景音乐", colors)
            Spacer(Modifier.height(5.dp))
            ToggleRow(
                colors = colors,
                checked = bgmEnabled,
                title = "播放背景音乐",
                subtitle = "内置曲目循环播放；切到后台自动暂停",
                onToggle = { onBgmEnabled(!bgmEnabled) }
            )
            Spacer(Modifier.height(6.dp))
            Column {
                bgmTracks.forEach { t ->
                    val sel = t.id == bgmTrackId
                    val selectable = bgmTracks.size > 1
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(vertical = 2.dp)
                            .background_rounded(
                                if (sel) colors.gold.copy(alpha = 0.12f) else Color.Transparent,
                                RoundedCornerShape(3.dp)
                            )
                            .border1(if (sel) colors.gold.copy(alpha = 0.6f) else colors.border, RoundedCornerShape(3.dp))
                            .then(if (selectable) Modifier.clickableNoRipple { onBgmTrack(t.id) } else Modifier)
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (selectable) {
                            Box(
                                Modifier
                                    .size(10.dp)
                                    .border1(if (sel) colors.gold else colors.textFaint, RoundedCornerShape(5.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                if (sel) {
                                    Box(Modifier.size(5.dp).background_rounded(colors.gold, RoundedCornerShape(3.dp)))
                                }
                            }
                        } else {
                            // 单曲时用一个音符图标占位
                            Box(
                                Modifier
                                    .size(12.dp)
                                    .background_rounded(colors.gold.copy(alpha = 0.18f), RoundedCornerShape(2.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("♪", color = colors.gold, fontSize = 7.sp)
                            }
                        }
                        Spacer(Modifier.width(7.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                t.title,
                                color = if (sel) colors.text else colors.textDim,
                                fontSize = 10.sp,
                                fontFamily = Mono
                            )
                            val sub = listOfNotNull(
                                t.artist.takeIf { it.isNotBlank() },
                                t.durationHint.takeIf { it.isNotBlank() }
                            ).joinToString(" · ")
                            if (sub.isNotBlank()) {
                                Text(sub, color = colors.textFaint, fontSize = 7.5.sp)
                            }
                        }
                        if (bgmEnabled && sel) {
                            Text("播放中", color = colors.gold, fontSize = 7.5.sp)
                        }
                    }
                }
            }

            Spacer(Modifier.height(14.dp))
            SettingLabel("设备信息", colors)
            Spacer(Modifier.height(5.dp))
            InfoRow("设备", deviceName, colors)
            InfoRow("SoC", socName, colors)
            InfoRow("CPU", cpuName, colors)
            InfoRow("核心数", "$coreCount 核", colors)
            InfoRow("Android", androidVer, colors)
            InfoRow("版本", "$currentVersion (移动版)", colors)

            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .border1(colors.gold.copy(alpha = 0.6f), RoundedCornerShape(3.dp))
                        .background_rounded(colors.gold.copy(alpha = 0.10f), RoundedCornerShape(3.dp))
                        .clickableNoRipple { if (!updateChecking) onCheckUpdate() }
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Text(
                        if (updateChecking) "检查中…" else "检查更新",
                        color = colors.gold,
                        fontSize = 9.sp
                    )
                }
                if (updateMessage != null) {
                    Spacer(Modifier.width(8.dp))
                    Text(updateMessage, color = colors.textDim, fontSize = 8.sp)
                }
            }
            Spacer(Modifier.height(4.dp))
            Text("当前版本 v$currentVersion", color = colors.textFaint, fontSize = 7.5.sp)

            Spacer(Modifier.height(12.dp))
            Text(
                "数据来源：/proc 与 /sys 实时采样；GPU 指标在部分机型上不可用，将显示 --",
                color = colors.textFaint,
                fontSize = 8.sp
            )

            if (diagnostics.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                SettingLabel("采样通道状态", colors)
                Spacer(Modifier.height(4.dp))
                diagnostics.forEach { (k, v) ->
                    val ok = v == "ok"
                    Row(Modifier.fillMaxWidth().padding(vertical = 1.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier
                                .size(5.dp)
                                .background_rounded(
                                    when (v) {
                                        "ok" -> colors.down
                                        "unsupported", "denied", "missing" -> colors.up
                                        else -> colors.textFaint
                                    },
                                    RoundedCornerShape(3.dp)
                                )
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(k, color = colors.textDim, fontSize = 8.sp, fontFamily = Mono, modifier = Modifier.width(120.dp))
                        Text(
                            when (v) {
                                "ok" -> "可读"
                                "denied" -> "被系统限制"
                                "missing" -> "本机不存在"
                                "unsupported" -> "不支持"
                                else -> v
                            },
                            color = if (ok) colors.textDim else colors.up.copy(alpha = 0.85f),
                            fontSize = 8.sp
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    "「被系统限制」的通道在 Android 14+ 非 root 设备上属于正常限制",
                    color = colors.textFaint,
                    fontSize = 7.5.sp
                )
            }
        }
    }
}

@Composable
private fun SettingLabel(text: String, colors: TerminalColors) {
    Text(text, color = colors.textDim, fontSize = 10.sp, fontWeight = FontWeight.Medium)
}

/** 带说明文字的一行开关。 */
@Composable
private fun ToggleRow(
    colors: TerminalColors,
    checked: Boolean,
    title: String,
    subtitle: String,
    onToggle: () -> Unit
) {
    Row(
        Modifier.fillMaxWidth().clickableNoRipple(onToggle),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .width(34.dp)
                .height(18.dp)
                .background_rounded(
                    if (checked) colors.gold else colors.panelAlt,
                    RoundedCornerShape(9.dp)
                )
                .border1(if (checked) colors.gold else colors.border, RoundedCornerShape(9.dp)),
            contentAlignment = if (checked) Alignment.CenterEnd else Alignment.CenterStart
        ) {
            Box(
                Modifier
                    .padding(horizontal = 2.dp)
                    .size(14.dp)
                    .background_rounded(if (checked) colors.bg else colors.textFaint, RoundedCornerShape(7.dp))
            )
        }
        Spacer(Modifier.width(8.dp))
        Column {
            Text(title, color = colors.text, fontSize = 10.sp)
            Text(subtitle, color = colors.textFaint, fontSize = 8.sp)
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String, colors: TerminalColors) {
    Row(Modifier.fillMaxWidth().padding(vertical = 1.dp)) {
        Text(label, color = colors.textFaint, fontSize = 9.sp, modifier = Modifier.width(56.dp))
        Text(value, color = colors.textDim, fontSize = 9.sp, fontFamily = Mono, maxLines = 1)
    }
}
