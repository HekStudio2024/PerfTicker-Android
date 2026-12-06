package com.perfticker.mobile.ui

import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.perfticker.mobile.data.MarketEngine
import com.perfticker.mobile.data.ProcSampler
import com.perfticker.mobile.data.SysSampler
import com.perfticker.mobile.model.Period
import com.perfticker.mobile.model.ProcRow
import com.perfticker.mobile.model.SystemSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicLong

/**
 * 终端主状态。
 */
data class TerminalUiState(
    val snapshot: SystemSnapshot? = null,
    val coreLoads: List<Float> = emptyList(),
    val coreFreqsMhz: List<Float> = emptyList(),
    val period: Period = Period.P1S,
    val selectedCode: String = "000001",
    val paused: Boolean = false,
    val showEconomy: Boolean = true,
    val bgmEnabled: Boolean = false,
    val bgmTrackId: String = "title",
    val procs: List<ProcRow> = emptyList(),
    val procQuery: String = "",
    val frame: Long = 0L,
    val tickMs: Long = 1000L,
    val sampleMs: Long = 0L
)

class TerminalViewModel(app: Application) : AndroidViewModel(app) {

    private val sys = SysSampler(app)
    private val proc = ProcSampler(app)
    val engine = MarketEngine(Runtime.getRuntime().availableProcessors())
    private val bgm = com.perfticker.mobile.audio.BgmPlayer(app)

    fun bgmTracks(): List<com.perfticker.mobile.audio.BgmPlayer.Track> = bgm.tracks()

    fun setBgmEnabled(on: Boolean) {
        prefs.edit().putBoolean("bgmEnabled", on).apply()
        _state.value = _state.value.copy(bgmEnabled = on)
        bgm.apply(on, _state.value.bgmTrackId)
    }

    fun setBgmTrack(id: String) {
        prefs.edit().putString("bgmTrack", id).apply()
        _state.value = _state.value.copy(bgmTrackId = id)
        bgm.apply(_state.value.bgmEnabled, id)
    }

    /** 界面可见性变化时调用，保证切到后台时不放音乐。 */
    fun onBgmPause() = bgm.onPause()
    fun onBgmResume() = bgm.onResume()

    private val _state = MutableStateFlow(TerminalUiState(period = Period.P1S))
    val state: StateFlow<TerminalUiState> = _state.asStateFlow()

    private var samplingJob: Job? = null
    private val frameCounter = AtomicLong(0)

    private var batteryPct = 0
    private var batteryTempC = 0f

    private val batteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context?, intent: Intent?) {
            val i = intent ?: return
            val level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
            if (level >= 0 && scale > 0) batteryPct = (level * 100 / scale)
            val t = i.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0)
            if (t > 0) batteryTempC = t / 10f
        }
    }

    init {
        viewModelScope.launch(Dispatchers.IO) { proc.warmLabels() }
        registerBattery()
        readBatteryOnce()
        start()
    }

    private fun registerBattery() {
        try {
            val f = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
            getApplication<Application>().registerReceiver(batteryReceiver, f)
        } catch (_: Exception) {
        }
    }

    private fun readBatteryOnce() {
        try {
            val bm = getApplication<Application>().getSystemService(Context.BATTERY_SERVICE) as BatteryManager
            batteryPct = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
                .takeIf { it in 0..100 } ?: batteryPct
            val intent = getApplication<Application>().registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            val t = intent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0
            if (t > 0) batteryTempC = t / 10f
        } catch (_: Exception) {
        }
    }

    fun start() {
        if (samplingJob?.isActive == true) return
        samplingJob = viewModelScope.launch(Dispatchers.Default) {
            var procCounter = 0
            while (isActive) {
                val t0 = System.currentTimeMillis()
                if (!_state.value.paused) {
                    val snap = withContext(Dispatchers.IO) {
                        val (total, cores) = sys.cpuLoads()
                        val coreMhz = sys.coreFreqsMhz()
                        val mem = sys.memInfo()
                        val net = sys.netIo()
                        val disk = sys.diskIo()
                        val gpuL = sys.gpuLoad()
                        val gpuF = sys.gpuFreqMhz()
                        val gpuT = sys.gpuTemp()
                        val freq = sys.cpuFreqGhz()
                        val cpuT = sys.cpuTempC()
                        val power = estimatePower(total, freq, gpuL, batteryTempC)
                        Triple(
                            SystemSnapshot(
                                cpuLoad = total,
                                cpuTemp = if (cpuT > 0) cpuT else batteryTempC,
                                // 读不到频率时不再伪造 2.8GHz，交给界面显示 --
                                cpuFreqGhz = freq,
                                memPercent = mem.percent,
                                memUsedGb = mem.usedGb,
                                memTotalGb = mem.totalGb,
                                gpuLoad = gpuL,
                                gpuTemp = gpuT,
                                gpuFreqMhz = gpuF,
                                diskIoMb = disk.readMbS,
                                netRxMb = net.rxMbS,
                                netTxMb = net.txMbS,
                                batteryPercent = batteryPct,
                                batteryTemp = batteryTempC,
                                powerW = power,
                                cpuCoreCount = Runtime.getRuntime().availableProcessors(),
                                memAvailGb = mem.availGb,
                                memCachedGb = mem.cachedGb,
                                swapPercent = mem.swapPercent,
                                uptimeMs = android.os.SystemClock.elapsedRealtime(),
                                rxTotalGb = net.rxTotalGb,
                                txTotalGb = net.txTotalGb
                            ),
                            cores,
                            coreMhz
                        )
                    }
                    val snapshot = snap.first
                    engine.ingest(snapshot, snap.second, snap.third)

                    // 每 5 个 tick 采样一次进程列表（进程扫描较重）
                    var procs = _state.value.procs
                    if (procCounter % 5 == 0) {
                        procs = withContext(Dispatchers.IO) { proc.sample() }
                    }
                    procCounter++

                    _state.value = _state.value.copy(
                        snapshot = snapshot,
                        coreLoads = snap.second,
                        coreFreqsMhz = snap.third,
                        procs = procs,
                        frame = frameCounter.incrementAndGet()
                    )
                }
                val elapsed = System.currentTimeMillis() - t0
                _state.value = _state.value.copy(sampleMs = elapsed)
                delay((_state.value.tickMs - elapsed).coerceIn(50L, 2000L))
            }
        }
    }

    /** 粗略功耗估算：SoC 静态功耗 + CPU 负载 + GPU 负载。 */
    private fun estimatePower(cpuLoad: Float, freq: Float, gpuLoad: Float?, battTemp: Float): Float {
        val base = 0.9f
        val cpu = cpuLoad / 100f * 3.2f
        val gpu = (gpuLoad ?: 0f) / 100f * 2.4f
        val heat = ((battTemp - 30f) * 0.05f).coerceIn(0f, 1.5f)
        return base + cpu + gpu + heat
    }

    fun select(code: String) {
        _state.value = _state.value.copy(selectedCode = code)
    }

    fun setPeriod(p: Period) {
        engine.reset(p)
        _state.value = _state.value.copy(period = p)
    }

    fun togglePause() {
        _state.value = _state.value.copy(paused = !_state.value.paused)
    }

    fun toggleEconomy() {
        val on = !_state.value.showEconomy
        prefs.edit().putBoolean("showEconomy", on).apply()
        _state.value = _state.value.copy(showEconomy = on)
    }

    fun setQuery(q: String) {
        _state.value = _state.value.copy(procQuery = q)
    }

    fun setTickMs(ms: Long) {
        prefs.edit().putLong("tick", ms).apply()
        _state.value = _state.value.copy(tickMs = ms)
    }

    /** 设备信息：(机型, SoC, CPU, Android 版本) */
    fun sysInfo(): List<String> = listOf(
        "${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}".trim(),
        sys.socModel,
        sys.cpuName,
        "Android ${android.os.Build.VERSION.RELEASE} (API ${android.os.Build.VERSION.SDK_INT})"
    )

    fun setTheme(mode: Int) {
        prefs.edit().putInt("theme", mode).apply()
        _state.value = _state.value.copy()
    }

    private val prefs by lazy {
        getApplication<Application>().getSharedPreferences("perfticker", Context.MODE_PRIVATE)
    }

    fun setShowEconomy(on: Boolean) {
        prefs.edit().putBoolean("showEconomy", on).apply()
        _state.value = _state.value.copy(showEconomy = on)
    }

    /** 采样路径诊断信息，供设置页排查「读不到」的问题。 */
    fun diagnostics(): List<Pair<String, String>> = sys.diagnostics.map { it.key to it.value }

    fun loadPrefs(): Int {
        val theme = prefs.getInt("theme", 0)
        val tick = prefs.getLong("tick", 1000L)
        val showEconomy = prefs.getBoolean("showEconomy", true)
        val bgmEnabled = prefs.getBoolean("bgmEnabled", false)
        val bgmTrack = prefs.getString("bgmTrack", "title") ?: "title"
        _state.value = _state.value.copy(
            tickMs = tick,
            showEconomy = showEconomy,
            bgmEnabled = bgmEnabled,
            bgmTrackId = bgmTrack
        )
        // 恢复上次的音乐设置（默认关闭，不打扰用户）
        if (bgmEnabled) bgm.apply(true, bgmTrack)
        return theme
    }

    override fun onCleared() {
        try {
            getApplication<Application>().unregisterReceiver(batteryReceiver)
        } catch (_: Exception) {
        }
        bgm.release()
        samplingJob?.cancel()
        super.onCleared()
    }
}
