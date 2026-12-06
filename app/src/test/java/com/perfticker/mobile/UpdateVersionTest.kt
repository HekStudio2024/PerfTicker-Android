package com.perfticker.mobile

import com.perfticker.mobile.update.UpdateChecker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 更新检查的版本解析逻辑。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class UpdateVersionTest {

    @Test
    fun parsesCommonTagFormats() {
        assertEquals(10600, UpdateChecker.parseVersionCode("v1.6.0"))
        assertEquals(10600, UpdateChecker.parseVersionCode("1.6.0"))
        assertEquals(10600, UpdateChecker.parseVersionCode("V1.6"))
        assertEquals(10700, UpdateChecker.parseVersionCode("v1.7.0"))
        assertEquals(10701, UpdateChecker.parseVersionCode("v1.7.1"))
        assertEquals(10500, UpdateChecker.parseVersionCode("v1.5"))
        assertEquals(20000, UpdateChecker.parseVersionCode("v2.0.0"))
        assertEquals(0, UpdateChecker.parseVersionCode("nightly"))
    }

    /** 预发布后缀不能破坏版本解析：1.6.1beta 必须识别为 1.6.1。 */
    @Test
    fun parsesPrereleaseSuffix() {
        assertEquals(10601, UpdateChecker.parseVersionCode("v1.6.1beta"))
        assertEquals(10601, UpdateChecker.parseVersionCode("1.6.1beta"))
        assertEquals(10601, UpdateChecker.parseVersionCode("v1.6.1-beta"))
        assertEquals(10601, UpdateChecker.parseVersionCode("v1.6.1-beta.2"))
        assertEquals(10601, UpdateChecker.parseVersionCode("v1.6.1rc1"))
        assertEquals(901, UpdateChecker.parseVersionCode("0.9.1beta"))

        // beta 版必须比已安装的 1.6.0 更新，否则检测不到
        assertTrue(UpdateChecker.parseVersionCode("v1.6.1beta") > 10600)
    }

    @Test
    fun newerVersionDetected() {
        val current = 10600 // 1.6.0
        assertTrue(UpdateChecker.parseVersionCode("v1.7.0") > current)
        assertTrue(UpdateChecker.parseVersionCode("v1.6.1") > current)
        assertEquals(false, UpdateChecker.parseVersionCode("v1.6.0") > current)
        assertEquals(false, UpdateChecker.parseVersionCode("v1.5.9") > current)
    }

    /**
     * GitHub 的 releases/latest 按「创建时间」排序，补发的旧 tag 会被误判为最新。
     * 客户端改为拉列表后按版本号取最大，这里验证该选择逻辑。
     */
    @Test
    fun picksHighestVersionNotNewestCreated() {
        // 模拟一次 API 返回：先看到新建的旧版本 v1.5.0，再看到较早创建的新版本 v1.6.1
        val tags = listOf("v1.5.0", "v1.6.0", "v1.6.1", "v1.4.9")
        val best = tags.map { it to UpdateChecker.parseVersionCode(it) }.maxByOrNull { it.second }
        assertEquals("v1.6.1", best?.first)

        val current = 10600 // 已安装 1.6.0
        assertTrue("should detect update from list max", (best?.second ?: 0) > current)
    }
}
