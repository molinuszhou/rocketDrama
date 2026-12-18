package com.dramaflow.app.analytics

import com.appsflyer.AdRevenueScheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class AppsFlyerStandardAdRevenueTest {
    @Test
    fun buildsStandardAdRevenueSchemeParams() {
        val params = EngagementAnalytics.standardAdRevenueParams(
            adUnitId = "n1hsg0ecuc6fsp",
            adType = "RewardedVideo",
            placement = "rv_episode_pass",
            country = "SG",
        )
        assertEquals("n1hsg0ecuc6fsp", params[AdRevenueScheme.AD_UNIT])
        assertEquals("RewardedVideo", params[AdRevenueScheme.AD_TYPE])
        assertEquals("rv_episode_pass", params[AdRevenueScheme.PLACEMENT])
        assertEquals("SG", params[AdRevenueScheme.COUNTRY])
        assertEquals(4, params.size)
    }

    @Test
    fun omitsBlankOptionalFields() {
        val params = EngagementAnalytics.standardAdRevenueParams(
            adUnitId = "n1hsg0ecuc68h3",
            adType = "Interstitial",
            placement = "int_theater_switch",
            country = "",
        )
        assertFalse(params.containsKey(AdRevenueScheme.COUNTRY))
        assertEquals(3, params.size)
    }
}
