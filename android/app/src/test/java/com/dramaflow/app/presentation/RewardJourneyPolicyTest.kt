package com.dramaflow.app.presentation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RewardJourneyPolicyTest {
    @Test fun cashoutEligibilityTakesPriorityOverMoreEarning() {
        assertEquals(RewardJourneyAction.WALLET, RewardJourneyPolicy.nextAction(true, false, true, true, true, true))
    }
    @Test fun actionsReflectOnlyConfirmedState() {
        assertEquals(RewardJourneyAction.CHECKIN, RewardJourneyPolicy.nextAction(false, false, true, true, true, true))
        assertEquals(RewardJourneyAction.WELCOME, RewardJourneyPolicy.nextAction(false, true, true, true, true, true))
        assertEquals(RewardJourneyAction.STARTER, RewardJourneyPolicy.nextAction(false, true, false, true, true, true))
        assertEquals(RewardJourneyAction.PIGGY, RewardJourneyPolicy.nextAction(false, true, false, false, true, true))
        assertEquals(RewardJourneyAction.WHEEL, RewardJourneyPolicy.nextAction(false, true, false, false, false, true))
        assertEquals(RewardJourneyAction.WATCH, RewardJourneyPolicy.nextAction(false, true, false, false, false, false))
    }
    @Test fun pointerLandsInEveryServerSelectedSector() {
        for (count in 2..6) for (index in 0 until count) for (start in listOf(0f, 35f, 359f, 1940f)) {
            val end = LuckyWheelGeometry.targetRotation(start, index, count)
            assertTrue(end >= start + 1440f)
            val sector = 360f / count
            val pointerPosition = ((360f - end % 360f) % 360f + 360f) % 360f
            assertEquals(index, (pointerPosition / sector).toInt())
        }
    }
}
