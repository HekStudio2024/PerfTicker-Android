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

    @Test
    fun newerVersionDetected() {
        val current = 10600 // 1.6.0
        assertTrue(UpdateChecker.parseVersionCode("v1.7.0") > current)
        assertTrue(UpdateChecker.parseVersionCode("v1.6.1") > current)
        assertEquals(false, UpdateChecker.parseVersionCode("v1.6.0") > current)
        assertEquals(false, UpdateChecker.parseVersionCode("v1.5.9") > current)
    }
}
