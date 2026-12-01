package com.dramaflow.app.presentation

/** Pure browse chrome geometry only; no reward, playback, or provider lifecycle policy. */
internal object RocketBrowseHeaderLayoutPolicy {
    const val HEADER_HEIGHT_DP = 64
    const val INLINE_ROW_HEIGHT_DP = 48
    const val CATEGORIES_HEIGHT_DP = 48
    const val CONTENT_GAP_DP = 8
    const val TOUCH_TARGET_DP = 44

    fun scrollTopDp(hasCategories: Boolean): Int =
        HEADER_HEIGHT_DP + (if (hasCategories) CATEGORIES_HEIGHT_DP else 0) + CONTENT_GAP_DP

    /** Explicit ad action stays bounded; money is the sole weighted slot in the same row. */
    fun bonusSlotWidthDp(screenWidthDp: Int): Int =
        ((screenWidthDp.coerceAtLeast(0) - 280) / 4 + 88).coerceIn(88, 132)

    /** Remove wallet padding/icon and optional 44dp search from the actual inline row budget. */
    fun amountSlotWidthDp(screenWidthDp: Int, includeSearch: Boolean): Int =
        (screenWidthDp.toLong() - 32 - bonusSlotWidthDp(screenWidthDp) - 6 - 12 - 18 - 4 -
            (if (includeSearch) TOUCH_TARGET_DP + 6 else 0)).coerceAtLeast(0).toInt()
}
