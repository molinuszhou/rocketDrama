package com.dramaflow.app.presentation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RewardVisualProgressTest {
    @Test fun normalProgressRemainsServerReported() {
        assertEquals(RewardVisualProgress(3, 7), rewardVisualProgress(3, 7))
    }

    @Test fun invalidTargetsNeverDrawAsComplete() {
        assertEquals(RewardVisualProgress(0, 1), rewardVisualProgress(5, 0))
        assertEquals(RewardVisualProgress(0, 1), rewardVisualProgress(5, -2))
    }

    @Test fun negativeProgressIsClampedOnlyForDrawing() {
        assertEquals(RewardVisualProgress(0, 7), rewardVisualProgress(-4, 7))
    }

    @Test fun overflowProgressStopsAtTheTarget() {
        assertEquals(RewardVisualProgress(7, 7), rewardVisualProgress(9, 7))
    }

    @Test fun largeProgressDoesNotRequireMultiplication() {
        assertEquals(RewardVisualProgress(Int.MAX_VALUE, Int.MAX_VALUE),
            rewardVisualProgress(Int.MAX_VALUE, Int.MAX_VALUE))
    }

    @Test fun narrowScreensUseUncroppedVerticalMoneyRows() {
        listOf(280, 320, 360, 379).forEach { assertTrue(rewardVisualUseSingleColumn(it, 1f)) }
        listOf(380, 393, 412, 840).forEach { assertFalse(rewardVisualUseSingleColumn(it, 1f)) }
    }

    @Test fun largeFontsUseVerticalFlowEvenOnWideScreens() {
        listOf(320, 393, 600, 840).forEach { width ->
            listOf(1.21f, 1.5f, 2f).forEach { scale ->
                assertTrue(rewardVisualUseSingleColumn(width, scale))
            }
        }
    }
}
