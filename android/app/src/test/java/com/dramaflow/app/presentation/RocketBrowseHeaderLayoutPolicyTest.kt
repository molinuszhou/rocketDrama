package com.dramaflow.app.presentation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RocketBrowseHeaderLayoutPolicyTest {
    @Test fun theaterContentClearsCompactWalletAndCategories() {
        assertEquals(64, RocketBrowseHeaderLayoutPolicy.HEADER_HEIGHT_DP)
        assertEquals(48, RocketBrowseHeaderLayoutPolicy.CATEGORIES_HEIGHT_DP)
        assertEquals(120, RocketBrowseHeaderLayoutPolicy.scrollTopDp(hasCategories = true))
    }

    @Test fun homeAndSecondaryPagesClearTheSameCompactHeader() {
        assertEquals(72, RocketBrowseHeaderLayoutPolicy.scrollTopDp(hasCategories = false))
        assertEquals(8, RocketBrowseHeaderLayoutPolicy.CONTENT_GAP_DP)
    }

    @Test fun oneRowRetainsTouchTargetsAndVerticalInsets() {
        assertEquals(44, RocketBrowseHeaderLayoutPolicy.TOUCH_TARGET_DP)
        assertTrue(RocketBrowseHeaderLayoutPolicy.INLINE_ROW_HEIGHT_DP >= RocketBrowseHeaderLayoutPolicy.TOUCH_TARGET_DP)
        assertEquals(64, RocketBrowseHeaderLayoutPolicy.INLINE_ROW_HEIGHT_DP + 8 + 8)
    }

    @Test fun narrowPhonesKeepRealMoneyAndExplicitAdActionInOneRow() {
        for (width in listOf(280, 320, 360, 393, 412, 600, 840)) {
            assertTrue("Money slot at $width dp must remain at least 70dp",
                RocketBrowseHeaderLayoutPolicy.amountSlotWidthDp(width, true) >= 70)
            assertTrue(RocketBrowseHeaderLayoutPolicy.bonusSlotWidthDp(width) >= RocketBrowseHeaderLayoutPolicy.TOUCH_TARGET_DP)
            assertEquals(50, RocketBrowseHeaderLayoutPolicy.amountSlotWidthDp(width, false) -
                RocketBrowseHeaderLayoutPolicy.amountSlotWidthDp(width, true))
        }
    }

    @Test fun commonLongBrlAndIdrAmountsKeepAnIndependentWeightedSlot() {
        assertEquals(100, RocketBrowseHeaderLayoutPolicy.amountSlotWidthDp(320, true))
        assertEquals(130, RocketBrowseHeaderLayoutPolicy.amountSlotWidthDp(360, true))
        // Android autosize handles actual glyph fitting; this is not a font-rendering test.
        assertTrue(RocketBrowseHeaderLayoutPolicy.amountSlotWidthDp(320, true) > 44 * 2)
    }

    @Test fun invalidTinyWidthDoesNotProduceNegativeDimensions() {
        for (width in listOf(0, 80, Int.MIN_VALUE)) {
            assertEquals(0, RocketBrowseHeaderLayoutPolicy.amountSlotWidthDp(width, true))
        }
    }

    @Test fun bonusActionDoesNotGrowWithoutBoundOnTablets() {
        assertEquals(88, RocketBrowseHeaderLayoutPolicy.bonusSlotWidthDp(280))
        assertEquals(98, RocketBrowseHeaderLayoutPolicy.bonusSlotWidthDp(320))
        assertEquals(132, RocketBrowseHeaderLayoutPolicy.bonusSlotWidthDp(840))
        assertEquals(132, RocketBrowseHeaderLayoutPolicy.bonusSlotWidthDp(Int.MAX_VALUE))
    }
}
