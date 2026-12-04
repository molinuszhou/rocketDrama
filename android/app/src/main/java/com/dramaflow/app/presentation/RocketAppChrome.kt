package com.dramaflow.app.presentation

import android.content.res.ColorStateList
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import com.dramaflow.app.R

/** Theater uses the same compact 64dp server-backed wallet as Home, with search retained. */
internal fun DramaAppActivity.createRocketHomeHeader(): View = createPersistentAssetHeader(includeSearch = true)

/** Fixed-size action: translated labels cannot consume the wallet's horizontal budget. */
internal fun DramaAppActivity.createRocketHeaderSearchAction(): View = ImageView(this).apply {
    setImageResource(R.drawable.ic_search)
    imageTintList = ColorStateList.valueOf(COLOR_TEXT_PRIMARY)
    scaleType = ImageView.ScaleType.CENTER_INSIDE
    setPadding(dp(11), dp(11), dp(11), dp(11))
    background = roundedDrawable(0xB3171A23.toInt(), 22).apply {
        setStroke(dp(1), COLOR_CARD_STROKE)
    }
    contentDescription = t("search")
    isClickable = true
    isFocusable = true
    setOnClickListener { showSearchPage() }
}

/**
 * Layout-only integration seam for the provider's real Home preview. Full-bleed vertical video
 * fills up to the top edge while a translucent gradient header overlays balance and search.
 * This helper does not create/remove Fragments, change playback, or modify bottom margins.
 */
internal fun DramaAppActivity.attachRocketDiscoverPreviewAssetHeader(previewContainer: View) {
    val params = previewContainer.layoutParams as? FrameLayout.LayoutParams ?: return
    params.topMargin = 0
    previewContainer.layoutParams = params
    root.addView(
        createPersistentAssetHeader(includeSearch = true, overlayOnVideo = true),
        FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            dp(RocketBrowseHeaderLayoutPolicy.HEADER_HEIGHT_DP),
            android.view.Gravity.TOP,
        ),
    )
}
