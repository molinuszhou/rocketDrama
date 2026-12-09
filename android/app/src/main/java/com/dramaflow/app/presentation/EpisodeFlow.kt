package com.dramaflow.app.presentation

import android.app.AlertDialog
import android.graphics.Color
import android.graphics.Typeface
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.dramaflow.app.local.LocalEpisode

internal fun DramaAppActivity.toggleEpisodePicker() {
    episodePickerDialog?.let { active ->
        if (active.isShowing) {
            active.dismiss()
            return
        }
    }
    showEpisodePicker()
}

internal fun DramaAppActivity.showEpisodePicker() {
    val drama = selectedDrama ?: return
    val sheet = AlertDialog.Builder(this).create()
    episodePickerDialog = sheet
    sheet.setCanceledOnTouchOutside(true)
    sheet.setOnDismissListener { if (episodePickerDialog === sheet) episodePickerDialog = null }
    val container = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(20), dp(20), dp(20), dp(22))
        background = topRoundedDrawable(COLOR_CARD, 26)
    }
    val titleRow = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
    titleRow.addView(TextView(this).apply {
        text = t("episodes")
        textSize = 21f
        typeface = Typeface.DEFAULT_BOLD
        setTextColor(Color.WHITE)
    }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
    titleRow.addView(TextView(this).apply {
        text = "${t("collapse")} ⌄"
        textSize = 14f
        gravity = Gravity.CENTER
        setTextColor(COLOR_TEXT_MUTED)
        setPadding(dp(12), dp(8), dp(4), dp(8))
        setOnClickListener { sheet.dismiss() }
        isClickable = true
    })
    container.addView(titleRow)
    container.addView(TextView(this).apply {
        text = t("episodes_count", drama.total.coerceAtLeast(1))
        textSize = 13f
        setTextColor(COLOR_TEXT_MUTED)
        setPadding(0, dp(6), 0, dp(16))
    })
    val grid = android.widget.GridLayout(this).apply { columnCount = 5 }
    repeat(drama.total.coerceAtLeast(1)) { index ->
        val isCurrent = index == currentEpisodeIndex
        grid.addView(TextView(this).apply {
            text = "${index + 1}"
            textSize = 13f
            typeface = if (isCurrent) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            gravity = Gravity.CENTER
            setTextColor(if (isCurrent) COLOR_INK else COLOR_TEXT_PRIMARY)
            background = if (isCurrent) primaryActionDrawable(12) else roundedDrawable(COLOR_SURFACE, 12)
            setOnClickListener {
                sheet.dismiss()
                selectEpisode(index)
            }
            isClickable = true
        }, android.widget.GridLayout.LayoutParams().apply {
            width = 0
            height = dp(44)
            columnSpec = android.widget.GridLayout.spec(index % 5, 1f)
            setMargins(if (index % 5 == 0) 0 else dp(5), 0, if (index % 5 == 4) 0 else dp(5), dp(8))
        })
    }
    val gridScroll = ScrollView(this).apply {
        isFillViewport = false
        isVerticalScrollBarEnabled = true
        overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS
        addView(grid, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    }
    container.addView(gridScroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(390)))
    sheet.setView(container)
    sheet.show()
    sheet.window?.apply {
        setBackgroundDrawable(android.graphics.drawable.ColorDrawable(Color.TRANSPARENT))
        setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
    }
}

internal fun DramaAppActivity.selectEpisode(index: Int) {
    val drama = selectedDrama ?: return
    val card = sdkDramaCardsByCatalogId[drama.id]
    if (card == null) {
        toast(t("player_not_ready"))
        return
    }
    if (sdkPlayerShown && currentSdkPlayerFragment() != null) {
        playSdkEpisodeAt(index)
        return
    }
    showSdkDramaPlayer(drama, card, index.coerceIn(0, drama.episodes.lastIndex.coerceAtLeast(0)))
}

internal fun DramaAppActivity.selectedEpisode(): LocalEpisode? = selectedDrama?.episodes?.getOrNull(currentEpisodeIndex)

internal fun DramaAppActivity.playNextEpisode() {
    startNextEpisodeAutomatically(currentEpisodeIndex, userInitiated = true)
}

internal fun DramaAppActivity.startNextEpisodeAutomatically(completedIndex: Int, userInitiated: Boolean = false) {
    if (episodeTransitionInProgress) return
    val drama = selectedDrama ?: return
    val nextIndex = completedIndex + 1
    if (nextIndex >= drama.total.coerceAtLeast(1)) {
        if (userInitiated) switchDramaBySwipe(forward = true) else toast(t("drama_completed"))
        return
    }
    episodeTransitionInProgress = true
    if (!userInitiated) toast(t("entering_episode", nextIndex + 1))
    selectEpisode(nextIndex)
    episodeTransitionInProgress = false
}

internal fun DramaAppActivity.handleEpisodeCompleted(index: Int) {
    val key = episodeKey(index)
    if (!completedEpisodeKeys.add(key)) return
    currentEpisodeIndex = index
    updateEpisodeStatus()
    updatePlayerProgress(playerDurationSeconds, playerDurationSeconds)
    persistNextEpisodeResume(index)
    startNextEpisodeAutomatically(index)
}

/** Pure white-label build: all episodes are free to watch with zero ad locks. */
internal fun DramaAppActivity.needsUnlock(index: Int): Boolean = false

internal fun DramaAppActivity.episodeKey(index: Int): String = "${selectedDrama?.id ?: 0}:${index + 1}"

internal fun DramaAppActivity.episodeCounterLabel(): String {
    val drama = selectedDrama ?: return "—/—"
    val total = drama.total.coerceAtLeast(1)
    val current = (currentEpisodeIndex + 1).coerceIn(1, total)
    return "$current/$total"
}

internal fun DramaAppActivity.updateEpisodeStatus() {
    val drama = selectedDrama ?: return
    val total = drama.total.coerceAtLeast(1)
    val current = (currentEpisodeIndex + 1).coerceIn(1, total)
    val counter = episodeCounterLabel()
    val accessibilityLabel = t("episode_progress", current, total, "")
    playerEpisodeCounterView?.apply {
        text = counter
        contentDescription = accessibilityLabel
    }
    playerEpisodePickerButton?.apply {
        text = "${t("episodes")} $counter"
        contentDescription = "${t("episodes")} · $accessibilityLabel"
    }
}
