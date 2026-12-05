package com.perfticker.mobile

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.perfticker.mobile.data.MarketEngine
import com.perfticker.mobile.data.ProcSampler
import com.perfticker.mobile.data.SysSampler
import com.perfticker.mobile.model.Period
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 采样器健壮性：在完全没有 /proc、/sys（Host JVM 环境）时也必须不崩溃、优雅降级。
 * 这正好对应真机中被 SELinux 限制的场景。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SamplerRobustnessTest {

    private fun ctx(): Context = ApplicationProvider.getApplicationContext()

    @Test
    fun sysSamplerNeverThrows() {
        val s = SysSampler(ctx())
        // 连续采样多轮，模拟真实循环
        repeat(3) {
            val (load, cores) = s.cpuLoads()
            assertTrue("cpu load in range", load in 0f..100f)
            assertTrue("core count matches", cores.isNotEmpty())
            cores.forEach { assertTrue("core load in range", it in 0f..100f) }

            val mem = s.memInfo()
            assertTrue("mem percent in range", mem.percent in 0f..100f)
            assertTrue("mem total positive", mem.totalGb > 0f)

            val net = s.netIo()
            // 读不到时用 NaN 标记，绝不能是负数之外的无意义大数
            if (!net.rxMbS.isNaN()) assertTrue("net >= 0", net.rxMbS >= 0f)

            val disk = s.diskIo()
            if (!disk.readMbS.isNaN()) assertTrue("disk >= 0", disk.readMbS >= 0f)

            val freqs = s.coreFreqsKhz()
            assertTrue("freq array sized", freqs.size == Runtime.getRuntime().availableProcessors())

            val mhz = s.coreFreqsMhz()
            assertTrue("core freq list sized", mhz.isNotEmpty())

            val ghz = s.cpuFreqGhz()
            assertTrue("cpu freq non-negative", ghz >= 0f)

            val t = s.cpuTempC()
            assertTrue("temp sane", t == 0f || t in 10f..120f)
        }
        assertNotNull(s.diagnostics)
        assertTrue("diagnostics filled", s.diagnostics.isNotEmpty())
    }

    @Test
    fun procSamplerNeverThrows() {
        val p = ProcSampler(ctx())
        val rows = p.sample()
        // 极端情况下也应至少给出本应用一行
        assertTrue("proc list not empty", rows.isNotEmpty())
        rows.forEach {
            it.name.isNotBlank()
            assertTrue("pid positive", it.pid > 0)
            assertTrue("cpu non-negative", it.cpuPercent >= 0f)
            assertTrue("mem non-negative", it.memMb >= 0f)
        }
    }

    @Test
    fun engineHandlesMissingGpu() {
        val e = MarketEngine(8)
        e.reset(Period.P1S)
        val s = SysSampler(ctx())
        repeat(5) { i ->
            val snap = com.perfticker.mobile.model.SystemSnapshot(
                cpuLoad = 50f, cpuTemp = 45f, cpuFreqGhz = 0f,
                memPercent = 60f, memUsedGb = 4f, memTotalGb = 8f,
                gpuLoad = null, gpuTemp = null, gpuFreqMhz = null,
                diskIoMb = Float.NaN, netRxMb = Float.NaN, netTxMb = Float.NaN,
                batteryPercent = 80, batteryTemp = 30f, powerW = 2f,
                cpuCoreCount = 8, memAvailGb = 4f, memCachedGb = 1f, swapPercent = 0f,
                uptimeMs = 1000L, rxTotalGb = 0.0, txTotalGb = 0.0
            )
            e.ingest(snap, List(8) { 50f }, List(8) { 1200f }, 1_000_000L + i * 1000L)
        }
        // GPU 读不到 → 相关通道标记无效
        assertTrue("gpu freq marked invalid", "600519" in e.invalidCodes)
        assertTrue("gpu load marked invalid", "600521" in e.invalidCodes)
        assertTrue("cpu freq marked invalid", "000001" in e.invalidCodes)
        // 读不到的通道不能产生 NaN 价格
        e.lastPrice.forEach { (k, v) -> assertFalse("price not NaN for $k", v.isNaN()) }
    }
}
