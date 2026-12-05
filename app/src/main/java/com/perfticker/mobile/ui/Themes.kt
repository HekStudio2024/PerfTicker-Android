package com.perfticker.mobile.ui

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/**
 * PerfTicker 的三套主题，对应设置项 ThemeMode 0/1/2。
 * 主色取自原版截图：深棕黑底 + 金色标题 + 红涨绿跌 + 青色高亮。
 */
@Immutable
data class TerminalColors(
    val name: String,
    val bg: Color,
    val bgRaised: Color,
    val panel: Color,
    val panelAlt: Color,
    val border: Color,
    val gold: Color,
    val goldDim: Color,
    val up: Color,
    val down: Color,
    val flat: Color,
    val text: Color,
    val textDim: Color,
    val textFaint: Color,
    val accent: Color,
    val accentSoft: Color,
    val grid: Color,
    val ma5: Color,
    val ma10: Color,
    val ma20: Color
)

object Themes {

    val Gold = TerminalColors(
        name = "经典金",
        bg = Color(0xFF120D0A),
        bgRaised = Color(0xFF1A130F),
        panel = Color(0xFF181210),
        panelAlt = Color(0xFF201814),
        border = Color(0xFF3B2C23),
        gold = Color(0xFFE8B04B),
        goldDim = Color(0xFF9C7630),
        up = Color(0xFF8E4A44),      // 红涨（原版偏低饱和）
        down = Color(0xFF3E9186),    // 绿跌
        flat = Color(0xFF8A8078),
        text = Color(0xFFD9CFC7),
        textDim = Color(0xFF9A8F86),
        textFaint = Color(0xFF6B615A),
        accent = Color(0xFF4FD1C5),
        accentSoft = Color(0xFF2A5B56),
        grid = Color(0xFF2A211C),
        ma5 = Color(0xFFE8B04B),
        ma10 = Color(0xFF9B7BD4),
        ma20 = Color(0xFF5AA6D8)
    )

    val Crimson = TerminalColors(
        name = "赤铜",
        bg = Color(0xFF0E0A0A),
        bgRaised = Color(0xFF170F0F),
        panel = Color(0xFF150E0E),
        panelAlt = Color(0xFF1E1313),
        border = Color(0xFF44241F),
        gold = Color(0xFFE0653F),
        goldDim = Color(0xFF9A4A2E),
        up = Color(0xFFE0653F),
        down = Color(0xFF3E9C8A),
        flat = Color(0xFF8A7A76),
        text = Color(0xFFDCD0CC),
        textDim = Color(0xFF9C8A85),
        textFaint = Color(0xFF6B5C58),
        accent = Color(0xFFE0A050),
        accentSoft = Color(0xFF5B3325),
        grid = Color(0xFF2A1C1A),
        ma5 = Color(0xFFE0653F),
        ma10 = Color(0xFFC88AD8),
        ma20 = Color(0xFF58A0D0)
    )

    val Cyan = TerminalColors(
        name = "冷青",
        bg = Color(0xFF080C0E),
        bgRaised = Color(0xFF0E1418),
        panel = Color(0xFF0C1216),
        panelAlt = Color(0xFF121A20),
        border = Color(0xFF22343C),
        gold = Color(0xFF6FD8E8),
        goldDim = Color(0xFF3D8590),
        up = Color(0xFFD0564E),
        down = Color(0xFF39C08C),
        flat = Color(0xFF78888E),
        text = Color(0xFFCAD8DE),
        textDim = Color(0xFF8499A2),
        textFaint = Color(0xFF5A6C74),
        accent = Color(0xFF6FD8E8),
        accentSoft = Color(0xFF1F4A50),
        grid = Color(0xFF16242A),
        ma5 = Color(0xFF6FD8E8),
        ma10 = Color(0xFFA88BE0),
        ma20 = Color(0xFF5A9AD8)
    )

    val all = listOf(Gold, Crimson, Cyan)

    fun byMode(mode: Int): TerminalColors = all[mode.coerceIn(0, all.lastIndex)]
}
