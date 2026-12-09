package com.dramaflow.app.presentation

import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ClipDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import com.dramaflow.app.R
import com.dramaflow.app.presentation.DramaAppActivity.MainTab

internal fun DramaAppActivity.createInlineNotice(message: String): View = TextView(this).apply {
    text = message
    textSize = 14f
    setTextColor(COLOR_TEXT_MUTED)
    gravity = Gravity.CENTER
    setPadding(dp(18), dp(28), dp(18), dp(28))
    background = roundedDrawable(COLOR_CARD, 16)
}

internal fun DramaAppActivity.rewardVisualSurface(
    start: Int,
    end: Int = start,
    outline: Int = COLOR_CARD_STROKE,
    radiusDp: Int = 20,
): GradientDrawable = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(start, end)).apply {
    cornerRadius = dp(radiusDp).toFloat()
    if (outline != 0x00000000) setStroke(dp(1), outline)
}

internal fun DramaAppActivity.createVisualProgressBar(
    current: Int,
    target: Int,
    startColor: Int = COLOR_CORAL_START,
    endColor: Int = COLOR_CORAL_END,
    heightDp: Int = 4,
): ProgressBar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
    val safeTarget = target.coerceAtLeast(1)
    val safeCurrent = if (target <= 0) 0 else current.coerceIn(0, safeTarget)
    isIndeterminate = false
    max = safeTarget
    progress = safeCurrent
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
    contentDescription = "$safeCurrent / $safeTarget"
    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(heightDp))
    isClickable = false
    isFocusable = false
}

/** Clean pure-drama header: brand logo + title on the left, optional search button on the right. */
internal fun DramaAppActivity.createPureDramaHeader(
    includeSearch: Boolean = true,
    overlayOnVideo: Boolean = false,
): View {
    val shell = FrameLayout(this).apply {
        background = if (overlayOnVideo) {
            GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(0xBF0D0F14.toInt(), 0x550D0F14, Color.TRANSPARENT),
            )
        } else {
            pageCanvasDrawable()
        }
    }
    val row = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        isBaselineAligned = false
        setPadding(dp(16), 0, dp(14), 0)
    }
    val brandRow = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
    }
    brandRow.addView(ImageView(this).apply {
        setImageResource(R.drawable.ic_rocket_brand)
        scaleType = ImageView.ScaleType.CENTER_INSIDE
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    }, LinearLayout.LayoutParams(dp(30), dp(30)))
    brandRow.addView(TextView(this).apply {
        text = t("brand_name")
        textSize = 19f
        typeface = Typeface.DEFAULT_BOLD
        setTextColor(COLOR_TEXT_PRIMARY)
        maxLines = 1
        includeFontPadding = false
        if (overlayOnVideo) setShadowLayer(dp(3).toFloat(), 0f, dp(1).toFloat(), Color.BLACK)
    }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
        marginStart = dp(8)
    })
    row.addView(brandRow, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
    if (includeSearch) {
        row.addView(createRocketHeaderSearchAction(), LinearLayout.LayoutParams(dp(42), dp(42)))
    }
    shell.addView(
        row,
        FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            dp(RocketBrowseHeaderLayoutPolicy.INLINE_ROW_HEIGHT_DP),
            Gravity.TOP,
        ).apply { topMargin = dp(8) },
    )
    return shell
}

internal fun DramaAppActivity.createHomeBrowseControls(): View = LinearLayout(this).apply {
    orientation = LinearLayout.VERTICAL
    setPadding(dp(16), 0, dp(16), 0)
    background = pageCanvasDrawable()
    addView(createCategoryTabs(), LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(48)))
}

internal fun DramaAppActivity.createBottomNavigation(): View = LinearLayout(this).apply {
    orientation = LinearLayout.VERTICAL
    background = topRoundedDrawable(COLOR_BACKGROUND, 0)
    elevation = dp(4).toFloat()
    addView(View(this@createBottomNavigation).apply {
        setBackgroundColor(COLOR_CARD_STROKE)
    }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)))
    val bar = LinearLayout(this@createBottomNavigation).apply {
        gravity = Gravity.CENTER
        setPadding(dp(8), dp(6), dp(8), dp(6))
        MainTab.entries.forEach { tab ->
            val active = activeTab == tab
            addView(LinearLayout(this@createBottomNavigation).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                isClickable = true
                setOnClickListener {
                    if (activeTab != tab) {
                        if (sdkPlayerShown) {
                            releasePlayer()
                            dismissSdkDramaPlayerIfShown()
                            playerShown = false
                        }
                        if (tab == MainTab.DISCOVER) discoverPreviewPresented = false
                        activeTab = tab
                        renderActiveTab()
                    }
                }
                val iconHost = FrameLayout(this@createBottomNavigation).apply { clipChildren = false }
                val icon = ImageView(this@createBottomNavigation).apply {
                    setImageResource(tab.iconRes)
                    imageTintList = ColorStateList.valueOf(if (active) COLOR_TAB_ACTIVE else COLOR_TEXT_MUTED)
                    scaleType = ImageView.ScaleType.CENTER_INSIDE
                }
                iconHost.addView(icon, FrameLayout.LayoutParams(dp(24), dp(24), Gravity.CENTER))
                addView(iconHost, LinearLayout.LayoutParams(dp(44), dp(28)))
                addView(TextView(this@createBottomNavigation).apply {
                    text = t(tab.languageKey)
                    maxLines = 1
                    ellipsize = android.text.TextUtils.TruncateAt.END
                    includeFontPadding = false
                    gravity = Gravity.CENTER
                    typeface = if (active) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                    setTextColor(if (active) COLOR_TAB_ACTIVE else COLOR_TEXT_MUTED)
                    setAutoSizeTextTypeUniformWithConfiguration(9, 11, 1, android.util.TypedValue.COMPLEX_UNIT_SP)
                }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(20)))
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))
        }
    }
    addView(bar, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
}

internal fun DramaAppActivity.createSectionHeader(title: String, subtitle: String): View = LinearLayout(this).apply {
    orientation = LinearLayout.VERTICAL
    addView(TextView(this@createSectionHeader).apply {
        text = title
        textSize = 21f
        typeface = Typeface.DEFAULT_BOLD
        setTextColor(COLOR_TEXT_PRIMARY)
    })
    if (subtitle.isNotBlank()) addView(TextView(this@createSectionHeader).apply {
        text = subtitle
        textSize = 13f
        setTextColor(COLOR_TEXT_MUTED)
        setPadding(0, dp(4), 0, 0)
    })
}
