package com.dramaflow.app.content

import com.bytedance.sdk.shortplay.api.PSSDK
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ShortDramaSdkPolicyTest {
    @Test
    fun mapsSupportedUiLanguagesAndFallsBackForUnsupportedFrench() {
        assertEquals(listOf("en"), ShortDramaSdkManager.contentLanguagesFor("en"))
        assertEquals(listOf("pt"), ShortDramaSdkManager.contentLanguagesFor("pt-BR"))
        assertEquals(listOf("es"), ShortDramaSdkManager.contentLanguagesFor("es"))
        assertEquals(listOf("in"), ShortDramaSdkManager.contentLanguagesFor("id"))
        assertEquals(listOf("zh_hans"), ShortDramaSdkManager.contentLanguagesFor("zh-CN"))
        assertEquals(listOf("zh_hant"), ShortDramaSdkManager.contentLanguagesFor("zh-TW"))
        assertEquals(listOf("ar"), ShortDramaSdkManager.contentLanguagesFor("ar"))
        // French is not in Dramaverse's supported content language list; fall back to English so feed is never empty.
        assertEquals(listOf("en"), ShortDramaSdkManager.contentLanguagesFor("fr"))
        assertEquals(listOf("en"), ShortDramaSdkManager.contentLanguagesFor("de-DE"))
    }

    @Test
    fun detectsRegionUnsupportedPlaybackErrorsAccurately() {
        assertTrue(ShortDramaSdkManager.isRegionUnsupportedError(PSSDK.ErrorInfo.ERROR_CODE_CURRENT_COUNTRY_NOT_SUPPORT, ""))
        assertTrue(ShortDramaSdkManager.isRegionUnsupportedError(10011, "Currently Not Available In Your Region"))
        assertTrue(ShortDramaSdkManager.isRegionUnsupportedError(-1, "Currently not available in your region"))
        assertFalse(ShortDramaSdkManager.isRegionUnsupportedError(-1, "Unable to resolve host"))
    }
}
