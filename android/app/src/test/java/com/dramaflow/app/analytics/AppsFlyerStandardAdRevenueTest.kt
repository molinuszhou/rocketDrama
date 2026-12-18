package com.dramaflow.app.analytics

import com.appsflyer.AFAdRevenueData
import com.appsflyer.AdRevenueScheme
import com.appsflyer.MediationNetwork
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppsFlyerStandardAdRevenueTest {
    @Test
    fun buildsStandardAdRevenueSchemeParamsAndValidatesData() {
        val data = AFAdRevenueData("Admob", MediationNetwork.TOPON, "USD", 0.0125)
        assertTrue(data.areAllFieldsValid())

        val params = EngagementAnalytics.standardAdRevenueParams(
            adUnitId = "n1hsg0ecuc6fsp",
            adType = "RewardedVideo",
            placement = "rv_episode_pass",
            country = "sg",
        )
        assertEquals("SG", params[AdRevenueScheme.COUNTRY])
        assertEquals("n1hsg0ecuc6fsp", params[AdRevenueScheme.AD_UNIT])
        assertEquals("RewardedVideo", params[AdRevenueScheme.AD_TYPE])
        assertEquals("rv_episode_pass", params[AdRevenueScheme.PLACEMENT])
        assertEquals(4, params.size)
    }

    @Test
    fun omitsBlankOptionalFields() {
        val params = EngagementAnalytics.standardAdRevenueParams(
            adUnitId = "n1hsg0ecuc68h3",
            adType = "Interstitial",
            placement = "int_theater_switch",
            country = " ",
        )
        assertFalse(params.containsKey(AdRevenueScheme.COUNTRY))
        assertEquals(3, params.size)
    }
}
