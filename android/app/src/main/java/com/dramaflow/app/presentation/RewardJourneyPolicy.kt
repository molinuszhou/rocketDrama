package com.dramaflow.app.presentation

internal enum class RewardJourneyAction { WALLET, CHECKIN, WELCOME, STARTER, PIGGY, WHEEL, WATCH }

internal object RewardJourneyPolicy {
    fun nextAction(withdrawalEligible: Boolean, signedIn: Boolean, welcomeAvailable: Boolean,
        starterClaimable: Boolean, piggyClaimable: Boolean, freeSpinAvailable: Boolean): RewardJourneyAction = when {
        withdrawalEligible -> RewardJourneyAction.WALLET
        !signedIn -> RewardJourneyAction.CHECKIN
        welcomeAvailable -> RewardJourneyAction.WELCOME
        starterClaimable -> RewardJourneyAction.STARTER
        piggyClaimable -> RewardJourneyAction.PIGGY
        freeSpinAvailable -> RewardJourneyAction.WHEEL
        else -> RewardJourneyAction.WATCH
    }
}

/** Equal visual sectors are decorative; numerical odds are disclosed separately. */
internal object LuckyWheelGeometry {
    fun targetRotation(current: Float, prizeIndex: Int, count: Int): Float {
        require(count in 2..6 && prizeIndex in 0 until count)
        val sector = 360f / count
        val target = ((360f - (prizeIndex + .5f) * sector) % 360f + 360f) % 360f
        val normalized = ((current % 360f) + 360f) % 360f
        val delta = ((target - normalized) + 360f) % 360f
        return current + 4 * 360f + delta
    }
}
