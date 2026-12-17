package com.dramaflow.app.presentation

import android.app.AlertDialog
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import coil.load
import com.dramaflow.app.local.LocalDrama

/**
 * Compact regional licensing notice shown on browse pages when PSSDK reports
 * that video playback is not licensed in the user's current country/region.
 */
internal fun DramaAppActivity.createRegionNoticeBanner(): View = LinearLayout(this).apply {
    orientation = LinearLayout.VERTICAL
    setPadding(dp(14), dp(12), dp(14), dp(12))
    background = rewardVisualSurface(0xFF232733.toInt(), COLOR_CARD, COLOR_ACCENT, 16)
    isClickable = true
    isFocusable = true
    setOnClickListener { showSupportedRegionsDialog() }

    addView(TextView(this@createRegionNoticeBanner).apply {
        text = t("region_banner_title")
        textSize = 13f
        setTextColor(COLOR_TEXT_PRIMARY)
        setLineSpacing(dp(2).toFloat(), 1f)
    })
    addView(TextView(this@createRegionNoticeBanner).apply {
        text = t("region_banner_action")
        textSize = 12.5f
        typeface = Typeface.DEFAULT_BOLD
        setTextColor(COLOR_ACCENT)
        setPadding(0, dp(6), 0, 0)
    })
}

/**
 * Scrollable list of all 41 authorized countries and regions supported by the short-drama provider.
 */
internal fun DramaAppActivity.showSupportedRegionsDialog(): AlertDialog {
    val dialog = AlertDialog.Builder(this).create()
    val card = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(22), dp(22), dp(22), dp(18))
        background = rewardVisualSurface(COLOR_CARD, COLOR_BACKGROUND, COLOR_CARD_STROKE, 24)
    }
    card.addView(TextView(this).apply {
        text = t("supported_regions_title")
        textSize = 20f
        typeface = Typeface.DEFAULT_BOLD
        setTextColor(COLOR_TEXT_PRIMARY)
    })
    card.addView(TextView(this).apply {
        text = t("supported_regions_intro")
        textSize = 13f
        setTextColor(COLOR_TEXT_MUTED)
        setLineSpacing(dp(2).toFloat(), 1f)
        setPadding(0, dp(8), 0, dp(12))
    })
    val listScroll = ScrollView(this).apply {
        isVerticalScrollBarEnabled = true
        addView(TextView(this@showSupportedRegionsDialog).apply {
            text = t("supported_regions_list")
            textSize = 13.5f
            setTextColor(COLOR_TEXT_PRIMARY)
            setLineSpacing(dp(4).toFloat(), 1f)
            setPadding(dp(12), dp(12), dp(12), dp(12))
            background = roundedDrawable(COLOR_SURFACE, 14)
        })
    }
    val maxListHeight = (resources.displayMetrics.heightPixels * 0.42f).toInt().coerceAtLeast(dp(220))
    card.addView(listScroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, maxListHeight).apply {
        bottomMargin = dp(16)
    })
    card.addView(TextView(this).apply {
        text = t("got_it")
        textSize = 14f
        typeface = Typeface.DEFAULT_BOLD
        gravity = Gravity.CENTER
        setTextColor(COLOR_REWARD_ACTION_TEXT)
        background = primaryActionDrawable()
        isClickable = true
        setOnClickListener { dialog.dismiss() }
    }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(48)))

    dialog.setView(card)
    dialog.show()
    dialog.window?.apply {
        setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        setLayout((resources.displayMetrics.widthPixels * 0.92f).toInt(), ViewGroup.LayoutParams.WRAP_CONTENT)
    }
    return dialog
}

/**
 * Interactive drama preview sheet shown when a user taps a drama in an unsupported playback region.
 * Preserves responsive browsing (synopsis, metadata, working Favorite toggle, supported regions list)
 * while clearly explaining regional licensing limits instead of showing a dead-end error popup.
 */
internal fun DramaAppActivity.showRegionDramaPreviewDialog(drama: LocalDrama): AlertDialog {
    val dialog = AlertDialog.Builder(this).create()
    val card = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(20), dp(20), dp(20), dp(18))
        background = rewardVisualSurface(COLOR_CARD, COLOR_BACKGROUND, COLOR_CARD_STROKE, 24)
    }

    val headerRow = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.TOP
    }
    headerRow.addView(ImageView(this).apply {
        scaleType = ImageView.ScaleType.CENTER_CROP
        background = posterFallbackDrawable()
        clipToOutline = true
        load(drama.coverImage) {
            crossfade(true)
            placeholder(posterFallbackDrawable())
            error(posterFallbackDrawable())
        }
    }, LinearLayout.LayoutParams(dp(84), dp(112)).apply { marginEnd = dp(14) })

    val metaColumn = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    metaColumn.addView(TextView(this).apply {
        text = drama.title.ifBlank { t("drama_fallback") }
        textSize = 18f
        typeface = Typeface.DEFAULT_BOLD
        setTextColor(COLOR_TEXT_PRIMARY)
        maxLines = 2
        ellipsize = TextUtils.TruncateAt.END
    })
    val subtitleParts = buildList {
        add(t("episodes_count", drama.total.coerceAtLeast(1)))
        drama.genres.take(2).forEach { genre -> if (genre.isNotBlank()) add(genre) }
    }
    metaColumn.addView(TextView(this).apply {
        text = subtitleParts.joinToString(" · ")
        textSize = 12.5f
        setTextColor(COLOR_TEXT_MUTED)
        setPadding(0, dp(6), 0, dp(10))
    })

    val favKey = "favorite_${drama.id}"
    val favButton = TextView(this).apply {
        textSize = 13f
        typeface = Typeface.DEFAULT_BOLD
        gravity = Gravity.CENTER
        setPadding(dp(12), dp(8), dp(12), dp(8))
        isClickable = true
        isFocusable = true
    }
    fun renderFavButton(isSaved: Boolean) {
        favButton.text = if (isSaved) "★  ${t("saved_in_favorites")}" else "☆  ${t("add_to_favorites")}"
        favButton.setTextColor(if (isSaved) COLOR_INK else COLOR_TEXT_PRIMARY)
        favButton.background = if (isSaved) primaryActionDrawable(14) else roundedDrawable(COLOR_SURFACE, 14)
    }
    renderFavButton(favorites.getBoolean(favKey, false))
    favButton.setOnClickListener {
        val nowFavorite = !favorites.getBoolean(favKey, false)
        favorites.edit().putBoolean(favKey, nowFavorite).apply()
        if (nowFavorite) saveDramaLibrarySnapshot(drama)
        renderFavButton(nowFavorite)
        toast(if (nowFavorite) t("favorite_added") else t("favorite_removed"))
        if (activeTab == DramaAppActivity.MainTab.PROFILE && !playerShown) renderActiveTab()
    }
    metaColumn.addView(favButton, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    headerRow.addView(metaColumn, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
    card.addView(headerRow, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
        bottomMargin = dp(14)
    })

    val synopsis = drama.desc.trim().ifBlank { t("no_description") }
    val synopsisScroll = ScrollView(this).apply {
        addView(TextView(this@showRegionDramaPreviewDialog).apply {
            text = synopsis
            textSize = 13.5f
            setTextColor(COLOR_TEXT_MUTED)
            setLineSpacing(dp(3).toFloat(), 1f)
        })
    }
    card.addView(synopsisScroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(76)).apply {
        bottomMargin = dp(14)
    })

    val noticeBox = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(14), dp(12), dp(14), dp(12))
        background = roundedDrawable(COLOR_SURFACE, 14)
        addView(TextView(this@showRegionDramaPreviewDialog).apply {
            text = t("region_dialog_title")
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(COLOR_ACCENT)
        })
        addView(TextView(this@showRegionDramaPreviewDialog).apply {
            text = t("region_dialog_message")
            textSize = 12.5f
            setTextColor(COLOR_TEXT_PRIMARY)
            setLineSpacing(dp(3).toFloat(), 1f)
            setPadding(0, dp(6), 0, 0)
        })
    }
    card.addView(noticeBox, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
        bottomMargin = dp(16)
    })

    val actions = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
    actions.addView(TextView(this).apply {
        text = t("got_it")
        textSize = 14f
        typeface = Typeface.DEFAULT_BOLD
        gravity = Gravity.CENTER
        setTextColor(COLOR_TEXT_PRIMARY)
        background = roundedDrawable(COLOR_SURFACE, 16)
        isClickable = true
        setOnClickListener { dialog.dismiss() }
    }, LinearLayout.LayoutParams(0, dp(48), 1f).apply { marginEnd = dp(8) })
    actions.addView(TextView(this).apply {
        text = t("view_supported_regions")
        textSize = 14f
        typeface = Typeface.DEFAULT_BOLD
        gravity = Gravity.CENTER
        setTextColor(COLOR_REWARD_ACTION_TEXT)
        background = primaryActionDrawable()
        isClickable = true
        setOnClickListener {
            dialog.dismiss()
            showSupportedRegionsDialog()
        }
    }, LinearLayout.LayoutParams(0, dp(48), 1.25f))
    card.addView(actions)

    dialog.setView(card)
    dialog.show()
    dialog.window?.apply {
        setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        setLayout((resources.displayMetrics.widthPixels * 0.92f).toInt(), ViewGroup.LayoutParams.WRAP_CONTENT)
    }
    return dialog
}
