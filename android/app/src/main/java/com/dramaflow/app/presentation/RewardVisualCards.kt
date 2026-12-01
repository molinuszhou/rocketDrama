package com.dramaflow.app.presentation

import android.content.res.ColorStateList
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import com.dramaflow.app.R

/** Visual-only helpers: decoration never owns an ad, claim, navigation or settlement. */
internal fun DramaAppActivity.rewardVisualSurface(
    start: Int,
    end: Int = start,
    outline: Int = 0x00000000,
): GradientDrawable = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(start, end)).apply {
    cornerRadius = dp(22).toFloat()
    if (outline != 0x00000000) setStroke(dp(1), outline)
}

internal fun DramaAppActivity.createRewardVisualBanknote(sizeDp: Int = 64): ImageView = ImageView(this).apply {
    setImageResource(R.drawable.ic_rocket_banknote)
    scaleType = ImageView.ScaleType.CENTER_INSIDE
    imageTintList = null
    importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    isClickable = false
    isFocusable = false
    layoutParams = LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp))
}

internal fun DramaAppActivity.createRewardVisualProgress(current: Int, target: Int): ProgressBar =
    ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
        val display = rewardVisualProgress(current, target)
        isIndeterminate = false
        max = display.target
        progress = display.current
        progressTintList = ColorStateList.valueOf(COLOR_ACCENT)
        progressBackgroundTintList = ColorStateList.valueOf(0xFFCEE8DF.toInt())
        contentDescription = "${display.current} / ${display.target}"
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(8))
        isClickable = false
        isFocusable = false
    }

/** Compact, wrapping 44dp navigation/claim affordance, not another full-width hero button. */
internal fun DramaAppActivity.createRewardVisualLink(label: String, action: () -> Unit): TextView = TextView(this).apply {
    text = "$label ›"
    textSize = 14f
    typeface = Typeface.DEFAULT_BOLD
    setTextColor(0xFF15594D.toInt())
    gravity = Gravity.CENTER_VERTICAL
    minimumHeight = dp(44)
    setPadding(dp(12), dp(10), dp(12), dp(10))
    background = roundedDrawable(0xFFE0F5ED.toInt(), 13)
    isClickable = true
    isFocusable = true
    setOnClickListener { action() }
}

/** A perforation is decorative only; it cannot be mistaken for an interactive divider. */
internal fun DramaAppActivity.createRewardCouponRule(): View = View(this).apply {
    background = GradientDrawable().apply {
        shape = GradientDrawable.LINE
        setStroke(dp(1), 0xFFDDCFAE.toInt(), dp(5).toFloat(), dp(5).toFloat())
    }
    importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    isClickable = false
    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(2))
}
