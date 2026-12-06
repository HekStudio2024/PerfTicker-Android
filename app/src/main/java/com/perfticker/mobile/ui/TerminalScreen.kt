package com.perfticker.mobile.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.perfticker.mobile.data.MarketEngine
import com.perfticker.mobile.model.BookLevel
import com.perfticker.mobile.model.Period
import com.perfticker.mobile.model.ProcRow
import com.perfticker.mobile.model.Quote
import com.perfticker.mobile.model.SystemSnapshot
import com.perfticker.mobile.model.TapeEntry

/**
 * 终端界面所需的全部状态（与 ViewModel 解耦，方便预览与截图测试）。
 */
data class TerminalState(
    val snapshot: SystemSnapshot?,
    val engine: MarketEngine,
    val period: Period = Period.P1S,
    val selectedCode: String = "000001",
    val paused: Boolean = false,
    val showEconomy: Boolean = true,
    val tickMs: Long = 1000L,
    val procs: List<ProcRow> = emptyList(),
    val procQuery: String = "",
    val tape: List<TapeEntry> = emptyList(),
    val book: List<BookLevel> = emptyList(),
    val diagnostics: List<Pair<String, String>> = emptyList(),
    val coreFreqsMhz: List<Float> = emptyList()
)

/** 带 ViewModel 的根组件。 */
@Composable
fun TerminalScreen(
    vm: TerminalViewModel,
    themeMode: Int,
    onThemeChange: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    var showSettings by remember { mutableStateOf(false) }
    val st by vm.state.collectAsState()
    val engine = vm.engine
    val info = vm.sysInfo()
    val deviceName = info.getOrElse(0) { "" }
    val socName = info.getOrElse(1) { "" }
    val cpuName = info.getOrElse(2) { "" }
    val androidVer = info.getOrElse(3) { "" }

    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var updateInfo by remember { mutableStateOf<com.perfticker.mobile.update.UpdateChecker.ReleaseInfo?>(null) }
    var updateChecking by remember { mutableStateOf(false) }
    var updateMessage by remember { mutableStateOf<String?>(null) }

    // 启动时自动检查一次更新（有缓存则 6 小时内不重复请求）
    androidx.compose.runtime.LaunchedEffect(Unit) {
        when (val r = com.perfticker.mobile.update.UpdateChecker.check(
            context,
            com.perfticker.mobile.update.UpdateChecker.OWNER,
            com.perfticker.mobile.update.UpdateChecker.REPO,
            com.perfticker.mobile.BuildConfig.VERSION_CODE
        )) {
            is com.perfticker.mobile.update.UpdateChecker.Result.Available -> updateInfo = r.info
            else -> Unit
        }
    }

    fun manualCheckUpdate() {
        if (updateChecking) return
        updateChecking = true
        updateMessage = null
        scope.launch {
            when (val r = com.perfticker.mobile.update.UpdateChecker.check(
                context,
                com.perfticker.mobile.update.UpdateChecker.OWNER,
                com.perfticker.mobile.update.UpdateChecker.REPO,
                com.perfticker.mobile.BuildConfig.VERSION_CODE,
                force = true
            )) {
                is com.perfticker.mobile.update.UpdateChecker.Result.Available -> updateInfo = r.info
                is com.perfticker.mobile.update.UpdateChecker.Result.UpToDate -> updateMessage = "已是最新版本"
                is com.perfticker.mobile.update.UpdateChecker.Result.Failed -> updateMessage = "检查失败：${r.message}"
            }
            updateChecking = false
        }
    }

    Box(modifier.fillMaxSize()) {
        TerminalContent(
            st = TerminalState(
                snapshot = st.snapshot,
                engine = engine,
                period = st.period,
                selectedCode = st.selectedCode,
                paused = st.paused,
                showEconomy = st.showEconomy,
                tickMs = st.tickMs,
                procs = st.procs,
                procQuery = st.procQuery,
                tape = engine.tape.toList(),
                book = buildBook(st.snapshot),
                diagnostics = vm.diagnostics(),
                coreFreqsMhz = st.coreFreqsMhz
            ),
            themeMode = themeMode,
            callbacks = TerminalCallbacks(
                onPeriod = { vm.setPeriod(it) },
                onPause = { vm.togglePause() },
                onEconomy = { vm.toggleEconomy() },
                onSettings = { showSettings = true },
                onSelect = { vm.select(it) },
                onQuery = { vm.setQuery(it) }
            ),
            modifier = Modifier.fillMaxSize()
        )
        if (showSettings) {
            SettingsDialog(
                colors = Themes.byMode(themeMode),
                themeMode = themeMode,
                tickMs = st.tickMs,
                deviceName = deviceName,
                socName = socName,
                cpuName = cpuName,
                androidVer = androidVer,
                coreCount = st.snapshot?.cpuCoreCount ?: Runtime.getRuntime().availableProcessors(),
                showEconomy = st.showEconomy,
                onShowEconomy = { vm.setShowEconomy(it) },
                bgmEnabled = st.bgmEnabled,
                bgmTrackId = st.bgmTrackId,
                bgmTracks = vm.bgmTracks(),
                onBgmEnabled = { vm.setBgmEnabled(it) },
                onBgmTrack = { vm.setBgmTrack(it) },
                diagnostics = vm.diagnostics(),
                onTheme = onThemeChange,
                onTick = { vm.setTickMs(it) },
                onCheckUpdate = { manualCheckUpdate() },
                updateChecking = updateChecking,
                updateMessage = updateMessage,
                currentVersion = com.perfticker.mobile.BuildConfig.VERSION_NAME,
                onDismiss = { showSettings = false }
            )
        }
        updateInfo?.let { info ->
            UpdateDialog(
                colors = Themes.byMode(themeMode),
                currentVersion = com.perfticker.mobile.BuildConfig.VERSION_NAME,
                info = info,
                onDownload = {
                    val url = info.apkUrl
                    if (url != null) com.perfticker.mobile.update.UpdateChecker.openUrl(context, url)
                },
                onViewPage = {
                    val url = info.htmlUrl.ifBlank { "https://github.com/${com.perfticker.mobile.update.UpdateChecker.OWNER}/${com.perfticker.mobile.update.UpdateChecker.REPO}/releases" }
                    com.perfticker.mobile.update.UpdateChecker.openUrl(context, url)
                },
                onDismiss = { updateInfo = null }
            )
        }
    }
}

data class TerminalCallbacks(
    val onPeriod: (Period) -> Unit = {},
    val onPause: () -> Unit = {},
    val onEconomy: () -> Unit = {},
    val onSettings: () -> Unit = {},
    val onSelect: (String) -> Unit = {},
    val onQuery: (String) -> Unit = {}
)

private fun TopBarLabel(showEconomy: Boolean): String = if (showEconomy) "营收" else "隐藏"

/** 纯数据驱动的终端界面，可直接被测试/预览调用。 */
@Composable
fun TerminalContent(
    st: TerminalState,
    themeMode: Int,
    callbacks: TerminalCallbacks,
    modifier: Modifier = Modifier
) {
    val colors = Themes.byMode(themeMode)
    BoxWithConstraints(modifier.fillMaxSize().background(colors.bg)) {
        val isLandscape = maxWidth > maxHeight
        val wide = maxWidth >= 900.dp

        Column(Modifier.fillMaxSize()) {
            TopBar(
                colors = colors,
                period = st.period,
                paused = st.paused,
                economyOn = st.showEconomy,
                tickMs = st.tickMs,
                onPeriod = callbacks.onPeriod,
                onPause = callbacks.onPause,
                onEconomy = callbacks.onEconomy,
                onSettings = callbacks.onSettings,
                compact = !isLandscape && !wide
            )
            HairLine(colors)

            val snap = st.snapshot
            if (snap == null) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("正在建立实时采样…", color = colors.textDim, fontSize = 12.sp, fontFamily = Mono)
                }
                return@Column
            }

            IndexStrip(snap, st.engine, colors, isLandscape)
            HairLine(colors)

            when {
                wide -> WideBody(st, colors, snap, isLandscape)
                isLandscape -> LandscapeBody(st, colors, snap)
                else -> PortraitBody(st, colors, snap, callbacks)
            }
        }
    }
}

@Composable
private fun HairLine(colors: TerminalColors) {
    Box(Modifier.fillMaxWidth().height(0.7.dp).background(colors.border))
}

@Composable
private fun VDiv(colors: TerminalColors) {
    Box(Modifier.width(0.7.dp).fillMaxHeight().background(colors.border))
}

/** 头部指标条。 */
@Composable
private fun IndexStrip(snap: SystemSnapshot, engine: MarketEngine, colors: TerminalColors, landscape: Boolean) {
    data class H(val title: String, val value: String, val unit: String, val code: String, val suffix: String, val deltaDec: Int)

    fun nz(v: String, ok: Boolean): String = if (ok) v else "--"

    val gpuFreqOk = snap.gpuFreqMhz != null
    val gpuLoadOk = snap.gpuLoad != null
    val gpuTempOk = snap.gpuTemp != null
    val netOk = !snap.netRxMb.isNaN()
    val cpuFreqOk = snap.cpuFreqGhz > 0f

    val items = listOf(
        H("CPU 综合指数", nz(fmtNum(snap.cpuFreqGhz, 2), cpuFreqOk), "GHz", "000001", "GHz", 2),
        H("CPU 负载", fmtNum(snap.cpuLoad, 1), "%", "000002", "pt", 1),
        H("GPU 核心频率", nz(fmtNum(snap.gpuFreqMhz ?: 0f, 0), gpuFreqOk), "MHz", "600519", "MHz", 0),
        H("GPU 负载", nz(fmtNum(snap.gpuLoad ?: 0f, 1), gpuLoadOk), "%", "600521", "pt", 1),
        H("内存占用", fmtNum(snap.memPercent, 1), "%", "000003", "pt", 1),
        H("GPU 温度", nz(fmtNum(snap.gpuTemp ?: 0f, 0), gpuTempOk), "°C", "600523", "°C", 1),
        H("网络下行", nz(fmtNum(snap.netRxMb, 2), netOk), "MB/s", "300750", "MB/s", 2)
    )
    Row(
        Modifier
            .fillMaxWidth()
            .height(if (landscape) 46.dp else 44.dp)
            .background(colors.bgRaised)
    ) {
        items.forEachIndexed { i, h ->
            val bars = engine.barsFor(h.code)
            val last = engine.lastPrice[h.code] ?: 0f
            val prev = engine.prevClose[h.code] ?: last
            val pol = last - prev
            IndexCard(
                title = h.title,
                value = h.value,
                unit = h.unit,
                delta = pol,
                deltaUnit = h.suffix,
                polarity = pol,
                bars = bars,
                colors = colors,
                modifier = Modifier.weight(if (i == 0) 1.12f else 1f),
                compact = !landscape,
                deltaDec = h.deltaDec
            )
            if (i < items.size - 1) VDiv(colors)
        }
    }
}

// ---------------- 布局 ----------------

@Composable
private fun PortraitBody(st: TerminalState, colors: TerminalColors, snap: SystemSnapshot, cb: TerminalCallbacks) {
    val engine = st.engine
    val selected = engine.quotes.firstOrNull { it.code == st.selectedCode } ?: engine.quotes.first()
    val items = buildWatchItems(engine, st.coreFreqsMhz)

    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1.30f).fillMaxWidth().background(colors.panel)) {
            DetailBox(engine, selected, colors, compact = true)
        }
        HairLine(colors)
        Box(Modifier.weight(1.10f).fillMaxWidth()) {
            WatchlistPanel(
                title = "自选行情", subtitle = "WATCHLIST", count = items.size,
                items = items, selected = st.selectedCode, colors = colors,
                onSelect = cb.onSelect, dense = true
            )
        }
        HairLine(colors)
        Row(Modifier.height(96.dp).fillMaxWidth()) {
            TapePanel(st.tape.take(5), colors, Modifier.weight(1f))
            VDiv(colors)
            BookPanel(st.book, colors, Modifier.width(126.dp))
        }
        if (st.showEconomy) {
            HairLine(colors)
            EconomyPanel(snap, revenueOf(snap), 0.0, colors, false, Modifier.fillMaxWidth().height(46.dp))
            EconomyBars(snap, colors, Modifier.fillMaxWidth().height(18.dp))
        }
        HairLine(colors)
        ProcessPanel(
            procs = st.procs, query = st.procQuery, onQuery = cb.onQuery,
            colors = colors, modifier = Modifier.weight(0.85f), compact = true
        )
    }
}

@Composable
private fun LandscapeBody(st: TerminalState, colors: TerminalColors, snap: SystemSnapshot) {
    val engine = st.engine
    val selected = engine.quotes.firstOrNull { it.code == st.selectedCode } ?: engine.quotes.first()
    val items = buildWatchItems(engine, st.coreFreqsMhz)

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.weight(1f).fillMaxWidth()) {
            WatchlistPanel(
                "自选行情", "WATCHLIST", items.size, items, st.selectedCode, colors,
                {}, Modifier.width(224.dp), dense = true
            )
            VDiv(colors)
            Column(Modifier.weight(1f).fillMaxHeight().background(colors.panel)) {
                Box(Modifier.weight(1f)) { DetailBox(engine, selected, colors, compact = true) }
                if (st.showEconomy) {
                    HairLine(colors)
                    Row(Modifier.height(36.dp)) {
                        EconomyPanel(snap, revenueOf(snap), 0.0, colors, true, Modifier.width(150.dp))
                        EconomyBars(snap, colors, Modifier.weight(1f))
                    }
                }
            }
            VDiv(colors)
            Column(Modifier.width(118.dp).fillMaxHeight()) {
                Box(Modifier.weight(1.25f)) { BookPanel(st.book, colors, Modifier.fillMaxSize()) }
                HairLine(colors)
                Box(Modifier.weight(1f)) { TapePanel(st.tape, colors, Modifier.fillMaxSize()) }
            }
        }
        HairLine(colors)
        ProcessPanel(
            procs = st.procs, query = st.procQuery, onQuery = {},
            colors = colors, modifier = Modifier.height(140.dp), compact = true
        )
    }
}

@Composable
private fun WideBody(st: TerminalState, colors: TerminalColors, snap: SystemSnapshot, landscape: Boolean) {
    val engine = st.engine
    val selected = engine.quotes.firstOrNull { it.code == st.selectedCode } ?: engine.quotes.first()
    val items = buildWatchItems(engine, st.coreFreqsMhz)

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.weight(1f)) {
            WatchlistPanel(
                "自选行情", "WATCHLIST", items.size, items, st.selectedCode, colors,
                {}, Modifier.width(258.dp)
            )
            VDiv(colors)
            Column(Modifier.weight(1f).fillMaxHeight().background(colors.panel)) {
                Box(Modifier.weight(1f)) { DetailBox(engine, selected, colors, compact = false) }
                if (st.showEconomy) {
                    HairLine(colors)
                    Row(Modifier.height(48.dp)) {
                        EconomyPanel(snap, revenueOf(snap), 0.0, colors, false, Modifier.width(186.dp))
                        EconomyBars(snap, colors, Modifier.weight(1f))
                    }
                }
            }
            VDiv(colors)
            Column(Modifier.width(146.dp).fillMaxHeight()) {
                Box(Modifier.weight(1.25f)) { BookPanel(st.book, colors, Modifier.fillMaxSize()) }
                HairLine(colors)
                Box(Modifier.weight(1f)) { TapePanel(st.tape, colors, Modifier.fillMaxSize()) }
            }
        }
        HairLine(colors)
        ProcessPanel(
            procs = st.procs, query = st.procQuery, onQuery = {},
            colors = colors, modifier = Modifier.height(if (landscape) 160.dp else 200.dp)
        )
    }
}

@Composable
private fun DetailBox(engine: MarketEngine, quote: Quote, colors: TerminalColors, compact: Boolean) {
    val price = engine.lastPrice[quote.code] ?: 0f
    val prev = engine.prevClose[quote.code] ?: 0f
    DetailPanel(
        quote = quote,
        price = price,
        change = price - prev,
        changePct = if (prev == 0f) 0f else (price - prev) / prev * 100f,
        decimals = decimalsFor(quote),
        bars = engine.barsFor(quote.code),
        ma5 = engine.movingAverage(quote.code, 5),
        ma10 = engine.movingAverage(quote.code, 10),
        ma20 = engine.movingAverage(quote.code, 20),
        colors = colors,
        compact = compact
    )
}

// ---------------- 数据组装 ----------------

fun decimalsFor(q: Quote): Int = when (q.unit) {
    "GHz" -> 2
    "%" -> 1
    "MHz" -> 0
    "°C" -> 0
    "W" -> 2
    "GB" -> 2
    "MB/s" -> 2
    "ms" -> 1
    else -> 2
}

fun buildWatchItems(engine: MarketEngine, coreFreqsMhz: List<Float> = emptyList()): List<WatchItem> {
    return engine.quotes.map { q ->
        val valid = q.code !in engine.invalidCodes
        val price = engine.lastPrice[q.code] ?: 0f
        val prev = engine.prevClose[q.code] ?: 0f
        val change = price - prev
        // 逐核行情：把该核当前频率作为附加信息展示
        val extra = if (q.group == Quote.Group.CPU && q.code.startsWith("0001")) {
            val idx = q.code.substring(4).toIntOrNull()?.minus(1) ?: -1
            val mhz = coreFreqsMhz.getOrNull(idx) ?: 0f
            if (mhz > 0) "${mhz.toInt()}M" else null
        } else null
        WatchItem(
            quote = q,
            price = price,
            change = change,
            changePct = if (prev == 0f) 0f else change / prev * 100f,
            unit = unitSuffix(q),
            decimals = decimalsFor(q),
            bars = engine.barsFor(q.code),
            spark = engine.barsFor(q.code),
            valid = valid,
            extra = extra
        )
    }
}

fun unitSuffix(q: Quote): String = when (q.unit) {
    "GHz" -> "GHz"
    "%" -> "pt"
    "MHz" -> "MHz"
    "°C" -> "°C"
    "W" -> "W"
    "GB" -> "GB"
    "MB/s" -> "MB/s"
    "ms" -> "ms"
    else -> ""
}

/** 营收：把系统负载折算成「营收」，是原版的核心趣味。 */
fun revenueOf(s: SystemSnapshot?): Double {
    if (s == null) return 0.0
    val cpu = s.cpuLoad * 3.51 + s.cpuFreqGhz * 12.0
    val gpu = (s.gpuLoad ?: 0f) * 4.72
    val mem = s.memPercent * 2.14
    val io = s.diskIoMb * 8.3
    val net = -s.netRxMb * 6.4
    return 100_000 + (cpu + gpu + mem + io + net)
}

/** 五档盘口：卖盘用 CPU 负载、买盘用内存占用。 */
fun buildBook(s: SystemSnapshot?): List<BookLevel> {
    if (s == null) return emptyList()
    val per = s.cpuLoad
    return listOf(
        BookLevel("卖5", per * 1.18f, 0.9f),
        BookLevel("卖4", per * 1.12f, 0.8f),
        BookLevel("卖3", per * 1.07f, 0.7f),
        BookLevel("卖2", per * 1.03f, 0.6f),
        BookLevel("卖1", per * 1.01f, 0.5f),
        BookLevel("买1", s.memPercent, 0.5f),
        BookLevel("买2", s.memPercent * 0.97f, 0.6f),
        BookLevel("买3", s.memPercent * 0.94f, 0.7f),
        BookLevel("买4", s.memPercent * 0.91f, 0.8f),
        BookLevel("买5", s.memPercent * 0.88f, 0.9f)
    )
}
