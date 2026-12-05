package com.perfticker.mobile.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** 圆角纯色背景。 */
fun Modifier.background_rounded(color: Color, shape: Shape): Modifier =
    this.clip(shape).background(color)

/** 1dp 描边。 */
fun Modifier.border1(color: Color, shape: Shape = RoundedCornerShape(0.dp), width: Dp = 1.dp): Modifier =
    this.border(width, color, shape)

/** 无涟漪点击（终端风格，点击不要水波纹）。 */
fun Modifier.clickableNoRipple(onClick: () -> Unit): Modifier = composed {
    val interaction = remember { MutableInteractionSource() }
    this.clickable(
        interactionSource = interaction,
        indication = null,
        onClick = onClick
    )
}
