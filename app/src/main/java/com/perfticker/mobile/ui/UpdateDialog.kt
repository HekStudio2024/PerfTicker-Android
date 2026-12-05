package com.perfticker.mobile.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.perfticker.mobile.update.UpdateChecker

/**
 * 发现新版本的提示弹层。
 */
@Composable
fun UpdateDialog(
    colors: TerminalColors,
    currentVersion: String,
    info: UpdateChecker.ReleaseInfo,
    onDownload: () -> Unit,
    onViewPage: () -> Unit,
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
                .widthIn(max = 400.dp)
                .fillMaxWidth(0.9f)
                .background_rounded(colors.bgRaised, RoundedCornerShape(6.dp))
                .border1(colors.gold.copy(alpha = 0.6f), RoundedCornerShape(6.dp))
                .clickableNoRipple { }
                .padding(14.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.width(3.dp).height(14.dp).background_rounded(colors.gold, RoundedCornerShape(1.dp)))
                Spacer(Modifier.width(7.dp))
                Text("发现新版本", color = colors.gold, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.weight(1f))
                Text("关闭", color = colors.textDim, fontSize = 10.sp, modifier = Modifier.clickableNoRipple(onDismiss))
            }
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "v$currentVersion",
                    color = colors.textDim,
                    fontSize = 10.sp,
                    fontFamily = Mono
                )
                Text(" → ", color = colors.textFaint, fontSize = 10.sp)
                Text(
                    info.tagName.ifBlank { "v${info.versionCode}" },
                    color = colors.gold,
                    fontSize = 11.sp,
                    fontFamily = Mono,
                    fontWeight = FontWeight.Bold
                )
            }
            if (info.name.isNotBlank() && info.name != info.tagName) {
                Spacer(Modifier.height(4.dp))
                Text(info.name, color = colors.text, fontSize = 10.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            if (info.body.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Box(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(max = 160.dp)
                        .background_rounded(colors.panel, RoundedCornerShape(4.dp))
                        .border1(colors.border, RoundedCornerShape(4.dp))
                        .verticalScroll(rememberScrollState())
                        .padding(8.dp)
                ) {
                    Text(
                        info.body.trim().take(2000),
                        color = colors.textDim,
                        fontSize = 9.sp,
                        lineHeight = 13.sp
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Row {
                if (info.apkUrl != null) {
                    Box(
                        Modifier
                            .background_rounded(colors.gold, RoundedCornerShape(3.dp))
                            .clickableNoRipple(onDownload)
                            .padding(horizontal = 14.dp, vertical = 7.dp)
                    ) {
                        Text("下载更新", color = colors.bg, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.width(8.dp))
                }
                Box(
                    Modifier
                        .border1(colors.border, RoundedCornerShape(3.dp))
                        .clickableNoRipple(onViewPage)
                        .padding(horizontal = 14.dp, vertical = 7.dp)
                ) {
                    Text("查看发布页", color = colors.textDim, fontSize = 10.sp)
                }
            }
            if (info.apkUrl != null) {
                Spacer(Modifier.height(6.dp))
                Text(
                    "下载完成后系统会提示安装（需允许本应用安装未知来源应用）",
                    color = colors.textFaint,
                    fontSize = 7.5.sp
                )
            }
        }
    }
}
