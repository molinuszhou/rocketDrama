package com.dramaflow.app.presentation

/** A wheel spin is authorized only by a verified rewarded creative, never an interstitial. */
internal object LuckyWheelAdAuthorizationPolicy {
    const val PLACEMENT_ID = "rv_lucky_wheel_spin"
    const val ACTION = "LUCKY_WHEEL_AUTH"
    const val PREFERENCES_NAME = "noveldrama_lucky_wheel"

    fun requiresRewardedCreative(placementId: String): Boolean = placementId == PLACEMENT_ID

    fun allowsOrganicInterstitial(placementId: String, organicIncentives: Boolean): Boolean =
        organicIncentives && placementId != "rv_episode_pass" && !requiresRewardedCreative(placementId)

    fun allowsRewardedFallback(placementId: String, fallbackRequested: Boolean): Boolean =
        fallbackRequested && !requiresRewardedCreative(placementId)

    fun canDeliverPendingSettlement(
        pending: PendingRewardedSettlement,
        requestedPlacementId: String,
        requestedTargetId: String?,
    ): Boolean =
        !requiresRewardedCreative(requestedPlacementId) ||
            (pending.placementId == requestedPlacementId && pending.targetId == requestedTargetId)

    /** The server must confirm the original verified event, not return an unrelated cash grant. */
    fun persistVerifiedAuthorization(
        checkpoint: PendingRewardedSettlement,
        action: String,
        adEventId: String?,
        persist: (referenceId: String, adEventId: String) -> Boolean,
    ): Boolean {
        if (!requiresRewardedCreative(checkpoint.placementId) ||
            checkpoint.stage != RewardedSettlementStage.VERIFIED ||
            checkpoint.targetId.isNullOrBlank() ||
            action != ACTION || adEventId.isNullOrBlank() || adEventId != checkpoint.eventId
        ) return false
        return persist(checkpoint.targetId, adEventId)
    }

    fun preferenceKey(installationId: String, referenceId: String): String =
        "authorized:$installationId:$referenceId"
}

/** Android persistence boundary: commit must succeed before the generic checkpoint is cleared. */
internal fun DramaAppActivity.persistLuckyWheelAdAuthorization(referenceId: String, adEventId: String): Boolean {
    if (referenceId.isBlank() || adEventId.isBlank()) return false
    return runCatching {
        getSharedPreferences(LuckyWheelAdAuthorizationPolicy.PREFERENCES_NAME, android.content.Context.MODE_PRIVATE)
            .edit()
            .putString(
                LuckyWheelAdAuthorizationPolicy.preferenceKey(anonymousInstallationId(), referenceId),
                adEventId,
            )
            .commit()
    }.getOrDefault(false)
}

/** Reading a saved authorization never starts a spin; the wheel owns replay and successful removal. */
internal fun DramaAppActivity.readLuckyWheelAdAuthorization(referenceId: String): String? {
    if (referenceId.isBlank()) return null
    return runCatching {
        getSharedPreferences(LuckyWheelAdAuthorizationPolicy.PREFERENCES_NAME, android.content.Context.MODE_PRIVATE)
            .getString(LuckyWheelAdAuthorizationPolicy.preferenceKey(anonymousInstallationId(), referenceId), null)
            ?.takeIf(String::isNotBlank)
    }.getOrNull()
}
