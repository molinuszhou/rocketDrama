package com.dramaflow.app.presentation

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.Player
import com.dramaflow.app.R
import com.dramaflow.app.content.ShortDramaSdkManager
import com.dramaflow.app.local.LocalDrama
import java.util.Locale

private const val PERSISTED_DRAMA_RESTORE_FIRST_SEARCH_PAGE = 1
private const val PERSISTED_DRAMA_RESTORE_SEARCH_PAGE_SIZE = 50
private const val PERSISTED_DRAMA_RESTORE_MAX_SEARCH_PAGES = 8

internal fun DramaAppActivity.showPlayer(drama: LocalDrama, startIndex: Int, resumePositionSeconds: Int = 0) {
    val card = sdkDramaCardsByCatalogId[drama.id]
    if (card == null) {
        resolvePersistedDramaForPlayback(drama, startIndex, resumePositionSeconds)
        return
    }
    showSdkDramaPlayer(drama, card, startIndex, resumePositionSeconds)
}

private fun DramaAppActivity.resolvePersistedDramaForPlayback(
    drama: LocalDrama,
    startIndex: Int,
    resumePositionSeconds: Int,
) {
    val shortPlayId = drama.id.removePrefix("pssdk-").toLongOrNull()
    if (shortPlayId == null || drama.title.isBlank()) {
        logStatus("无法恢复历史剧集的 PSSDK 卡片：${drama.id}")
        toast(t("player_not_ready"))
        return
    }
    toast(t("loading_episode"))
    fun openResolvedCard(card: ShortDramaSdkManager.DramaCard) {
        val resolvedDrama = sdkCatalogDrama(card)
        sdkDramaCardsByCatalogId[resolvedDrama.id] = card
        saveDramaLibrarySnapshot(resolvedDrama)
        showSdkDramaPlayer(resolvedDrama, card, startIndex, resumePositionSeconds)
    }
    fun failResolution(reason: String) {
        if (isFinishing || isDestroyed) return
        logStatus("历史剧集卡片恢复失败：$shortPlayId $reason")
        toast(t("player_not_ready"))
    }
    fun resolveSearchPage(page: Int) {
        shortDramaSdk.searchPage(
            keyword = drama.title,
            page = page,
            pageSize = PERSISTED_DRAMA_RESTORE_SEARCH_PAGE_SIZE,
            onSuccess = { result -> runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                val card = result.cards.firstOrNull { it.id == shortPlayId }
                if (card != null) {
                    openResolvedCard(card)
                    return@runOnUiThread
                }
                if (result.hasMore && page < PERSISTED_DRAMA_RESTORE_MAX_SEARCH_PAGES) {
                    resolveSearchPage(page + 1)
                } else {
                    failResolution("搜索 $page 页后未找到目标短剧")
                }
            } },
            onFailure = { message -> runOnUiThread {
                failResolution(message)
            } },
        )
    }
    resolveSearchPage(PERSISTED_DRAMA_RESTORE_FIRST_SEARCH_PAGE)
}

/** Clean cinema player top bar: Back button + drama title aligned in one row below status bar. */
internal fun DramaAppActivity.createPlayerTopBar(): View {
    val shell = FrameLayout(this).apply {
        clipChildren = false
        clipToPadding = false
        background = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(0xB30D0F14.toInt(), 0x440D0F14, Color.TRANSPARENT),
        )
    }
    val row = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(10), 0, dp(16), 0)
    }
    val back = ImageView(this).apply {
        setImageResource(R.drawable.ic_arrow_back)
        imageTintList = ColorStateList.valueOf(Color.WHITE)
        scaleType = ImageView.ScaleType.CENTER_INSIDE
        background = roundedDrawable(0x7215171C, 22)
        contentDescription = t("back")
        isClickable = true
        setOnClickListener { showCatalog() }
    }
    val dramaTitle = TextView(this).apply {
        text = selectedDrama?.title.orEmpty()
        textSize = 16f
        typeface = Typeface.DEFAULT_BOLD
        setTextColor(COLOR_TEXT_PRIMARY)
        maxLines = 1
        ellipsize = android.text.TextUtils.TruncateAt.END
        gravity = Gravity.START or Gravity.CENTER_VERTICAL
        includeFontPadding = false
        setShadowLayer(dp(2).toFloat(), 0f, dp(1).toFloat(), COLOR_INK)
    }
    row.addView(back, LinearLayout.LayoutParams(dp(44), dp(44)))
    row.addView(dramaTitle, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
        marginStart = dp(10)
    })
    shell.addView(row, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(48), Gravity.TOP).apply {
        topMargin = dp(4)
    })
    ViewCompat.setOnApplyWindowInsetsListener(shell) { _, insets ->
        val safe = insets.getInsets(WindowInsetsCompat.Type.statusBars() or WindowInsetsCompat.Type.displayCutout())
        shell.setPadding(safe.left, 0, safe.right, 0)
        val alignedTop = maxOf(safe.top, dp(4))
        (row.layoutParams as FrameLayout.LayoutParams).also { params ->
            params.topMargin = alignedTop
            row.layoutParams = params
        }
        insets
    }
    ViewCompat.requestApplyInsets(shell)
    return shell
}

internal fun DramaAppActivity.switchDramaBySwipe(forward: Boolean = true) {
    if (catalogItems.size < 2) return
    val current = selectedDrama ?: return
    val currentIndex = catalogItems.indexOfFirst { it.id == current.id }.takeIf { it >= 0 } ?: return
    val nextDrama = catalogItems[(currentIndex + if (forward) 1 else catalogItems.lastIndex) % catalogItems.size]
    if (sdkDiscoverPreviewActive) showSdkDiscoverPreview(nextDrama)
    else showPlayer(nextDrama, 0)
}

internal fun DramaAppActivity.completeSeekAndResume(targetSeconds: Int) {
    if (sdkPlayerShown) {
        currentSdkPlayerFragment()?.let { fragment ->
            fragment.setCurrentPlayTimeSeconds(targetSeconds.coerceAtLeast(0))
            fragment.startPlay()
            playerProgressSeconds = targetSeconds.coerceAtLeast(0)
            playerIsSeeking = false
            playerIsPaused = false
            updatePauseOverlayVisibility(false)
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            return
        }
    }
    val player = exoPlayer
    if (player == null || player.playbackState != Player.STATE_READY) {
        playerIsSeeking = false
        toast(t("player_not_ready"))
        return
    }
    player.seekTo(targetSeconds * 1_000L)
    playerProgressSeconds = targetSeconds
    playerIsSeeking = false
    player.play()
    playerIsPaused = false
    updatePauseOverlayVisibility(false)
}

internal fun DramaAppActivity.createPlayerProgressControls(): View = LinearLayout(this).apply {
    orientation = LinearLayout.VERTICAL
    val timeRow = LinearLayout(this@createPlayerProgressControls).apply { gravity = Gravity.CENTER_VERTICAL }
    playerProgressText = TextView(this@createPlayerProgressControls).apply {
        textSize = 11f
        setTextColor(COLOR_TEXT_MUTED)
        text = "00:00 / --:--"
    }
    timeRow.addView(playerProgressText, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
    timeRow.addView(TextView(this@createPlayerProgressControls).apply {
        text = t("seek_to")
        textSize = 11f
        setTextColor(COLOR_TEXT_MUTED)
    })
    addView(timeRow)
    playerProgressSeekBar = SeekBar(this@createPlayerProgressControls).apply {
        max = 1
        progressTintList = ColorStateList.valueOf(COLOR_ACCENT)
        thumbTintList = ColorStateList.valueOf(COLOR_ACCENT)
        setPadding(0, 0, 0, 0)
        setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                if (fromUser) playerProgressText?.text = "${formatPlaybackTime(progress)} / ${formatPlaybackTime(playerDurationSeconds)}"
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) { playerIsSeeking = true }
            override fun onStopTrackingTouch(seekBar: SeekBar?) {
                val targetSeconds = seekBar?.progress ?: return
                completeSeekAndResume(targetSeconds)
            }
        })
    }
    addView(playerProgressSeekBar, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(24)))
}

internal fun DramaAppActivity.createPlayerActionRow(): View = LinearLayout(this).apply {
    orientation = LinearLayout.VERTICAL
    val primary = LinearLayout(this@createPlayerActionRow).apply { gravity = Gravity.CENTER_VERTICAL }
    val episodes = transparentPlayerTextButton("${t("episodes")} ${episodeCounterLabel()}", t("episodes")) { toggleEpisodePicker() }.apply {
        textSize = 12f; includeFontPadding = false; maxLines = 2
    }
    playerEpisodePickerButton = episodes
    primary.addView(episodes, LinearLayout.LayoutParams(0, dp(48), 1.8f))
    val quality = transparentPlayerTextButton(resolutionControlLabel(), t("resolution")) { showSdkResolutionPicker() }.apply {
        textSize = 11f; maxLines = 2; includeFontPadding = false
    }
    playerResolutionButton = quality
    primary.addView(quality, LinearLayout.LayoutParams(0, dp(48), 1f).apply { marginStart = dp(6) })
    val speed = transparentPlayerTextButton("1x", t("speed")) { showPlaybackSpeedPicker() }
    speedButton = speed
    primary.addView(speed, LinearLayout.LayoutParams(dp(48), dp(48)).apply { marginStart = dp(6) })
    val favorite = transparentPlayerIcon("", t("favorite")) { toggleFavorite() }
    favoriteButton = favorite
    updatePlayerFavoriteButton(isFavorite())
    primary.addView(favorite, LinearLayout.LayoutParams(dp(48), dp(48)).apply { marginStart = dp(6) })
    addView(primary)
    addView(LinearLayout(this@createPlayerActionRow).apply {
        gravity = Gravity.CENTER_VERTICAL
        addView(transparentPlayerTextButton(t("more"), t("more")) { showPlaybackMoreControls() }, LinearLayout.LayoutParams(0, dp(44), 1f))
        addView(transparentPlayerTextButton(t("player_hide_controls"), t("hide")) { hidePlayerControlsFromUser() }, LinearLayout.LayoutParams(0, dp(44), 1.5f).apply { marginStart = dp(8) })
    }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(44)).apply { topMargin = dp(6) })
}

internal fun DramaAppActivity.transparentPlayerTextButton(label: String, description: String, onClick: () -> Unit): TextView = TextView(this).apply {
    text = label
    textSize = 12f
    gravity = Gravity.CENTER
    setTextColor(Color.WHITE)
    background = roundedDrawable(0x6615171C, 20)
    contentDescription = description
    setOnClickListener { onClick() }
    isClickable = true
}

internal fun DramaAppActivity.createPlayerEpisodeCounter(): TextView = TextView(this).apply {
    text = episodeCounterLabel()
    textSize = 12f
    gravity = Gravity.CENTER
    setTextColor(Color.WHITE)
    background = roundedDrawable(0x6615171C, 20)
    contentDescription = t("episode_progress", currentEpisodeIndex + 1, selectedDrama?.total?.coerceAtLeast(1) ?: 1, "")
    isClickable = false
}

internal fun DramaAppActivity.setPlayerControlsVisible(visible: Boolean) {
    val shouldShow = visible || playerControlsPinnedByUser
    playerControlsVisible = shouldShow
    playerControlsPanel?.visibility = if (shouldShow) View.VISIBLE else View.GONE
    playerControlsRevealButton?.visibility = if (shouldShow) View.GONE else View.VISIBLE
    playerEpisodeCounterView?.visibility = if (shouldShow) View.GONE else View.VISIBLE
}

internal fun DramaAppActivity.showPlayerControlsFromUser() {
    playerControlsPinnedByUser = true
    setPlayerControlsVisible(true)
}

internal fun DramaAppActivity.hidePlayerControlsFromUser() {
    playerControlsPinnedByUser = false
    setPlayerControlsVisible(false)
}

internal fun DramaAppActivity.updatePauseOverlayVisibility(visible: Boolean) {
    playerPauseOverlay?.visibility = if (visible) View.VISIBLE else View.GONE
    if (playerShown || sdkPlayerShown) {
        setPlayerControlsVisible(visible)
    }
}

internal fun DramaAppActivity.togglePlaybackFromVideoTap() {
    if (sdkPlayerShown) {
        if (playerIsPaused) {
            currentSdkPlayerFragment()?.startPlay()
            sdkPlaybackActive = true
            playerIsPaused = false
            updatePauseOverlayVisibility(false)
        } else {
            currentSdkPlayerFragment()?.pausePlay()
            sdkPlaybackActive = false
            playerIsPaused = true
            updatePauseOverlayVisibility(true)
        }
        return
    }
    val player = exoPlayer ?: return
    if (player.isPlaying) {
        player.pause()
        playerIsPaused = true
        updatePauseOverlayVisibility(true)
    } else {
        if (player.playbackState == Player.STATE_IDLE) {
            selectEpisode(currentEpisodeIndex)
            return
        }
        player.play()
        playerIsPaused = false
        updatePauseOverlayVisibility(false)
    }
}

internal fun DramaAppActivity.transparentPlayerIcon(label: String, description: String, onClick: () -> Unit): TextView = TextView(this).apply {
    text = label
    textSize = if (label.length > 1) 12f else 21f
    gravity = Gravity.CENTER
    setTextColor(Color.WHITE)
    background = roundedDrawable(0x6615171C, 20)
    contentDescription = description
    setOnClickListener { onClick() }
    isClickable = true
}

internal fun DramaAppActivity.updatePlayerFavoriteButton(favorite: Boolean) {
    favoriteButton?.apply {
        alpha = 1f
        text = ""
        setTextColor(Color.WHITE)
        setCompoundDrawablesWithIntrinsicBounds(
            if (favorite) R.drawable.ic_player_favorite_filled else R.drawable.ic_player_favorite_outline,
            0,
            0,
            0,
        )
        compoundDrawablePadding = 0
        setPadding(dp(12), 0, dp(12), 0)
    }
}

internal fun DramaAppActivity.showPlaybackSpeedPicker() {
    val speeds = floatArrayOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f)
    val labels = speeds.map { "${it}x" }
    val selected = speeds.indexOfFirst { it == playerSpeed }.coerceAtLeast(0)
    showBrandedOptionsDialog(t("playback_speed"), labels, selected) { which ->
        playerSpeed = speeds[which]
        if (sdkPlayerShown) currentSdkPlayerFragment()?.setVideoSpeed(playerSpeed)
        else exoPlayer?.setPlaybackSpeed(playerSpeed)
        speedButton?.text = labels[which]
    }
}

internal fun DramaAppActivity.showPlaybackMoreControls() {
    val muteLabel = if (playerMuted) t("restore_sound") else t("mute")
    val options = listOf(muteLabel, t("increase_brightness"), t("restore_brightness"), t("immersive_mode"), t("reload_episode"))
    showBrandedOptionsDialog(t("playback_settings"), options) { which ->
        when (which) {
            0 -> {
                playerMuted = !playerMuted
                if (sdkPlayerShown) currentSdkPlayerFragment()?.setMuted(playerMuted)
                else exoPlayer?.volume = if (playerMuted) 0f else 1f
                toast(if (playerMuted) t("muted") else t("sound_restored"))
            }
            1 -> { window.attributes = window.attributes.apply { screenBrightness = 1f }; toast(t("brightness_increased")) }
            2 -> { window.attributes = window.attributes.apply { screenBrightness = -1f }; toast(t("brightness_restored")) }
            3 -> enterImmersivePlayerMode()
            4 -> if (sdkPlayerShown) playSdkEpisodeAt(currentEpisodeIndex) else selectEpisode(currentEpisodeIndex)
        }
    }
}

internal fun DramaAppActivity.enterImmersivePlayerMode(announce: Boolean = true) {
    val wasImmersive = playerInImmersiveMode
    playerInImmersiveMode = true
    if (sdkPlayerShown && !wasImmersive) currentSdkPlayerFragment()?.requestStartImmersiveMode()
    WindowCompat.setDecorFitsSystemWindows(window, false)
    WindowInsetsControllerCompat(window, window.decorView).apply {
        systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        hide(WindowInsetsCompat.Type.systemBars())
    }
    root.postDelayed({
        if (playerInImmersiveMode && (playerShown || sdkPlayerShown)) {
            WindowInsetsControllerCompat(window, window.decorView).hide(WindowInsetsCompat.Type.systemBars())
        }
    }, 140L)
    setPlayerControlsVisible(false)
    if (announce) toast(t("immersive_hint"))
}

internal fun DramaAppActivity.exitImmersivePlayerMode() {
    val wasImmersive = playerInImmersiveMode
    WindowInsetsControllerCompat(window, root).show(WindowInsetsCompat.Type.systemBars())
    playerInImmersiveMode = false
    if (sdkPlayerShown && wasImmersive) currentSdkPlayerFragment()?.requestStopImmersiveMode()
    if (playerShown || sdkPlayerShown) configurePlayerWindow() else configureCatalogWindow()
}

internal fun DramaAppActivity.updatePlayerProgress(progressSeconds: Int, durationSeconds: Int) {
    if (playerIsPaused) return
    playerProgressSeconds = progressSeconds.coerceAtLeast(0)
    if (durationSeconds > 0) playerDurationSeconds = durationSeconds
    if (!playerIsSeeking) {
        playerProgressSeekBar?.apply {
            max = playerDurationSeconds.coerceAtLeast(1)
            progress = playerProgressSeconds.coerceAtMost(max)
        }
        playerProgressText?.text = "${formatPlaybackTime(playerProgressSeconds)} / ${if (playerDurationSeconds > 0) formatPlaybackTime(playerDurationSeconds) else "--:--"}"
    }
}

internal fun DramaAppActivity.formatPlaybackTime(totalSeconds: Int): String {
    val safe = totalSeconds.coerceAtLeast(0)
    return "%02d:%02d".format(Locale.US, safe / 60, safe % 60)
}
