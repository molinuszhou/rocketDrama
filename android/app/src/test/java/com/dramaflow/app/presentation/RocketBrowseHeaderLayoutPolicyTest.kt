package com.dramaflow.app.presentation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RocketBrowseHeaderLayoutPolicyTest {
    @Test fun theaterContentClearsWalletAndCategories() {
        assertEquals(120, RocketBrowseHeaderLayoutPolicy.HEADER_HEIGHT_DP)
        assertEquals(48, RocketBrowseHeaderLayoutPolicy.CATEGORIES_HEIGHT_DP)
        assertEquals(176, RocketBrowseHeaderLayoutPolicy.scrollTopDp(hasCategories = true))
        assertEquals(8, RocketBrowseHeaderLayoutPolicy.scrollTopDp(true) -
            RocketBrowseHeaderLayoutPolicy.HEADER_HEIGHT_DP - RocketBrowseHeaderLayoutPolicy.CATEGORIES_HEIGHT_DP)
    }

    @Test fun homeAndProfileKeepTheirExistingScrollReservation() {
        assertEquals(128, RocketBrowseHeaderLayoutPolicy.scrollTopDp(hasCategories = false))
    }

    @Test fun walletAndSearchKeep44DpTouchTargets() {
        assertEquals(44, RocketBrowseHeaderLayoutPolicy.TOUCH_TARGET_DP)
    }

    @Test fun narrowPhonesStillGiveMoneyAnIndependentSlot() {
        for (width in listOf(280, 320, 360, 393, 412, 600, 840)) {
            assertTrue("Amount slot at $width dp must remain at least 110dp",
                RocketBrowseHeaderLayoutPolicy.amountSlotWidthDp(width, includeSearch = true) >= 110)
            assertEquals(50, RocketBrowseHeaderLayoutPolicy.amountSlotWidthDp(width, false) -
                RocketBrowseHeaderLayoutPolicy.amountSlotWidthDp(width, true))
        }
    }

    @Test fun commonLongBrlAndIdrAmountsHaveMoreRoomThanBefore() {
        assertEquals(150, RocketBrowseHeaderLayoutPolicy.amountSlotWidthDp(320, includeSearch = true))
        assertEquals(190, RocketBrowseHeaderLayoutPolicy.amountSlotWidthDp(360, includeSearch = true))
        // No translated brand title shares this slot. Glyph fitting is Android autosize's
        // responsibility; this check protects geometry rather than claiming font rendering.
        assertTrue(RocketBrowseHeaderLayoutPolicy.amountSlotWidthDp(320, true) >
            RocketBrowseHeaderLayoutPolicy.TOUCH_TARGET_DP * 3)
    }

    @Test fun invalidTinyWidthDoesNotProduceNegativeLayoutDimensions() {
        assertEquals(0, RocketBrowseHeaderLayoutPolicy.amountSlotWidthDp(80, includeSearch = true))
    }

    @Test fun largeFontScalesHideOnlyTheOptionalEyebrow() {
        for (scale in listOf(0.85f, 1f, 1.2f)) {
            assertTrue(RocketBrowseHeaderLayoutPolicy.showBalanceEyebrow(scale))
        }
        for (scale in listOf(1.21f, 1.3f, 1.5f, 2f, Float.NaN, Float.POSITIVE_INFINITY, 0f)) {
            assertTrue(!RocketBrowseHeaderLayoutPolicy.showBalanceEyebrow(scale))
            assertEquals(120, RocketBrowseHeaderLayoutPolicy.HEADER_HEIGHT_DP)
            assertEquals(44, RocketBrowseHeaderLayoutPolicy.TOUCH_TARGET_DP)
        }
    }
}
