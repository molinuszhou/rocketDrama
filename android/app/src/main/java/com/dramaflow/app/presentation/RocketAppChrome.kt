package com.dramaflow.app.presentation

import android.content.res.ColorStateList
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import com.dramaflow.app.R

/** Theater header: brand wordmark + search button. */
internal fun DramaAppActivity.createRocketHomeHeader(): View = createPureDramaHeader(includeSearch = true)

internal fun DramaAppActivity.createRocketHeaderSearchAction(): View = ImageView(this).apply {
    setImageResource(R.drawable.ic_search)
    imageTintList = ColorStateList.valueOf(COLOR_TEXT_PRIMARY)
    scaleType = ImageView.ScaleType.CENTER_INSIDE
    setPadding(dp(10), dp(10), dp(10), dp(10))
    background = roundedDrawable(0xB3171A23.toInt(), 21).apply {
        setStroke(dp(1), COLOR_CARD_STROKE)
    }
    contentDescription = t("search")
    isClickable = true
    isFocusable = true
    setOnClickListener { showSearchPage() }
}

/** Full-bleed vertical video with translucent top brand + search overlay on Home preview. */
internal fun DramaAppActivity.attachRocketDiscoverPreviewHeader(previewContainer: View) {
    val params = previewContainer.layoutParams as? FrameLayout.LayoutParams ?: return
    params.topMargin = 0
    previewContainer.layoutParams = params
    root.addView(
        createPureDramaHeader(includeSearch = true, overlayOnVideo = true),
        FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            dp(RocketBrowseHeaderLayoutPolicy.HEADER_HEIGHT_DP),
            Gravity.TOP,
        ),
    )
}
