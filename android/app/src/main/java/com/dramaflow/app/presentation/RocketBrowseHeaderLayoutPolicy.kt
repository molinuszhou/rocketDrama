package com.dramaflow.app.presentation

/** Pure browse chrome geometry for the clean header and category rail. */
internal object RocketBrowseHeaderLayoutPolicy {
    const val HEADER_HEIGHT_DP = 60
    const val INLINE_ROW_HEIGHT_DP = 44
    const val CATEGORIES_HEIGHT_DP = 48
    const val CONTENT_GAP_DP = 8
    const val TOUCH_TARGET_DP = 44

    fun scrollTopDp(hasCategories: Boolean): Int =
        HEADER_HEIGHT_DP + (if (hasCategories) CATEGORIES_HEIGHT_DP else 0) + CONTENT_GAP_DP
}
