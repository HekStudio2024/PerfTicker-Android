package com.perfticker.mobile

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.perfticker.mobile.data.MarketEngine
import com.perfticker.mobile.model.BookLevel
import com.perfticker.mobile.model.Period
import com.perfticker.mobile.model.ProcRow
import com.perfticker.mobile.model.SystemSnapshot
import com.perfticker.mobile.ui.TerminalCallbacks
import com.perfticker.mobile.ui.TerminalContent
import com.perfticker.mobile.ui.TerminalState
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.math.sin
import kotlin.random.Random

/**
 * 离线渲染校验（本机无硬件虚拟化，跑不了 emulator）。
 * 用 Robolectric + 真实 Activity，把界面 draw 进 Bitmap 落盘。
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class ScreenshotTest {

    @get:Rule
    val rule = androidx.compose.ui.test.junit4.createAndroidComposeRule<ComponentActivity>()

    private fun save(name: String, bitmap: Bitmap) {
        val dir = File("build/screenshots").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun captureView(name: String, themeMode: Int) {
        rule.mainClock.autoAdvance = false
        rule.mainClock.advanceTimeByFrame()
        rule.mainClock.advanceTimeByFrame()
        rule.mainClock.advanceTimeByFrame()
        val view = rule.activity.window.decorView
        val w = view.width
        val h = view.height
        require(w > 0 && h > 0) { "view not laid out: ${w}x$h" }
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        view.draw(canvas)
        save(name, bmp)
    }

    private fun buildState(): TerminalState {
        val cores = 8
        val engine = MarketEngine(cores)
        engine.reset(Period.P1S)
        val rnd = Random(42)
        val start = System.currentTimeMillis() - 100_000
        var lastSnap: SystemSnapshot? = null
        var load = 42f
        for (i in 0 until 100) {
            load = (load + (rnd.nextFloat() - 0.5f) * 16f).coerceIn(8f, 92f)
            val mem = (74f + sin(i / 7f) * 8f + rnd.nextFloat() * 3f).coerceIn(30f, 96f)
            val gpu = (load * 1.3f + rnd.nextFloat() * 12f).coerceIn(0f, 100f)
            val snap = SystemSnapshot(
                cpuLoad = load,
                cpuTemp = 54f + load * 0.2f,
                cpuFreqGhz = 2.2f + load / 100f * 0.9f,
                memPercent = mem,
                memUsedGb = mem / 100f * 11.6f,
                memTotalGb = 11.6f,
                gpuLoad = gpu,
                gpuTemp = 46f + gpu * 0.15f,
                gpuFreqMhz = 420f + gpu * 3.4f,
                diskIoMb = rnd.nextFloat() * 24f,
                netRxMb = rnd.nextFloat() * 3.2f,
                netTxMb = rnd.nextFloat() * 0.9f,
                batteryPercent = 76,
                batteryTemp = 31.5f,
                powerW = 2.2f + load * 0.03f + gpu * 0.02f,
                cpuCoreCount = cores,
                memAvailGb = 11.6f - mem / 100f * 11.6f,
                memCachedGb = 2.4f,
                swapPercent = 31f,
                uptimeMs = 3_600_000L,
                rxTotalGb = 1.2,
                txTotalGb = 0.4
            )
            val coreLoads = List(cores) { c -> (load + (rnd.nextFloat() - 0.5f) * 40f + c * 2f).coerceIn(0f, 100f) }
            engine.ingest(snap, coreLoads, List(cores) { 1200f + it * 80f }, start + i * 1000L)
            lastSnap = snap
        }
        val book = listOf("卖5", "卖4", "卖3", "卖2", "卖1", "买1", "买2", "买3", "买4", "买5")
            .mapIndexed { i, label -> BookLevel(label, lastSnap!!.cpuLoad * (0.9f + i * 0.03f), 0.85f - i * 0.06f) }
        val procs = listOf(
            ProcRow(1, "init", 0.1f, 2.4f, 1),
            ProcRow(2145, "com.android.systemui", 12.4f, 186.2f, 78),
            ProcRow(3321, "com.tencent.mm", 8.1f, 412.7f, 64),
            ProcRow(2210, "surfaceflinger", 6.8f, 92.1f, 12),
            ProcRow(4410, "system_server", 5.2f, 224.6f, 156),
            ProcRow(5561, "com.perfticker.mobile", 3.4f, 78.9f, 28),
            ProcRow(6120, "kworker/u16:3", 1.2f, 0.0f, 1),
            ProcRow(7001, "com.miui.home", 0.9f, 132.4f, 40),
            ProcRow(8012, "netd", 0.4f, 18.2f, 8)
        )
        return TerminalState(
            snapshot = lastSnap,
            engine = engine,
            period = Period.P1S,
            selectedCode = "000002",
            procs = procs,
            tape = engine.tape.toList(),
            book = book
        )
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp-xxhdpi")
    fun renderPortrait() {
        val st = buildState()
        rule.setContent { TerminalContent(st, 0, TerminalCallbacks(), Modifier.fillMaxSize()) }
        captureView("portrait", 0)
    }

    @Test
    @Config(qualifiers = "w891dp-h411dp-xxhdpi")
    fun renderLandscape() {
        val st = buildState()
        rule.setContent { TerminalContent(st, 0, TerminalCallbacks(), Modifier.fillMaxSize()) }
        captureView("landscape", 0)
    }

    @Test
    @Config(qualifiers = "w1024dp-h768dp-mdpi")
    fun renderTablet() {
        val st = buildState()
        rule.setContent { TerminalContent(st, 1, TerminalCallbacks(), Modifier.fillMaxSize()) }
        captureView("tablet", 1)
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp-xxhdpi")
    fun renderCyanTheme() {
        val st = buildState()
        rule.setContent { TerminalContent(st, 2, TerminalCallbacks(), Modifier.fillMaxSize()) }
        captureView("portrait_cyan", 2)
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp-xxhdpi")
    fun renderSettings() {
        val colors = com.perfticker.mobile.ui.Themes.byMode(0)
        rule.setContent {
            androidx.compose.foundation.layout.Box(
                Modifier
                    .fillMaxSize()
                    .then(Modifier.background(colors.bg))
            ) {
                com.perfticker.mobile.ui.SettingsDialog(
                    colors = colors,
                    themeMode = 0,
                    tickMs = 1000L,
                    deviceName = "Xiaomi 14",
                    socName = "SM8650",
                    cpuName = "QTI SM8650",
                    androidVer = "Android 15 (API 35)",
                    coreCount = 8,
                    showEconomy = true,
                    onShowEconomy = {},
                    bgmEnabled = true,
                    bgmTrackId = "title",
                    bgmTracks = com.perfticker.mobile.audio.BgmPlayer.TRACKS,
                    onBgmEnabled = {},
                    onBgmTrack = {},
                    diagnostics = listOf(
                        "/proc/net/dev" to "denied",
                        "/proc/diskstats" to "denied",
                        "/proc/stat" to "ok",
                        "/sys cpufreq" to "denied",
                        "time_in_state" to "denied",
                        "/sys thermal" to "ok",
                        "/proc/pid/stat" to "denied",
                        "TrafficStats" to "ok",
                        "GPU sysfs" to "unsupported"
                    ),
                    onTheme = {},
                    onTick = {},
                    onCheckUpdate = {},
                    updateChecking = false,
                    updateMessage = "已是最新版本",
                    currentVersion = "1.6.0",
                    onDismiss = {}
                )
            }
        }
        captureView("settings", 0)
    }
}
