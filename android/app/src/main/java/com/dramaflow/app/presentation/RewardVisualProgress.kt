package com.dramaflow.app.presentation

/** Bounds for drawing only. Eligibility always comes from the latest server snapshot. */
internal data class RewardVisualProgress(val current: Int, val target: Int)

internal fun rewardVisualProgress(current: Int, target: Int): RewardVisualProgress {
    val safeTarget = target.coerceAtLeast(1)
    return RewardVisualProgress(
        current = if (target <= 0) 0 else current.coerceIn(0, safeTarget),
        target = safeTarget,
    )
}

/** Presentation only: never use screen geometry or font size as a claim/eligibility rule. */
internal fun rewardVisualUseSingleColumn(screenWidthDp: Int, fontScale: Float): Boolean =
    screenWidthDp < 380 || fontScale > 1.2f
