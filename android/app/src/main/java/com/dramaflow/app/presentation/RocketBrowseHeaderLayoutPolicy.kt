package com.dramaflow.app.presentation

/** Pure browse chrome geometry only; no reward, playback, or provider lifecycle policy. */
internal object RocketBrowseHeaderLayoutPolicy {
    const val HEADER_HEIGHT_DP = 120
    const val CATEGORIES_HEIGHT_DP = 48
    const val CONTENT_GAP_DP = 8
    const val TOUCH_TARGET_DP = 44

    /** Only optional decoration is hidden; money and actions retain their fixed geometry. */
    fun showBalanceEyebrow(fontScale: Float): Boolean =
        fontScale.isFinite() && fontScale > 0f && fontScale <= 1.2f

    fun scrollTopDp(hasCategories: Boolean): Int =
        HEADER_HEIGHT_DP + (if (hasCategories) CATEGORIES_HEIGHT_DP else 0) + CONTENT_GAP_DP

    /** Money is the sole weighted slot in the top row; brand and optional search stay fixed. */
    fun amountSlotWidthDp(screenWidthDp: Int, includeSearch: Boolean): Int =
        (screenWidthDp - 32 - 32 - 8 - 20 - 22 - 6 -
            (if (includeSearch) TOUCH_TARGET_DP + 6 else 0)).coerceAtLeast(0)
}
