package com.dramaflow.app.presentation

import android.animation.ObjectAnimator
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.core.view.ViewCompat
import com.bytedance.sdk.shortplay.api.EpisodeData
import com.bytedance.sdk.shortplay.api.PSSDK
import com.bytedance.sdk.shortplay.api.ShortPlayFragment
import com.dramaflow.app.R
import com.dramaflow.app.content.PssdkEpisodeIndexMapper
import com.dramaflow.app.content.ShortDramaSdkManager
import com.dramaflow.app.local.LocalDrama
import com.ss.ttvideoengine.Resolution

private const val SDK_PLAYER_FRAGMENT_TAG = "joyedrama.pssdk.player"
private const val PLAYER_RESOLUTION_PREFERENCE_KEY = "player_resolution_mode"
private const val PLAYER_RESOLUTION_STANDARD = "standard"
private const val PLAYER_RESOLUTION_HIGH = "high"

/**
 * Hosts the pure short-drama video player Fragment with zero ad locks or reward overlays.
 */
internal fun DramaAppActivity.showSdkDramaPlayer(
    catalogDrama: LocalDrama,
    card: ShortDramaSdkManager.DramaCard,
    startIndex: Int,
    resumePositionSeconds: Int = 0,
    previewOnly: Boolean = false,
    playbackServiceVerified: Boolean = false,
) {
    if (!playbackServiceVerified) {
        if (shortDramaSdk.playbackService().isRegionUnsupported) {
            if (previewOnly) {
                if (!playerShown) renderActiveTab()
            } else {
                showRegionDramaPreviewDialog(catalogDrama)
            }
            return
        }
        shortDramaSdk.checkPlaybackService { status -> runOnUiThread {
            if (status.supported) {
                showSdkDramaPlayer(
                    catalogDrama = catalogDrama,
                    card = card,
                    startIndex = startIndex,
                    resumePositionSeconds = resumePositionSeconds,
                    previewOnly = previewOnly,
                    playbackServiceVerified = true,
                )
            } else if (!isFinishing && !isDestroyed) {
                logStatus("PSSDK 播放服务不可用：${status.reason}")
                if (status.isRegionUnsupported) {
                    if (previewOnly) {
                        renderActiveTab()
                    } else {
                        if (!playerShown) renderActiveTab()
                        showRegionDramaPreviewDialog(catalogDrama)
                    }
                } else {
                    showBrandedChoiceDialog(
                        title = t("sdk_playback_unavailable_title"),
                        message = t("sdk_playback_unavailable_message"),
                        primaryLabel = t("retry"),
                        onPrimary = {
                            showSdkDramaPlayer(
                                catalogDrama = catalogDrama,
                                card = card,
                                startIndex = startIndex,
                                resumePositionSeconds = resumePositionSeconds,
                                previewOnly = previewOnly,
                            )
                        },
                        secondaryLabel = t("back"),
                        onSecondary = ::showCatalog,
                    )
                }
            }
        } }
        return
    }
    releasePlayer()
    if (previewOnly) configureCatalogWindow() else configurePlayerWindow()
    supportFragmentManager.findFragmentByTag(SDK_PLAYER_FRAGMENT_TAG)?.let { fragment ->
        supportFragmentManager.beginTransaction().remove(fragment).commitNowAllowingStateLoss()
    }
    selectedDrama = catalogDrama
    sdkDiscoverPreviewActive = previewOnly
    playerReturnTab = if (previewOnly) DramaAppActivity.MainTab.DISCOVER else activeTab
    currentEpisodeIndex = startIndex.coerceIn(0, catalogDrama.episodes.lastIndex.coerceAtLeast(0))
    val requestedResumeSeconds = resumePositionSeconds.coerceAtLeast(0)
    pendingSdkResumeCheckpoint = if (!previewOnly && requestedResumeSeconds > 0) {
        SdkResumeCheckpoint(currentEpisodeIndex, requestedResumeSeconds)
    } else {
        null
    }
    pendingSdkResumeSeekApplied = false
    sdkPlayerShown = true
    sdkPlaybackActive = false
    resumeSdkPlaybackWhenForeground = false
    playerProgressSeconds = requestedResumeSeconds
    playerDurationSeconds = 0
    playerIsSeeking = false
    playerIsPaused = false
    playerControlsVisible = false
    playerControlsPinnedByUser = false
    playerSpeed = 1.0f
    playerResolutionMode = null
    playerShown = true
    root.removeAllViews()
    root.setBackgroundColor(Color.BLACK)
    discoverPreviewProgressBar = null

    val container = FrameLayout(this).apply { id = View.generateViewId() }
    sdkPlayerContainerId = container.id
    root.addView(container, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT).apply {
        if (previewOnly) bottomMargin = dp(BOTTOM_NAV_HEIGHT_DP)
    })

    val fragment = shortDramaSdk.createDetailFragment(
        card = card,
        startEpisodeIndex = currentEpisodeIndex,
        startPositionSeconds = playerProgressSeconds,
        onClose = { runOnUiThread { showCatalog() } },
        needsEpisodeUnlock = { false },
        requestEpisodeUnlock = { _, listener -> listener?.onShortPlayUnlocked() },
        onEpisodeStarted = { episodeIndex, episode -> onSdkEpisodeStarted(episodeIndex, episode) },
        onItemSelected = { episodeIndex -> onSdkItemSelected(episodeIndex) },
        onPlaybackStateChanged = { episodeIndex, state -> onSdkPlaybackStateChanged(episodeIndex, state) },
        onEpisodeCompleted = ::onSdkEpisodeCompleted,
        onPlaybackProgress = { episodeIndex, progress, duration -> onSdkPlaybackProgress(episodeIndex, progress, duration) },
        onOverScroll = ::onSdkOverScroll,
        onVideoTap = { runOnUiThread { if (System.currentTimeMillis() >= ignoreVideoTapsUntilMillis) togglePlaybackFromVideoTap() } },
        onPlaybackFailure = { message -> onSdkPlaybackFailure(message) },
        onImmersiveChanged = { entering -> runOnUiThread { if (entering) enterImmersivePlayerMode(announce = false) else exitImmersivePlayerMode() } },
        onVideoInfoFetched = { episodeIndex, summary -> onSdkVideoInfoFetched(episodeIndex, summary) },
    )
    supportFragmentManager.beginTransaction()
        .replace(container.id, fragment, SDK_PLAYER_FRAGMENT_TAG)
        .commitNowAllowingStateLoss()
    root.post {
        if (sdkPlayerShown && supportFragmentManager.findFragmentByTag(SDK_PLAYER_FRAGMENT_TAG) === fragment) {
            applySavedSdkResolution(fragment)
        }
    }
    root.postDelayed({
        if (sdkPlayerShown && !playerInImmersiveMode) {
            if (previewOnly) configureCatalogWindow() else configurePlayerWindow()
        }
    }, 180L)

    root.post {
        if (!sdkPlayerShown || supportFragmentManager.findFragmentByTag(SDK_PLAYER_FRAGMENT_TAG) !== fragment) return@post
        fragment.preLoadVideo(object : PSSDK.ActionResultListener {
            override fun onSuccess() {
                logStatus("PSSDK 首集预加载完成")
            }
            override fun onFail(error: PSSDK.ErrorInfo?) {
                logStatus("PSSDK 首集预加载未完成：${error?.code ?: -1} ${error?.msg.orEmpty()}")
            }
        })
    }

    if (previewOnly) {
        attachRocketDiscoverPreviewHeader(container)
        root.addView(
            createDiscoverDramaInfoPanel(),
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(164), Gravity.BOTTOM).apply {
                bottomMargin = dp(BOTTOM_NAV_HEIGHT_DP)
            },
        )
        root.addView(
            createDiscoverEpisodeFloatButton(),
            FrameLayout.LayoutParams(dp(78), dp(68), Gravity.END or Gravity.BOTTOM).apply {
                marginEnd = dp(12)
                bottomMargin = dp(BOTTOM_NAV_HEIGHT_DP + 174)
            },
        )
        root.addView(createBottomNavigation(), FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(BOTTOM_NAV_HEIGHT_DP), Gravity.BOTTOM))
    } else {
        val topBar = createPlayerTopBar()
        playerTopChrome = topBar
        val controlDock = createSdkPlayerControlDock()
        controlDock.visibility = View.GONE
        playerControlsPanel = controlDock
        val controlsReveal = transparentPlayerTextButton(t("show_controls"), t("show_controls")) {
            showPlayerControlsFromUser()
        }
        controlsReveal.visibility = View.VISIBLE
        playerControlsRevealButton = controlsReveal
        val episodeCounter = createPlayerEpisodeCounter()
        playerEpisodeCounterView = episodeCounter
        root.addView(topBar, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(96), Gravity.TOP))
        root.addView(controlDock, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM).apply {
            marginStart = dp(12)
            marginEnd = dp(12)
            bottomMargin = 0
        })
        root.addView(controlsReveal, FrameLayout.LayoutParams(dp(86), dp(38), Gravity.END or Gravity.BOTTOM).apply {
            marginEnd = dp(14)
            bottomMargin = dp(16)
        })
        root.addView(episodeCounter, FrameLayout.LayoutParams(dp(86), dp(38), Gravity.START or Gravity.BOTTOM).apply {
            marginStart = dp(14)
            bottomMargin = dp(16)
        })
        root.post {
            topBar.bringToFront()
            controlDock.bringToFront()
            controlsReveal.bringToFront()
            episodeCounter.bringToFront()
            ViewCompat.requestApplyInsets(topBar)
            root.invalidate()
        }
        updateEpisodeStatus()
    }
    showGestureCoachmarkIfNeeded(previewOnly)
}

internal fun DramaAppActivity.showSdkDiscoverPreview(drama: LocalDrama) {
    val card = sdkDramaCardsByCatalogId[drama.id] ?: run {
        logStatus("PSSDK 推荐预览缺少内容映射：${drama.id}")
        return
    }
    showSdkDramaPlayer(drama, card, startIndex = 0, resumePositionSeconds = 0, previewOnly = true)
}

private fun DramaAppActivity.openDiscoverPreviewEpisodes() {
    val drama = selectedDrama ?: return
    val card = sdkDramaCardsByCatalogId[drama.id] ?: return
    showSdkDramaPlayer(
        catalogDrama = drama,
        card = card,
        startIndex = currentEpisodeIndex,
        resumePositionSeconds = playerProgressSeconds,
        previewOnly = false,
    )
}

private fun DramaAppActivity.createDiscoverDramaInfoPanel(): View = LinearLayout(this).apply {
    val drama = selectedDrama
    orientation = LinearLayout.VERTICAL
    setPadding(dp(16), dp(12), dp(16), dp(8))
    background = android.graphics.drawable.GradientDrawable(
        android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
        intArrayOf(0x00000000, 0xCC0D0F14.toInt(), 0xF50D0F14.toInt()),
    )
    val openEpisodes = { openDiscoverPreviewEpisodes() }
    val tags = drama?.genres?.map { providerCategoryLabel(it) }?.filter { it.isNotBlank() }?.distinct()?.take(2).orEmpty()
    if (tags.isNotEmpty()) {
        val tagRow = LinearLayout(this@createDiscoverDramaInfoPanel).apply { orientation = LinearLayout.HORIZONTAL }
        tags.forEachIndexed { idx, label ->
            tagRow.addView(TextView(this@createDiscoverDramaInfoPanel).apply {
                text = label
                textSize = 10f
                typeface = android.graphics.Typeface.DEFAULT_BOLD
                setTextColor(if (idx == 0) COLOR_CORAL_START else Color.WHITE)
                setPadding(dp(8), dp(3), dp(8), dp(3))
                background = roundedDrawable(0xBF101217.toInt(), 8)
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                if (idx > 0) marginStart = dp(6)
            })
        }
        addView(tagRow, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(4) })
    }
    addView(TextView(this@createDiscoverDramaInfoPanel).apply {
        text = drama?.title?.takeIf { it.isNotBlank() } ?: t("watch_now")
        textSize = 19f
        typeface = android.graphics.Typeface.DEFAULT_BOLD
        maxLines = 1
        ellipsize = android.text.TextUtils.TruncateAt.END
        setTextColor(Color.WHITE)
        setShadowLayer(dp(3).toFloat(), 0f, dp(1).toFloat(), Color.BLACK)
        isClickable = true
        contentDescription = t("discover_open_episodes")
        setOnClickListener { openEpisodes() }
    }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(26)))
    addView(TextView(this@createDiscoverDramaInfoPanel).apply {
        text = drama?.desc?.trim().orEmpty()
        textSize = 12f
        maxLines = 2
        ellipsize = android.text.TextUtils.TruncateAt.END
        setTextColor(0xCCFFFFFF.toInt())
        setPadding(0, dp(2), 0, dp(4))
    }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(36)))
    val progress = ProgressBar(this@createDiscoverDramaInfoPanel, null, android.R.attr.progressBarStyleHorizontal).apply {
        max = 1_000
        this.progress = 0
        progressTintList = ColorStateList.valueOf(COLOR_ACCENT)
        backgroundTintList = ColorStateList.valueOf(0x44FFFFFF)
    }
    discoverPreviewProgressBar = progress
    addView(progress, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(3)).apply {
        topMargin = dp(2)
        bottomMargin = dp(8)
    })
    addView(LinearLayout(this@createDiscoverDramaInfoPanel).apply {
        gravity = Gravity.CENTER_VERTICAL
        isClickable = true
        setPadding(dp(12), dp(6), dp(12), dp(6))
        background = roundedDrawable(0xCC171A23.toInt(), 14).apply {
            setStroke(dp(1), 0x4DFFFFFF)
        }
        contentDescription = t("discover_open_episodes")
        addView(ImageView(this@createDiscoverDramaInfoPanel).apply {
            setImageResource(R.drawable.ic_episode_stack)
            imageTintList = ColorStateList.valueOf(COLOR_ACCENT)
            scaleType = ImageView.ScaleType.CENTER_INSIDE
        }, LinearLayout.LayoutParams(dp(22), dp(22)))
        addView(TextView(this@createDiscoverDramaInfoPanel).apply {
            text = t("discover_all_episodes", drama?.total ?: 0, drama?.title.orEmpty())
            textSize = 13f
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            setTextColor(Color.WHITE)
            setPadding(dp(8), 0, dp(6), 0)
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        addView(TextView(this@createDiscoverDramaInfoPanel).apply {
            text = "›"
            textSize = 22f
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(COLOR_ACCENT)
        }, LinearLayout.LayoutParams(dp(20), dp(26)))
        setOnClickListener { openEpisodes() }
    }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(38)))
}

private fun DramaAppActivity.createDiscoverEpisodeFloatButton(): View = LinearLayout(this).apply {
    orientation = LinearLayout.VERTICAL
    gravity = Gravity.CENTER
    alpha = 1f
    isClickable = true
    contentDescription = t("discover_open_episodes")
    setPadding(dp(8), dp(6), dp(8), dp(4))
    background = android.graphics.drawable.GradientDrawable().apply {
        shape = android.graphics.drawable.GradientDrawable.RECTANGLE
        cornerRadius = dp(20).toFloat()
        setColor(0xD9121620.toInt())
        setStroke(dp(1), 0x55FFFFFF)
    }
    elevation = dp(6).toFloat()
    addView(ImageView(this@createDiscoverEpisodeFloatButton).apply {
        setImageResource(R.drawable.ic_episode_stack)
        imageTintList = ColorStateList.valueOf(COLOR_TEXT_PRIMARY)
        scaleType = ImageView.ScaleType.CENTER_INSIDE
    }, LinearLayout.LayoutParams(dp(28), dp(28)))
    addView(TextView(this@createDiscoverEpisodeFloatButton).apply {
        text = t("episodes")
        textSize = 11f
        typeface = android.graphics.Typeface.DEFAULT_BOLD
        gravity = Gravity.CENTER
        maxLines = 1
        setTextColor(COLOR_TEXT_PRIMARY)
        setPadding(0, dp(3), 0, 0)
    }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(22)))
    setOnClickListener { openDiscoverPreviewEpisodes() }
}

private fun DramaAppActivity.onSdkItemSelected(episodeIndex: Int) {
    currentEpisodeIndex = episodeIndex.coerceIn(0, selectedDrama?.episodes?.lastIndex ?: 0)
    if (pendingSdkResumeCheckpoint?.matches(currentEpisodeIndex) == false) {
        pendingSdkResumeCheckpoint = null
        pendingSdkResumeSeekApplied = false
    }
    updateEpisodeStatus()
    logStatus("PSSDK 选择分集：${episodeIndex + 1}")
}

private fun DramaAppActivity.onSdkPlaybackStateChanged(episodeIndex: Int, state: Int) {
    currentEpisodeIndex = episodeIndex.coerceIn(0, selectedDrama?.episodes?.lastIndex ?: 0)
    updateEpisodeStatus()
    val playing = state == PSSDK.PLAYBACK_STATE_PLAY
    sdkPlaybackActive = playing
    playerIsPaused = !playing
    updatePauseOverlayVisibility(!playing)
}

internal fun DramaAppActivity.showSdkResolutionPicker() {
    val fragment = currentSdkPlayerFragment() ?: return
    showBrandedOptionsDialog(
        title = t("resolution"),
        items = listOf(
            resolutionPickerItem(PLAYER_RESOLUTION_STANDARD),
            resolutionPickerItem(PLAYER_RESOLUTION_HIGH),
        ),
    ) { which ->
        val mode = if (which == 0) PLAYER_RESOLUTION_STANDARD else PLAYER_RESOLUTION_HIGH
        val selected = if (mode == PLAYER_RESOLUTION_STANDARD) Resolution.Standard else Resolution.High
        runCatching { fragment.setResolution(selected) }
            .onSuccess {
                saveAppliedResolutionMode(mode)
                toast(if (mode == PLAYER_RESOLUTION_STANDARD) t("resolution_data_saver_set") else t("resolution_hd_set"))
            }
            .onFailure { toast(t("resolution_unavailable")) }
    }
}

internal fun DramaAppActivity.resolutionControlLabel(): String = "${t("resolution")}\n${resolutionModeLabel(playerResolutionMode)}"

private fun DramaAppActivity.resolutionPickerItem(mode: String): String {
    val selected = playerResolutionMode == mode
    return "${if (selected) "✓ " else ""}${resolutionModeLabel(mode)}"
}

private fun DramaAppActivity.resolutionModeLabel(mode: String?): String = when (mode) {
    PLAYER_RESOLUTION_STANDARD -> t("resolution_data_saver")
    PLAYER_RESOLUTION_HIGH -> t("resolution_hd")
    else -> t("resolution_auto")
}

private fun DramaAppActivity.saveAppliedResolutionMode(mode: String) {
    playerResolutionMode = mode
    getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE).edit()
        .putString(PLAYER_RESOLUTION_PREFERENCE_KEY, mode)
        .apply()
    updatePlayerResolutionControl()
}

private fun DramaAppActivity.applySavedSdkResolution(fragment: ShortPlayFragment) {
    val savedMode = getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
        .getString(PLAYER_RESOLUTION_PREFERENCE_KEY, null)
        ?.takeIf { it == PLAYER_RESOLUTION_STANDARD || it == PLAYER_RESOLUTION_HIGH }
    if (savedMode == null) {
        playerResolutionMode = null
        updatePlayerResolutionControl()
        return
    }
    val savedResolution = if (savedMode == PLAYER_RESOLUTION_STANDARD) Resolution.Standard else Resolution.High
    runCatching { fragment.setResolution(savedResolution) }
        .onSuccess { saveAppliedResolutionMode(savedMode) }
        .onFailure {
            playerResolutionMode = null
            updatePlayerResolutionControl()
            logStatus("PSSDK 未能应用已保存画质：$savedMode")
        }
}

internal fun DramaAppActivity.updatePlayerResolutionControl() {
    playerResolutionButton?.apply {
        text = resolutionControlLabel()
        contentDescription = "${t("resolution")} · ${resolutionModeLabel(playerResolutionMode)}"
    }
}

private fun DramaAppActivity.showGestureCoachmarkIfNeeded(discoverPreview: Boolean) {
    val preferenceKey = if (discoverPreview) "discover_gesture_coachmark_seen" else "player_gesture_coachmark_seen"
    if (getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE).getBoolean(preferenceKey, false)) return
    val coachmark = FrameLayout(this).apply {
        background = android.graphics.drawable.ColorDrawable(0x66000000)
        isClickable = true
        setOnClickListener { finishGestureCoachmark(this, preferenceKey) }
    }
    val panel = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER
        setPadding(dp(26), dp(22), dp(26), dp(20))
        background = gradientDrawable(intArrayOf(0xDE505158.toInt(), 0xD934353A.toInt()), 26)
        addView(TextView(this@showGestureCoachmarkIfNeeded).apply {
            text = "☝"
            textSize = 48f
            gravity = Gravity.CENTER
            setTextColor(COLOR_FLOATING_GOLD)
        }.also { hand ->
            ObjectAnimator.ofFloat(hand, View.TRANSLATION_Y, dp(14).toFloat(), -dp(16).toFloat(), dp(14).toFloat()).apply {
                duration = 1_160L
                repeatCount = ObjectAnimator.INFINITE
                start()
            }
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(66)))
        addView(TextView(this@showGestureCoachmarkIfNeeded).apply {
            text = if (discoverPreview) "↕" else "↕     ↔"
            textSize = 25f
            gravity = Gravity.CENTER
            setTextColor(0xFFE2E2E5.toInt())
        })
        addView(TextView(this@showGestureCoachmarkIfNeeded).apply {
            text = t(if (discoverPreview) "discover_gesture_coachmark_title" else "player_gesture_coachmark_title")
            textSize = 18f
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            setPadding(0, dp(9), 0, 0)
        })
        addView(TextView(this@showGestureCoachmarkIfNeeded).apply {
            text = t(if (discoverPreview) "discover_gesture_coachmark" else "player_gesture_coachmark")
            textSize = 14f
            gravity = Gravity.CENTER
            setTextColor(0xD9FFFFFF.toInt())
            setPadding(0, dp(8), 0, 0)
        })
    }
    coachmark.addView(panel, FrameLayout.LayoutParams(dp(292), ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER))
    root.addView(coachmark, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
    coachmark.alpha = 0f
    coachmark.animate().alpha(1f).setDuration(260L).start()
    root.postDelayed({ if (coachmark.parent != null) finishGestureCoachmark(coachmark, preferenceKey) }, 5_000L)
}

private fun DramaAppActivity.finishGestureCoachmark(view: View, preferenceKey: String) {
    (view.parent as? ViewGroup)?.removeView(view)
    getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE).edit().putBoolean(preferenceKey, true).apply()
}

private fun DramaAppActivity.createSdkPlayerControlDock(): View = LinearLayout(this).apply {
    orientation = LinearLayout.VERTICAL
    setPadding(dp(10), dp(4), dp(10), dp(6))
    background = roundedDrawable(0xCC15171C.toInt(), 20)
    addView(createPlayerProgressControls(), LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(48)))
    addView(createPlayerActionRow(), LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
}

private fun DramaAppActivity.onSdkEpisodeStarted(episodeIndex: Int, episode: EpisodeData?) {
    sdkPlaybackActive = true
    val safeEpisodeIndex = episodeIndex.coerceIn(0, selectedDrama?.episodes?.lastIndex ?: 0)
    val historyResume = pendingSdkResumeCheckpoint?.takeIf { it.matches(safeEpisodeIndex) }
    if (pendingSdkResumeCheckpoint != null && historyResume == null) {
        pendingSdkResumeCheckpoint = null
        pendingSdkResumeSeekApplied = false
    }
    currentEpisodeIndex = safeEpisodeIndex
    playerProgressSeconds = if (historyResume != null) {
        maxOf(playerProgressSeconds, historyResume.positionSeconds)
    } else {
        0
    }
    playerDurationSeconds = 0
    lastPersistedPlaybackSecond = -1
    playerIsPaused = false
    updatePauseOverlayVisibility(false)
    updateEpisodeStatus()
    updatePlayerProgress(playerProgressSeconds, 0)
    if (sdkDiscoverPreviewActive) discoverPreviewProgressBar?.progress = 0
    if (historyResume == null) persistPlaybackProgress(0)
    if (historyResume != null && !pendingSdkResumeSeekApplied) {
        pendingSdkResumeSeekApplied = true
        root.post {
            if (sdkPlayerShown && pendingSdkResumeCheckpoint == historyResume) {
                currentSdkPlayerFragment()?.setCurrentPlayTimeSeconds(historyResume.positionSeconds)
            }
        }
    }
    episode?.let { logStatus("PSSDK 开始播放分集：${episodeIndex + 1}") }
}

private fun DramaAppActivity.onSdkEpisodeCompleted(episodeIndex: Int) {
    val safeIndex = episodeIndex.coerceIn(0, selectedDrama?.episodes?.lastIndex ?: 0)
    val key = episodeKey(safeIndex)
    if (!completedEpisodeKeys.add(key)) return
    currentEpisodeIndex = safeIndex
    persistNextEpisodeResume(safeIndex)
}

private fun DramaAppActivity.onSdkPlaybackProgress(episodeIndex: Int, rawProgress: Int, rawDuration: Int) {
    if (!sdkPlayerShown) return
    currentEpisodeIndex = episodeIndex.coerceIn(0, selectedDrama?.episodes?.lastIndex ?: 0)
    val progress = if (rawDuration > 10_000) rawProgress.coerceAtLeast(0) / 1_000 else rawProgress.coerceAtLeast(0)
    val duration = if (rawDuration > 10_000) rawDuration.coerceAtLeast(0) / 1_000 else rawDuration.coerceAtLeast(0)
    sdkPlaybackActive = true
    playerIsPaused = false
    updatePauseOverlayVisibility(false)
    val historyResume = pendingSdkResumeCheckpoint?.takeIf { it.matches(currentEpisodeIndex) }
    val displayedProgress = historyResume?.displayedProgress(progress) ?: progress
    updatePlayerProgress(displayedProgress, duration)
    if (historyResume != null && historyResume.isConfirmedBy(progress)) {
        pendingSdkResumeCheckpoint = null
        pendingSdkResumeSeekApplied = false
        logStatus("历史续播进度已确认：第 ${currentEpisodeIndex + 1} 集 @${progress}s")
    }
    if (sdkDiscoverPreviewActive && duration > 0) {
        discoverPreviewProgressBar?.progress = (displayedProgress * 1_000 / duration).coerceIn(0, 1_000)
    }
    if (pendingSdkResumeCheckpoint == null) {
        persistPlaybackProgressIfNeeded(displayedProgress)
    }
}

private fun DramaAppActivity.onSdkOverScroll(direction: Int) {
    if (direction == 0 || !sdkPlayerShown) return
    val now = android.os.SystemClock.elapsedRealtime()
    if (sdkDiscoverPreviewActive) {
        if (now - pssdkLastPreviewDramaSwitchAt < 800L) return
        val capturedDirectionIsFresh = now - pssdkLastVerticalSwipeAt < 1_300L
        val forward = if (capturedDirectionIsFresh) pssdkLastVerticalSwipeWasUp else direction > 0
        pssdkLastPreviewDramaSwitchAt = now
        switchDramaBySwipe(forward = forward)
        return
    }
    switchDramaBySwipe(forward = direction > 0)
}

internal fun DramaAppActivity.playSdkEpisodeAt(index: Int) {
    val drama = selectedDrama ?: return
    val safeIndex = index.coerceIn(0, drama.episodes.lastIndex.coerceAtLeast(0))
    val fragment = supportFragmentManager.findFragmentByTag(SDK_PLAYER_FRAGMENT_TAG) as? ShortPlayFragment ?: return
    fragment.startPlayIndex(PssdkEpisodeIndexMapper.localPositionToStartPlayIndex(safeIndex))
}

internal fun DramaAppActivity.currentSdkPlayerFragment(): ShortPlayFragment? =
    supportFragmentManager.findFragmentByTag(SDK_PLAYER_FRAGMENT_TAG) as? ShortPlayFragment

internal fun DramaAppActivity.dismissSdkDramaPlayerIfShown() {
    if (!sdkPlayerShown) return
    supportFragmentManager.findFragmentByTag(SDK_PLAYER_FRAGMENT_TAG)?.let { fragment ->
        supportFragmentManager.beginTransaction().remove(fragment).commitNowAllowingStateLoss()
    }
    sdkPlayerShown = false
    sdkDiscoverPreviewActive = false
    sdkPlaybackActive = false
    resumeSdkPlaybackWhenForeground = false
    sdkPlayerContainerId = View.NO_ID
}

private fun DramaAppActivity.onSdkPlaybackFailure(failure: ShortDramaSdkManager.PlaybackFailure): Boolean {
    sdkPlaybackActive = false
    playerIsPaused = true
    logStatus("PSSDK playback failed: code=${failure.code} msg=${failure.message}")
    runOnUiThread {
        if (!sdkPlayerShown || isFinishing || isDestroyed) return@runOnUiThread
        if (failure.isRegionUnsupported) {
            val wasPreviewOnly = sdkDiscoverPreviewActive
            val failedDrama = selectedDrama
            showCatalog()
            if (!wasPreviewOnly && failedDrama != null) {
                showRegionDramaPreviewDialog(failedDrama)
            }
            return@runOnUiThread
        }
        showBrandedChoiceDialog(
            title = t("sdk_playback_unavailable_title"),
            message = t("sdk_playback_unavailable_message"),
            primaryLabel = t("retry"),
            onPrimary = {
                shortDramaSdk.checkPlaybackService { status -> runOnUiThread {
                    when {
                        status.supported -> currentSdkPlayerFragment()?.startPlayIndex(
                            PssdkEpisodeIndexMapper.localPositionToStartPlayIndex(currentEpisodeIndex),
                        )
                        status.isRegionUnsupported -> {
                            val failedDrama = selectedDrama
                            showCatalog()
                            if (failedDrama != null) showRegionDramaPreviewDialog(failedDrama)
                        }
                        else -> logStatus("PSSDK 重试前服务检查未通过：${status.reason}")
                    }
                } }
            },
            secondaryLabel = t("back"),
            onSecondary = ::showCatalog,
        )
    }
    return true
}

private fun DramaAppActivity.onSdkVideoInfoFetched(episodeIndex: Int, summary: String) {
    if (summary.isNotBlank()) logStatus("PSSDK 剧集信息(${episodeIndex + 1})：$summary")
}
