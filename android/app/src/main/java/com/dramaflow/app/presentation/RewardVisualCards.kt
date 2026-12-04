package com.dramaflow.app.presentation

import android.content.res.ColorStateList
import android.graphics.Typeface
import android.graphics.drawable.ClipDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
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
    outline: Int = COLOR_CARD_STROKE,
    radiusDp: Int = 20,
): GradientDrawable = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(start, end)).apply {
    cornerRadius = dp(radiusDp).toFloat()
    if (outline != 0x00000000) setStroke(dp(1), outline)
}

internal fun DramaAppActivity.createRewardVisualBanknote(sizeDp: Int = 64): ImageView = ImageView(this).apply {
    setImageResource(if (sizeDp >= 44) R.drawable.reward_cash_stack_3d else R.drawable.ic_rocket_banknote)
    scaleType = ImageView.ScaleType.CENTER_INSIDE
    imageTintList = null
    importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    isClickable = false
    isFocusable = false
    layoutParams = LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp))
}

internal fun DramaAppActivity.createRewardVisualProgress(
    current: Int,
    target: Int,
    startColor: Int = COLOR_ACCENT,
    endColor: Int = COLOR_EMERALD_BRIGHT,
    heightDp: Int = 8,
): ProgressBar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
    val display = rewardVisualProgress(current, target)
    isIndeterminate = false
    max = display.target
    progress = display.current
    val radius = dp(heightDp).toFloat()
    val track = GradientDrawable().apply {
        cornerRadius = radius
        setColor(0xFF1D2230.toInt())
        setStroke(dp(1), 0xFF2C3448.toInt())
    }
    val fill = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(startColor, endColor)).apply {
        cornerRadius = radius
    }
    val clip = ClipDrawable(fill, Gravity.START, ClipDrawable.HORIZONTAL)
    progressDrawable = LayerDrawable(arrayOf(track, clip)).apply {
        setId(0, android.R.id.background)
        setId(1, android.R.id.progress)
    }
    contentDescription = "${display.current} / ${display.target}"
    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(heightDp))
    isClickable = false
    isFocusable = false
}

/** Compact, wrapping 44dp navigation/claim affordance on dark cinema cards. */
internal fun DramaAppActivity.createRewardVisualLink(label: String, action: () -> Unit): TextView = TextView(this).apply {
    text = "$label ›"
    textSize = 13f
    typeface = Typeface.DEFAULT_BOLD
    setTextColor(COLOR_EMERALD_BRIGHT)
    gravity = Gravity.CENTER
    minimumHeight = dp(44)
    setPadding(dp(14), dp(10), dp(14), dp(10))
    background = roundedDrawable(COLOR_EMERALD_SURFACE, 14).apply {
        setStroke(dp(1), COLOR_EMERALD_STROKE)
    }
    isClickable = true
    isFocusable = true
    setOnClickListener { action() }
}

/** A perforation is decorative only; it cannot be mistaken for an interactive divider. */
internal fun DramaAppActivity.createRewardCouponRule(): View = View(this).apply {
    background = GradientDrawable().apply {
        shape = GradientDrawable.LINE
        setStroke(dp(1), COLOR_GOLD_STROKE, dp(5).toFloat(), dp(5).toFloat())
    }
    importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    isClickable = false
    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(2))
}
