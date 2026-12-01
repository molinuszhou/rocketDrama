package com.dramaflow.app.presentation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LuckyWheelAdAuthorizationPolicyTest {
    private val policy = LuckyWheelAdAuthorizationPolicy
    private val checkpoint = PendingRewardedSettlement(
        eventId = "topon-event-wheel-123",
        userId = "installation-123",
        placementId = "rv_lucky_wheel_spin",
        targetId = "reference-uuid-123",
        episodeIndex = null,
        savedAtMillis = 1_000L,
        stage = RewardedSettlementStage.VERIFIED,
    )

    @Test
    fun `wheel always requires rewarded even with organic routing and fallback enabled`() {
        assertTrue(policy.requiresRewardedCreative(checkpoint.placementId))
        assertFalse(policy.allowsOrganicInterstitial(checkpoint.placementId, true))
        assertFalse(policy.allowsOrganicInterstitial(checkpoint.placementId, false))
        assertFalse(policy.allowsRewardedFallback(checkpoint.placementId, true))
        assertFalse(policy.allowsRewardedFallback(checkpoint.placementId, false))
    }

    @Test
    fun `legacy episode exception and other placements keep their routing policy`() {
        assertFalse(policy.allowsOrganicInterstitial("rv_episode_pass", true))
        assertTrue(policy.allowsRewardedFallback("rv_episode_pass", true))
        listOf("rv_welcome_bonus", "rv_crown_upgrade", "rv_episode_rewards_claim", "rv_episode_reward_boost")
            .forEach { placement ->
                assertFalse(policy.requiresRewardedCreative(placement))
                assertTrue(policy.allowsOrganicInterstitial(placement, true))
                assertFalse(policy.allowsOrganicInterstitial(placement, false))
                assertTrue(policy.allowsRewardedFallback(placement, true))
                assertFalse(policy.allowsRewardedFallback(placement, false))
            }
    }

    @Test
    fun `wheel callback can receive only its own target settlement`() {
        assertTrue(policy.canDeliverPendingSettlement(checkpoint, checkpoint.placementId, checkpoint.targetId))
        assertFalse(policy.canDeliverPendingSettlement(checkpoint, checkpoint.placementId, "another-reference"))
        assertFalse(policy.canDeliverPendingSettlement(checkpoint, checkpoint.placementId, null))
        assertFalse(policy.canDeliverPendingSettlement(
            checkpoint.copy(placementId = "rv_welcome_bonus"), checkpoint.placementId, checkpoint.targetId,
        ))
        assertTrue(policy.canDeliverPendingSettlement(checkpoint, "rv_welcome_bonus", null))
    }

    @Test
    fun `verified server authorization persists the target UUID and same ad event`() {
        var storedReference: String? = null
        var storedEvent: String? = null
        assertTrue(policy.persistVerifiedAuthorization(checkpoint, "LUCKY_WHEEL_AUTH", checkpoint.eventId) { ref, event ->
            storedReference = ref
            storedEvent = event
            true
        })
        assertEquals(checkpoint.targetId, storedReference)
        assertEquals(checkpoint.eventId, storedEvent)
    }

    @Test
    fun `disk failure returns false so the generic verified checkpoint cannot be cleared`() {
        var attempts = 0
        assertFalse(policy.persistVerifiedAuthorization(checkpoint, "LUCKY_WHEEL_AUTH", checkpoint.eventId) { _, _ ->
            attempts++
            false
        })
        assertEquals(1, attempts)
    }

    @Test
    fun `prepared close or settled episode state is not verified wheel evidence`() {
        listOf(RewardedSettlementStage.PREPARED, RewardedSettlementStage.SETTLED_TARGET_PENDING).forEach { stage ->
            assertFalse(policy.persistVerifiedAuthorization(checkpoint.copy(stage = stage), "LUCKY_WHEEL_AUTH", checkpoint.eventId) { _, _ ->
                throw AssertionError("Unverified state must never be persisted")
            })
        }
    }

    @Test
    fun `unrelated placement or action cannot authorize a spin`() {
        assertFalse(policy.persistVerifiedAuthorization(checkpoint.copy(placementId = "rv_welcome_bonus"), "LUCKY_WHEEL_AUTH", checkpoint.eventId) { _, _ ->
            throw AssertionError("Unrelated placement must never be persisted")
        })
        listOf("LUCKY_WHEEL_SPIN", "WELCOME_BONUS", "").forEach { action ->
            assertFalse(policy.persistVerifiedAuthorization(checkpoint, action, checkpoint.eventId) { _, _ ->
                throw AssertionError("Incorrect action must never be persisted")
            })
        }
    }

    @Test
    fun `missing or mismatched event receipt must retain the verified checkpoint`() {
        listOf(null, "", " ", "topon-another-event").forEach { event ->
            assertFalse(policy.persistVerifiedAuthorization(checkpoint, "LUCKY_WHEEL_AUTH", event) { _, _ ->
                throw AssertionError("Missing or unrelated receipt must never be persisted")
            })
        }
    }

    @Test
    fun `missing target cannot produce an unscoped entitlement`() {
        listOf(null, "", " ").forEach { target ->
            assertFalse(policy.persistVerifiedAuthorization(checkpoint.copy(targetId = target), "LUCKY_WHEEL_AUTH", checkpoint.eventId) { _, _ ->
                throw AssertionError("Missing target must never be persisted")
            })
        }
    }

    @Test
    fun `background repeat of the same server event saves the same reusable receipt`() {
        val saved = mutableMapOf<String, String>()
        repeat(2) {
            assertTrue(policy.persistVerifiedAuthorization(checkpoint, "LUCKY_WHEEL_AUTH", checkpoint.eventId) { ref, event ->
                saved[policy.preferenceKey(checkpoint.userId, ref)] = event
                true
            })
        }
        assertEquals(mapOf("authorized:installation-123:reference-uuid-123" to checkpoint.eventId), saved)
    }

    @Test
    fun `authorization preference is separated by installation and target`() {
        assertEquals("noveldrama_lucky_wheel", policy.PREFERENCES_NAME)
        assertEquals("authorized:install-1:ref-1", policy.preferenceKey("install-1", "ref-1"))
        assertFalse(policy.preferenceKey("install-1", "ref-1") == policy.preferenceKey("install-2", "ref-1"))
        assertFalse(policy.preferenceKey("install-1", "ref-1") == policy.preferenceKey("install-1", "ref-2"))
    }
}
