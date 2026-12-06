package com.perfticker.mobile

import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import com.perfticker.mobile.ui.TerminalScreen
import com.perfticker.mobile.ui.TerminalViewModel

class MainActivity : ComponentActivity() {
    private var vmRef: TerminalViewModel? = null

    override fun onStart() {
        super.onStart()
        vmRef?.onBgmResume()
    }

    override fun onStop() {
        vmRef?.onBgmPause()
        super.onStop()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // 终端风格：系统栏一律深色 + 浅色图标
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT)
        )
        super.onCreate(savedInstanceState)
        setContent {
            val vm: TerminalViewModel = viewModel()
            vmRef = vm
            var themeMode by remember { mutableIntStateOf(vm.loadPrefs()) }
            Box(Modifier.fillMaxSize().systemBarsPadding()) {
                TerminalScreen(
                    vm = vm,
                    themeMode = themeMode,
                    onThemeChange = {
                        themeMode = it
                        vm.setTheme(it)
                    }
                )
            }
        }
    }
}
