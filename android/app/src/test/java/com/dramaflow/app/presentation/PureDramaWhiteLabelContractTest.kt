package com.dramaflow.app.presentation

import org.junit.Assert.assertEquals
import org.junit.Test

class PureDramaWhiteLabelContractTest {
    @Test
    fun mainNavigationContainsExpectedTabsWithRewardsPlaceholder() {
        val tabNames = DramaAppActivity.MainTab.entries.map { it.name }
        assertEquals(listOf("DISCOVER", "HOME", "TASKS", "PROFILE"), tabNames)
    }

    @Test
    fun browseHeaderScrollTopMatchesHeaderAndOptionalCategories() {
        assertEquals(68, RocketBrowseHeaderLayoutPolicy.scrollTopDp(hasCategories = false))
        assertEquals(116, RocketBrowseHeaderLayoutPolicy.scrollTopDp(hasCategories = true))
    }
}
