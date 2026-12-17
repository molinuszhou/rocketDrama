package com.dramaflow.app.presentation

import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.fragment.app.FragmentActivity
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.dramaflow.app.BuildConfig
import com.dramaflow.app.R
import com.dramaflow.app.content.ShortDramaSdkManager
import com.dramaflow.app.i18n.AppLanguage
import com.dramaflow.app.local.LocalDrama
import com.dramaflow.app.local.LocalEpisode
import java.util.UUID

/**
 * Pure short-drama entry activity (white-label build without ads or reward mechanics).
 */
class DramaAppActivity : FragmentActivity() {
    internal lateinit var root: FrameLayout
    internal var catalogPage: View? = null
    internal var catalogItems: List<LocalDrama> = emptyList()
    internal val sdkDramaCardsByCatalogId = mutableMapOf<String, ShortDramaSdkManager.DramaCard>()
    internal var sdkCatalogCategories: List<ShortDramaSdkManager.Category> = emptyList()
    internal var categoryCatalogItems: List<LocalDrama> = emptyList()
    internal var selectedCatalogCategoryId: Long? = null
    internal var catalogLanguageRequestGeneration = 0
    internal var categoryNextPage = 1
    internal var categoryHasMorePages = false
    internal var categoryPageLoadInFlight = false
    internal var sdkPlayerShown = false
    internal var sdkPlayerContainerId = View.NO_ID
    internal var sdkDiscoverPreviewActive = false
    internal var discoverPreviewProgressBar: ProgressBar? = null
    internal var discoverPreviewPresented = false
    internal var playerReturnTab: MainTab = MainTab.HOME
    internal var selectedCatalogGenre: String? = null
    internal var activeTab: MainTab = MainTab.DISCOVER
    internal var systemBarsTopInset = 0
    internal var systemBarsBottomInset = 0
    internal var profileCollectionPageShown = false
    internal var profileCollectionShowsFavorites = false
    internal var exoPlayer: ExoPlayer? = null
    internal var playerView: PlayerView? = null
    internal val progressHandler = Handler(Looper.getMainLooper())
    internal val progressTicker = object : Runnable {
        override fun run() {
            val player = exoPlayer
            if (playerShown && player != null) {
                val duration = player.duration.takeIf { it > 0 }?.div(1_000L)?.toInt() ?: playerDurationSeconds
                val position = player.currentPosition.coerceAtLeast(0L).div(1_000L).toInt()
                updatePlayerProgress(position, duration)
                persistPlaybackProgressIfNeeded(position)
                progressHandler.postDelayed(this, 500L)
            }
        }
    }
    internal var playerShown = false
    internal var startupContentInitializationStarted = false
    internal var startupCatalogFinished = false
    internal var startupPosterPreloadFinished = false
    internal var startupMinimumVisualFinished = false
    internal var startupContentHandoffFinished = false
    internal var startupPosterPreloadPercent = 0
    internal var startupCatalogFailure: String? = null
    internal var restoringBackgroundReturn = false
    internal var shortDramaRetryAttempt = 0
    internal var shortDramaRetryScheduled = false
    internal var shortDramaRetryGeneration = 0
    internal var pendingShortDramaDiagnostic: String? = null
    internal var shownShortDramaDiagnostic: String? = null
    internal var shortDramaDiagnosticDialogShowing = false
    internal var shortDramaDiagnosticNotBeforeElapsedMillis = 0L
    internal var shortDramaDiagnosticDialog: AlertDialog? = null
    internal var startupProgressBar: View? = null
    internal var startupProgressLabel: TextView? = null
    internal var resumePlaybackWhenForeground = false
    internal var resumeSdkPlaybackWhenForeground = false
    internal var sdkPlaybackActive = false
    internal var restorePlayerAfterCatalog = false
    internal var restoredDramaId: String? = null
    internal var restoredEpisodeIndex = 0
    internal var restoredPositionSeconds = 0
    internal var pendingSdkResumeCheckpoint: SdkResumeCheckpoint? = null
    internal var pendingSdkResumeSeekApplied = false
    internal var selectedDrama: LocalDrama? = null
    internal var currentEpisodeIndex = 0
    internal var playerEpisodeCounterView: TextView? = null
    internal var playerEpisodePickerButton: TextView? = null
    internal var playerResolutionMode: String? = null
    internal var playerResolutionButton: TextView? = null
    internal var playerProgressSeekBar: SeekBar? = null
    internal var playerProgressText: TextView? = null
    internal var speedButton: TextView? = null
    internal var favoriteButton: TextView? = null
    internal var playerControlsPanel: View? = null
    internal var playerControlsRevealButton: View? = null
    internal var playerDescriptionView: TextView? = null
    internal var playerDescriptionContainer: View? = null
    internal var playerDescriptionExpanded = false
    internal var playerControlsVisible = true
    internal var playerControlsPinnedByUser = false
    internal var playerTopChrome: View? = null
    internal var playerProgressSeconds = 0
    internal var playerDurationSeconds = 0
    internal var pendingResumePositionSeconds = 0
    internal var lastPersistedPlaybackSecond = -1
    internal var playerPauseOverlay: TextView? = null
    internal var playerIsSeeking = false
    internal var playerIsPaused = false
    internal var playerMuted = false
    internal var playerSpeed = 1.0f
    internal var lastSwipeNextAtMillis = 0L
    internal var episodeTransitionInProgress = false
    internal var playerInImmersiveMode = false
    internal var navigationBackCallback: OnBackPressedCallback? = null
    internal var episodePickerDialog: AlertDialog? = null
    internal var catalogNextPage = 2
    internal var catalogHasMorePages = false
    internal var catalogPageLoadInFlight = false
    internal var pssdkSwipeDownX = 0f
    internal var pssdkSwipeDownY = 0f
    internal var pssdkSwipeCandidate = false
    internal var pssdkLastHorizontalSwipeAt = 0L
    internal var pssdkLastVerticalSwipeAt = 0L
    internal var pssdkLastVerticalSwipeWasUp = false
    internal var pssdkLastPreviewDramaSwitchAt = 0L
    internal val completedEpisodeKeys = mutableSetOf<String>()
    internal var ignoreVideoTapsUntilMillis = 0L
    internal val favorites by lazy { getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE) }
    internal val playbackHistory by lazy { getSharedPreferences(PLAYBACK_HISTORY_PREFERENCES, Context.MODE_PRIVATE) }
    internal val persistedDramaLibrary by lazy { getSharedPreferences(PERSISTED_DRAMA_LIBRARY_PREFERENCES, Context.MODE_PRIVATE) }
    internal val shortDramaSdk by lazy { ShortDramaSdkManager.get(applicationContext) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (BuildConfig.SCREENSHOT_PROTECTION_ENABLED) {
            window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        }
        val freshLauncherStart = intent.getBooleanExtra(EXTRA_FRESH_LAUNCH, false)
        val savedStateCheckpoint = savedInstanceState?.let(::checkpointFromSavedInstanceState)
        val checkpoint = savedStateCheckpoint?.takeIf { it.isFresh(System.currentTimeMillis()) }
            ?: if (freshLauncherStart) {
                clearBackgroundReturnCheckpoint()
                null
            } else {
                readBackgroundReturnCheckpoint()
            }
        checkpoint?.let {
            restoreBackgroundReturnSurface(it)
            restoringBackgroundReturn = true
            logStatus("恢复后台回收前页面：${activeTab.name}")
        }
        root = FrameLayout(this).apply { background = pageCanvasDrawable() }
        setContentView(root)
        ViewCompat.setOnApplyWindowInsetsListener(root) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            systemBarsTopInset = bars.top
            systemBarsBottomInset = bars.bottom
            if (Build.VERSION.SDK_INT >= 35) {
                view.setPadding(0, bars.top, 0, bars.bottom)
            }
            insets
        }
        configureCatalogWindow()
        navigationBackCallback = object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                when {
                    profileCollectionPageShown -> {
                        profileCollectionPageShown = false
                        profileCollectionShowsFavorites = false
                        activeTab = MainTab.PROFILE
                        renderActiveTab()
                    }
                    playerShown || sdkPlayerShown -> showCatalog()
                    else -> finish()
                }
            }
        }
        onBackPressedDispatcher.addCallback(this, requireNotNull(navigationBackCallback))
        beginStartupExperience()
    }

    override fun onPostResume() {
        super.onPostResume()
        if (resumePlaybackWhenForeground && playerShown) {
            exoPlayer?.play()
            playerIsPaused = false
            updatePauseOverlayVisibility(false)
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            resumePlaybackWhenForeground = false
        }
        if (resumeSdkPlaybackWhenForeground && sdkPlayerShown) {
            currentSdkPlayerFragment()?.startPlay()
            sdkPlaybackActive = true
            playerIsPaused = false
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            resumeSdkPlaybackWhenForeground = false
        }
        val currentService = shortDramaSdk.playbackService()
        if (currentService.checked && !currentService.supported && !playerShown && !sdkPlayerShown && catalogItems.isNotEmpty()) {
            shortDramaSdk.checkPlaybackService { refreshed -> runOnUiThread {
                if (!isFinishing && !isDestroyed && !playerShown && !sdkPlayerShown && refreshed.supported) {
                    discoverPreviewPresented = false
                    renderActiveTab()
                }
            } }
        }
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        observePssdkSwipe(event)
        return super.dispatchTouchEvent(event)
    }

    private fun observePssdkSwipe(event: MotionEvent) {
        if (!sdkPlayerShown) return
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                pssdkSwipeDownX = event.rawX
                pssdkSwipeDownY = event.rawY
                val topReserved = dp(if (sdkDiscoverPreviewActive) 24 else 110).toFloat()
                val bottomReserved = (root.height - dp(if (sdkDiscoverPreviewActive) 170 else 150)).toFloat()
                pssdkSwipeCandidate = event.rawY in topReserved..bottomReserved
            }
            MotionEvent.ACTION_POINTER_DOWN, MotionEvent.ACTION_CANCEL -> pssdkSwipeCandidate = false
            MotionEvent.ACTION_UP -> {
                if (!pssdkSwipeCandidate) return
                pssdkSwipeCandidate = false
                val dx = event.rawX - pssdkSwipeDownX
                val dy = event.rawY - pssdkSwipeDownY
                val now = android.os.SystemClock.elapsedRealtime()
                if (kotlin.math.abs(dx) >= dp(84) && kotlin.math.abs(dx) > kotlin.math.abs(dy) * 1.35f && now - pssdkLastHorizontalSwipeAt >= 650L) {
                    pssdkLastHorizontalSwipeAt = now
                    root.post { if (sdkPlayerShown) switchDramaBySwipe(forward = dx < 0f) }
                } else if (kotlin.math.abs(dy) >= dp(84) && kotlin.math.abs(dy) > kotlin.math.abs(dx) * 1.35f && now - pssdkLastVerticalSwipeAt >= 650L) {
                    val swipeWasUp = dy < 0f
                    pssdkLastVerticalSwipeAt = now
                    pssdkLastVerticalSwipeWasUp = swipeWasUp
                    if (sdkDiscoverPreviewActive && now - pssdkLastPreviewDramaSwitchAt >= 800L) {
                        pssdkLastPreviewDramaSwitchAt = now
                        root.post {
                            if (sdkPlayerShown && sdkDiscoverPreviewActive) {
                                switchDramaBySwipe(forward = swipeWasUp)
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
    }

    override fun onStop() {
        persistPlaybackProgress()
        persistBackgroundReturnCheckpoint()
        resumePlaybackWhenForeground = playerShown && exoPlayer?.isPlaying == true
        if (resumePlaybackWhenForeground) exoPlayer?.pause()
        resumeSdkPlaybackWhenForeground = sdkPlayerShown && sdkPlaybackActive && !playerIsPaused
        if (resumeSdkPlaybackWhenForeground) currentSdkPlayerFragment()?.pausePlay()
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        super.onStop()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putBoolean(STATE_PLAYER_VISIBLE, (playerShown || sdkPlayerShown) && !sdkDiscoverPreviewActive)
        outState.putString(STATE_DRAMA_ID, selectedDrama?.id)
        outState.putInt(STATE_EPISODE_INDEX, currentEpisodeIndex)
        outState.putInt(STATE_POSITION_SECONDS, exoPlayer?.currentPosition?.div(1_000L)?.toInt() ?: playerProgressSeconds)
        outState.putString(STATE_ACTIVE_TAB_NAME, activeTab.name)
        outState.putString(STATE_PLAYER_RETURN_TAB_NAME, playerReturnTab.name)
        outState.putInt(STATE_TASKS_SCROLL_Y, 0)
        outState.putLong(STATE_SAVED_AT_MILLIS, System.currentTimeMillis())
        persistBackgroundReturnCheckpoint()
        super.onSaveInstanceState(outState)
    }

    override fun onDestroy() {
        dismissSdkDramaPlayerIfShown()
        releasePlayer()
        super.onDestroy()
    }

    internal fun loadCatalog() {
        loadShortDramaSdkCatalog()
    }

    private fun loadShortDramaSdkCatalog() {
        renderLoading(t("loading_catalog"))
        shortDramaSdk.initializeIfEnabled { initialization -> runOnUiThread {
            when (initialization) {
                ShortDramaSdkManager.Initialization.Ready -> shortDramaSdk.loadDiscovery(
                    onSuccess = { discovery -> runOnUiThread {
                        val cards = (discovery.popular + discovery.latest)
                            .distinctBy { it.id }
                            .filter { it.title.isNotBlank() }
                        sdkDramaCardsByCatalogId.clear()
                        cards.forEach { card -> sdkDramaCardsByCatalogId[sdkCatalogId(card.id)] = card }
                        catalogItems = cards.map(::sdkCatalogDrama)
                        catalogNextPage = 2
                        catalogHasMorePages = discovery.hasMore
                        catalogPageLoadInFlight = false
                        refreshSdkCategories()
                        if (catalogItems.isEmpty()) renderFailure(t("catalog_empty")) else renderActiveTab()
                    } },
                    onFailure = { message -> runOnUiThread { renderFailure(t("catalog_load_failed", message)) } },
                )
                is ShortDramaSdkManager.Initialization.InvalidConfiguration -> renderFailure(t("catalog_load_failed", initialization.message))
                is ShortDramaSdkManager.Initialization.Failed -> renderFailure(t("catalog_load_failed", initialization.message))
                ShortDramaSdkManager.Initialization.Disabled -> renderFailure(t("catalog_load_failed", "Short-drama SDK is disabled in this build"))
            }
        } }
    }

    internal fun loadNextCatalogPage(restoreScrollY: Int) {
        val categoryId = selectedCatalogCategoryId
        if (categoryId != null) {
            loadNextSdkCategoryPage(categoryId, restoreScrollY)
            return
        }
        if (catalogPageLoadInFlight || !catalogHasMorePages || activeTab != MainTab.HOME) return
        catalogPageLoadInFlight = true
        shortDramaSdk.loadDiscoveryPage(catalogNextPage, onSuccess = { discovery -> runOnUiThread {
            val incoming = (discovery.popular + discovery.latest).filter { it.title.isNotBlank() }
            val merged = (sdkDramaCardsByCatalogId.values + incoming).distinctBy { it.id }
            incoming.forEach { sdkDramaCardsByCatalogId[sdkCatalogId(it.id)] = it }
            catalogItems = merged.map(::sdkCatalogDrama)
            catalogHasMorePages = discovery.hasMore && incoming.isNotEmpty()
            catalogNextPage += 1
            catalogPageLoadInFlight = false
            renderActiveTab()
            (catalogPage as? ScrollView)?.post { (catalogPage as? ScrollView)?.scrollTo(0, restoreScrollY) }
        } }, onFailure = { message -> runOnUiThread {
            catalogPageLoadInFlight = false
            catalogHasMorePages = false
            logStatus("PSSDK next catalog page unavailable: $message")
            renderActiveTab()
            (catalogPage as? ScrollView)?.post { (catalogPage as? ScrollView)?.scrollTo(0, restoreScrollY) }
        } })
    }

    internal fun selectSdkCatalogCategory(category: ShortDramaSdkManager.Category?) {
        selectedCatalogCategoryId = category?.id
        selectedCatalogGenre = category?.name
        categoryCatalogItems = emptyList()
        categoryNextPage = 1
        categoryHasMorePages = false
        categoryPageLoadInFlight = false
        if (category == null) {
            renderActiveTab()
            return
        }
        categoryPageLoadInFlight = true
        renderActiveTab()
        shortDramaSdk.loadCategoryPage(category.id, categoryNextPage, onSuccess = { page -> runOnUiThread {
            if (selectedCatalogCategoryId != category.id) return@runOnUiThread
            page.cards.forEach { sdkDramaCardsByCatalogId[sdkCatalogId(it.id)] = it }
            categoryCatalogItems = page.cards.distinctBy { it.id }.map(::sdkCatalogDrama)
            categoryHasMorePages = page.hasMore && page.cards.isNotEmpty()
            categoryNextPage = 2
            categoryPageLoadInFlight = false
            renderActiveTab()
        } }, onFailure = { message -> runOnUiThread {
            if (selectedCatalogCategoryId != category.id) return@runOnUiThread
            categoryPageLoadInFlight = false
            categoryHasMorePages = false
            logStatus("PSSDK category page unavailable: $message")
            renderActiveTab()
        } })
    }

    private fun loadNextSdkCategoryPage(categoryId: Long, restoreScrollY: Int) {
        if (categoryPageLoadInFlight || !categoryHasMorePages || activeTab != MainTab.HOME) return
        categoryPageLoadInFlight = true
        shortDramaSdk.loadCategoryPage(categoryId, categoryNextPage, onSuccess = { page -> runOnUiThread {
            if (selectedCatalogCategoryId != categoryId) return@runOnUiThread
            val incoming = page.cards.filter { it.title.isNotBlank() }
            incoming.forEach { sdkDramaCardsByCatalogId[sdkCatalogId(it.id)] = it }
            categoryCatalogItems = (categoryCatalogItems + incoming.map(::sdkCatalogDrama)).distinctBy { it.id }
            categoryHasMorePages = page.hasMore && incoming.isNotEmpty()
            categoryNextPage += 1
            categoryPageLoadInFlight = false
            renderActiveTab()
            (catalogPage as? ScrollView)?.post { (catalogPage as? ScrollView)?.scrollTo(0, restoreScrollY) }
        } }, onFailure = { message -> runOnUiThread {
            if (selectedCatalogCategoryId != categoryId) return@runOnUiThread
            categoryPageLoadInFlight = false
            categoryHasMorePages = false
            logStatus("PSSDK next category page unavailable: $message")
            renderActiveTab()
            (catalogPage as? ScrollView)?.post { (catalogPage as? ScrollView)?.scrollTo(0, restoreScrollY) }
        } })
    }

    internal fun refreshSdkCategories(expectedLanguageTag: String? = null, expectedGeneration: Int? = null) {
        shortDramaSdk.loadCategories(onSuccess = { categories -> runOnUiThread {
            if (expectedLanguageTag != null && AppLanguage.tag(this) != expectedLanguageTag) return@runOnUiThread
            if (expectedGeneration != null && catalogLanguageRequestGeneration != expectedGeneration) return@runOnUiThread
            sdkCatalogCategories = categories
            if (startupContentInitializationStarted && (activeTab == MainTab.HOME || activeTab == MainTab.DISCOVER)) renderActiveTab()
        } }, onFailure = { message -> logStatus("PSSDK categories unavailable: $message") })
    }

    internal fun refreshSdkCatalogForContentLanguage(languageTag: String) {
        if (sdkPlayerShown || playerShown) return
        val generation = ++catalogLanguageRequestGeneration
        selectedCatalogCategoryId = null
        selectedCatalogGenre = null
        categoryCatalogItems = emptyList()
        categoryNextPage = 1
        categoryHasMorePages = false
        categoryPageLoadInFlight = false
        catalogPageLoadInFlight = true
        refreshSdkCategories(expectedLanguageTag = languageTag, expectedGeneration = generation)
        shortDramaSdk.loadDiscovery(onSuccess = { discovery -> runOnUiThread {
            if (catalogLanguageRequestGeneration != generation || AppLanguage.tag(this) != languageTag) return@runOnUiThread
            val cards = (discovery.popular + discovery.latest)
                .distinctBy { it.id }
                .filter { it.title.isNotBlank() }
            if (cards.isNotEmpty()) {
                sdkDramaCardsByCatalogId.clear()
                cards.forEach { card -> sdkDramaCardsByCatalogId[sdkCatalogId(card.id)] = card }
                catalogItems = cards.map(::sdkCatalogDrama)
                catalogNextPage = 2
                catalogHasMorePages = discovery.hasMore
            }
            catalogPageLoadInFlight = false
            if (activeTab == MainTab.HOME || activeTab == MainTab.DISCOVER) renderActiveTab()
        } }, onFailure = { message -> runOnUiThread {
            if (catalogLanguageRequestGeneration != generation || AppLanguage.tag(this) != languageTag) return@runOnUiThread
            catalogPageLoadInFlight = false
            logStatus("PSSDK language refresh unavailable: $message")
            if (activeTab == MainTab.HOME || activeTab == MainTab.DISCOVER) renderActiveTab()
        } })
    }

    internal fun sdkCatalogId(shortPlayId: Long): String = "pssdk-$shortPlayId"

    internal fun sdkCatalogDrama(card: ShortDramaSdkManager.DramaCard): LocalDrama {
        val total = card.totalEpisodes.coerceAtLeast(1)
        return LocalDrama(
            id = sdkCatalogId(card.id),
            title = card.title,
            desc = card.summary,
            coverImage = card.coverUrl,
            total = total,
            freeEpisodes = total,
            genres = card.genres,
            episodes = (0 until total).map { index ->
                LocalEpisode(
                    id = "pssdk-${card.id}-episode-${index + 1}",
                    dramaId = sdkCatalogId(card.id),
                    index = index,
                    title = "Episode ${index + 1}",
                    durationSeconds = 0,
                    coverUrl = card.coverUrl,
                    entitlement = "FREE",
                )
            },
        )
    }

    internal enum class MainTab(val languageKey: String, val iconRes: Int) {
        DISCOVER("discover", R.drawable.ic_nav_discover),
        HOME("home", R.drawable.ic_nav_home),
        TASKS("rewards", R.drawable.ic_nav_rewards),
        PROFILE("profile", R.drawable.ic_nav_profile),
    }

    internal fun renderActiveTab() {
        profileCollectionPageShown = false
        playerShown = false
        configureCatalogWindow()
        val page = when (activeTab) {
            MainTab.HOME -> createHomePage()
            MainTab.DISCOVER -> createDiscoverPage()
            MainTab.TASKS -> createRewardsComingSoonPage()
            MainTab.PROFILE -> createProfilePage()
        }
        catalogPage = page
        root.removeAllViews()
        root.addView(page, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        if (activeTab == MainTab.HOME) {
            root.addView(
                createRocketHomeHeader(),
                FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(RocketBrowseHeaderLayoutPolicy.HEADER_HEIGHT_DP), Gravity.TOP),
            )
            root.addView(
                createHomeBrowseControls(),
                FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(RocketBrowseHeaderLayoutPolicy.CATEGORIES_HEIGHT_DP), Gravity.TOP).apply {
                    topMargin = dp(RocketBrowseHeaderLayoutPolicy.HEADER_HEIGHT_DP)
                },
            )
        } else {
            root.addView(
                createPureDramaHeader(includeSearch = activeTab == MainTab.DISCOVER),
                FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(RocketBrowseHeaderLayoutPolicy.HEADER_HEIGHT_DP), Gravity.TOP),
            )
        }
        root.addView(createBottomNavigation(), FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(BOTTOM_NAV_HEIGHT_DP), Gravity.BOTTOM))
    }

    internal fun toggleFavorite() {
        val drama = selectedDrama ?: return
        val dramaId = drama.id
        val key = "favorite_$dramaId"
        val nowFavorite = !favorites.getBoolean(key, false)
        favorites.edit().putBoolean(key, nowFavorite).apply()
        if (nowFavorite) saveDramaLibrarySnapshot(drama)
        updatePlayerFavoriteButton(nowFavorite)
        toast(if (nowFavorite) t("favorite_added") else t("favorite_removed"))
    }

    internal fun isFavorite(): Boolean = selectedDrama?.id?.let { favorites.getBoolean("favorite_$it", false) } ?: false

    internal fun showCatalog() {
        exitImmersivePlayerMode()
        configureCatalogWindow()
        releasePlayer()
        dismissSdkDramaPlayerIfShown()
        playerShown = false
        activeTab = playerReturnTab
        if (activeTab == MainTab.DISCOVER) discoverPreviewPresented = false
        if (catalogItems.isNotEmpty()) renderActiveTab() else loadCatalog()
    }

    internal fun renderStartupLoading() {
        playerShown = false
        configureCatalogWindow()
        root.removeAllViews()
        root.setBackgroundColor(COLOR_BACKGROUND)
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(44), dp(28), dp(44), dp(28))
        }
        column.addView(ImageView(this).apply {
            setImageResource(R.drawable.ic_rocket_brand)
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            contentDescription = t("brand_name")
        }, LinearLayout.LayoutParams(dp(112), dp(112)).apply { bottomMargin = dp(18) })
        startupProgressLabel = TextView(this).apply {
            text = t("startup_loading")
            textSize = 18f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(COLOR_TEXT_PRIMARY)
        }
        column.addView(startupProgressLabel)
        startupProgressBar = WhiteLoadingRingView(this).apply { contentDescription = t("startup_loading") }
        column.addView(startupProgressBar, LinearLayout.LayoutParams(dp(42), dp(42)).apply {
            gravity = Gravity.CENTER_HORIZONTAL
            topMargin = dp(18)
        })
        root.addView(column, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
    }

    internal fun updateStartupProgress(progress: Int, label: String) {
        startupProgressBar?.contentDescription = label
        startupProgressLabel?.text = t("startup_loading")
        startupProgressLabel?.contentDescription = label
    }

    internal fun configureCatalogWindow() {
        WindowCompat.setDecorFitsSystemWindows(window, true)
        window.statusBarColor = COLOR_BACKGROUND
        window.navigationBarColor = COLOR_BACKGROUND
        root.setBackgroundColor(COLOR_BACKGROUND)
        WindowInsetsControllerCompat(window, root).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
            show(WindowInsetsCompat.Type.systemBars())
        }
    }

    internal fun configurePlayerWindow() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }
        WindowInsetsControllerCompat(window, window.decorView).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            if (playerInImmersiveMode) {
                hide(WindowInsetsCompat.Type.systemBars())
            } else {
                show(WindowInsetsCompat.Type.statusBars())
                hide(WindowInsetsCompat.Type.navigationBars())
            }
        }
        root.post {
            if ((playerShown || sdkPlayerShown) && !playerInImmersiveMode) {
                WindowInsetsControllerCompat(window, window.decorView).hide(WindowInsetsCompat.Type.navigationBars())
            }
        }
        root.requestLayout()
        ViewCompat.requestApplyInsets(root)
    }

    internal fun renderLoading(message: String) {
        playerShown = false
        root.removeAllViews()
        val column = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER }
        column.addView(WhiteLoadingRingView(this), LinearLayout.LayoutParams(dp(42), dp(42)).apply {
            gravity = Gravity.CENTER_HORIZONTAL
        })
        column.addView(TextView(this).apply {
            text = message
            textSize = 16f
            setTextColor(COLOR_TEXT_PRIMARY)
            gravity = Gravity.CENTER
            setPadding(0, dp(16), 0, 0)
        })
        root.addView(column, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
    }

    internal fun renderFailure(message: String) {
        playerShown = false
        root.removeAllViews()
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(28), dp(28), dp(28), dp(28))
        }
        column.addView(TextView(this).apply {
            text = t("server_unavailable")
            textSize = 22f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(COLOR_TEXT_PRIMARY)
        })
        column.addView(TextView(this).apply {
            text = message
            textSize = 14f
            gravity = Gravity.CENTER
            setTextColor(COLOR_TEXT_MUTED)
            setPadding(0, dp(12), 0, 0)
        })
        column.addView(TextView(this).apply {
            text = t("server_hint")
            textSize = 13f
            gravity = Gravity.CENTER
            setTextColor(COLOR_TEXT_MUTED)
            setPadding(0, dp(8), 0, 0)
        })
        column.addView(Button(this).apply {
            text = t("retry")
            isAllCaps = false
            setOnClickListener { loadCatalog() }
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { gravity = Gravity.CENTER_HORIZONTAL; topMargin = dp(10) })
        root.addView(column, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
    }

    internal fun resumePreferenceKey(dramaId: String, suffix: String): String = "resume_${suffix}_${dramaId}"

    internal fun saveDramaLibrarySnapshot(drama: LocalDrama) {
        PersistedDramaLibrary.save(persistedDramaLibrary, drama)
    }

    internal fun savedDramaLibraryItems(): List<LocalDrama> {
        catalogItems.asSequence()
            .filter { drama ->
                favorites.getBoolean("favorite_${drama.id}", false) ||
                    playbackHistory.contains(resumePreferenceKey(drama.id, "episode"))
            }
            .forEach(::saveDramaLibrarySnapshot)
        return PersistedDramaLibrary.mergeWithCurrentCatalog(
            currentCatalog = catalogItems,
            persistedSnapshots = PersistedDramaLibrary.snapshots(persistedDramaLibrary),
        )
    }

    internal fun findRestorableDrama(dramaId: String): LocalDrama? =
        catalogItems.firstOrNull { it.id == dramaId }
            ?: PersistedDramaLibrary.snapshots(persistedDramaLibrary)
                .firstOrNull { it.id == dramaId }
                ?.toLocalDrama()

    internal fun savedResumeEpisodeIndex(drama: LocalDrama): Int = playbackHistory
        .getInt(resumePreferenceKey(drama.id, "episode"), 0)
        .coerceIn(0, drama.episodes.lastIndex.coerceAtLeast(0))

    internal fun savedResumePositionSeconds(drama: LocalDrama): Int = playbackHistory
        .getInt(resumePreferenceKey(drama.id, "position"), 0)
        .coerceAtLeast(0)

    internal fun persistPlaybackProgressIfNeeded(positionSeconds: Int) {
        if (positionSeconds == lastPersistedPlaybackSecond || positionSeconds % 3 != 0) return
        persistPlaybackProgress(positionSeconds)
    }

    internal fun persistPlaybackProgress(positionSeconds: Int = playerProgressSeconds) {
        val drama = selectedDrama ?: return
        if (sdkDiscoverPreviewActive) return
        if ((!playerShown && !sdkPlayerShown) || currentEpisodeIndex !in drama.episodes.indices) return
        val safePosition = positionSeconds.coerceAtLeast(0)
        playbackHistory.edit()
            .putInt(resumePreferenceKey(drama.id, "episode"), currentEpisodeIndex)
            .putInt(resumePreferenceKey(drama.id, "position"), safePosition)
            .putLong(resumePreferenceKey(drama.id, "last_watched_at"), System.currentTimeMillis())
            .apply()
        saveDramaLibrarySnapshot(drama)
        lastPersistedPlaybackSecond = safePosition
    }

    private fun checkpointFromSavedInstanceState(state: Bundle): AppReturnCheckpoint = AppReturnCheckpoint(
        activeTabName = state.getString(STATE_ACTIVE_TAB_NAME).orEmpty(),
        playerReturnTabName = state.getString(STATE_PLAYER_RETURN_TAB_NAME).orEmpty(),
        playerVisible = state.getBoolean(STATE_PLAYER_VISIBLE, false),
        dramaId = state.getString(STATE_DRAMA_ID),
        episodeIndex = state.getInt(STATE_EPISODE_INDEX, -1),
        positionSeconds = state.getInt(STATE_POSITION_SECONDS, -1),
        tasksScrollY = state.getInt(STATE_TASKS_SCROLL_Y, 0).coerceAtLeast(0),
        savedAtMillis = state.getLong(STATE_SAVED_AT_MILLIS, 0L),
    )

    internal fun persistBackgroundReturnCheckpoint() {
        val playerCanResume = (playerShown || sdkPlayerShown) && !sdkDiscoverPreviewActive &&
            selectedDrama != null && currentEpisodeIndex >= 0
        val positionSeconds = (exoPlayer?.currentPosition?.div(1_000L)?.toInt() ?: playerProgressSeconds)
            .coerceAtLeast(playerProgressSeconds)
            .coerceAtLeast(0)
        val editor = playbackHistory.edit()
            .putString(APP_RETURN_ACTIVE_TAB_NAME, activeTab.name)
            .putString(APP_RETURN_PLAYER_RETURN_TAB_NAME, playerReturnTab.name)
            .putBoolean(APP_RETURN_PLAYER_VISIBLE, playerCanResume)
            .putInt(APP_RETURN_TASKS_SCROLL_Y, 0)
            .putLong(APP_RETURN_SAVED_AT_MILLIS, System.currentTimeMillis())
        if (playerCanResume) {
            editor
                .putString(APP_RETURN_DRAMA_ID, selectedDrama?.id)
                .putInt(APP_RETURN_EPISODE_INDEX, currentEpisodeIndex)
                .putInt(APP_RETURN_POSITION_SECONDS, positionSeconds)
        } else {
            editor
                .remove(APP_RETURN_DRAMA_ID)
                .remove(APP_RETURN_EPISODE_INDEX)
                .remove(APP_RETURN_POSITION_SECONDS)
        }
        editor.commit()
    }

    private fun readBackgroundReturnCheckpoint(): AppReturnCheckpoint? {
        val checkpoint = AppReturnCheckpoint(
            activeTabName = playbackHistory.getString(APP_RETURN_ACTIVE_TAB_NAME, null).orEmpty(),
            playerReturnTabName = playbackHistory.getString(APP_RETURN_PLAYER_RETURN_TAB_NAME, null).orEmpty(),
            playerVisible = playbackHistory.getBoolean(APP_RETURN_PLAYER_VISIBLE, false),
            dramaId = playbackHistory.getString(APP_RETURN_DRAMA_ID, null),
            episodeIndex = playbackHistory.getInt(APP_RETURN_EPISODE_INDEX, -1),
            positionSeconds = playbackHistory.getInt(APP_RETURN_POSITION_SECONDS, -1),
            tasksScrollY = playbackHistory.getInt(APP_RETURN_TASKS_SCROLL_Y, 0).coerceAtLeast(0),
            savedAtMillis = playbackHistory.getLong(APP_RETURN_SAVED_AT_MILLIS, 0L),
        )
        return checkpoint.takeIf { it.isFresh(System.currentTimeMillis()) }.also {
            if (it == null) clearBackgroundReturnCheckpoint()
        }
    }

    private fun restoreBackgroundReturnSurface(checkpoint: AppReturnCheckpoint) {
        activeTab = MainTab.entries.firstOrNull { it.name == checkpoint.activeTabName } ?: MainTab.HOME
        playerReturnTab = MainTab.entries.firstOrNull { it.name == checkpoint.playerReturnTabName } ?: activeTab
        if (checkpoint.playerVisible) {
            restorePlayerAfterCatalog = true
            restoredDramaId = checkpoint.dramaId
            restoredEpisodeIndex = checkpoint.episodeIndex
            restoredPositionSeconds = checkpoint.positionSeconds
        }
    }

    private fun clearBackgroundReturnCheckpoint() {
        playbackHistory.edit()
            .remove(APP_RETURN_ACTIVE_TAB_NAME)
            .remove(APP_RETURN_PLAYER_RETURN_TAB_NAME)
            .remove(APP_RETURN_PLAYER_VISIBLE)
            .remove(APP_RETURN_DRAMA_ID)
            .remove(APP_RETURN_EPISODE_INDEX)
            .remove(APP_RETURN_POSITION_SECONDS)
            .remove(APP_RETURN_TASKS_SCROLL_Y)
            .remove(APP_RETURN_SAVED_AT_MILLIS)
            .apply()
    }

    internal fun persistNextEpisodeResume(completedIndex: Int) {
        val drama = selectedDrama ?: return
        if (sdkDiscoverPreviewActive) return
        val nextIndex = (completedIndex + 1).coerceAtMost(drama.episodes.lastIndex.coerceAtLeast(0))
        playbackHistory.edit()
            .putInt(resumePreferenceKey(drama.id, "episode"), nextIndex)
            .putInt(resumePreferenceKey(drama.id, "position"), 0)
            .putLong(resumePreferenceKey(drama.id, "last_watched_at"), System.currentTimeMillis())
            .apply()
        saveDramaLibrarySnapshot(drama)
    }

    internal fun releasePlayer() {
        persistPlaybackProgress()
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        progressHandler.removeCallbacks(progressTicker)
        playerView?.player = null
        playerView = null
        playerPauseOverlay = null
        playerTopChrome = null
        playerControlsPanel = null
        playerControlsRevealButton = null
        playerEpisodeCounterView = null
        playerEpisodePickerButton = null
        playerResolutionMode = null
        playerResolutionButton = null
        exoPlayer?.release()
        exoPlayer = null
    }

    internal fun anonymousInstallationId(): String {
        return getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE).getString(INSTALLATION_KEY, null)
            ?: UUID.randomUUID().toString().also {
                getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE).edit().putString(INSTALLATION_KEY, it).apply()
            }
    }

    internal fun pageCanvasDrawable(): GradientDrawable = GradientDrawable(
        GradientDrawable.Orientation.TL_BR,
        intArrayOf(COLOR_BACKGROUND, COLOR_BACKGROUND),
    )

    internal fun gradientDrawable(colors: IntArray, radiusDp: Int): GradientDrawable = GradientDrawable(
        GradientDrawable.Orientation.TL_BR,
        colors,
    ).apply { cornerRadius = dp(radiusDp).toFloat() }

    internal fun primaryActionDrawable(radiusDp: Int = 24): GradientDrawable =
        GradientDrawable(
            GradientDrawable.Orientation.LEFT_RIGHT,
            intArrayOf(COLOR_CORAL_START, COLOR_CORAL_END),
        ).apply {
            cornerRadius = dp(radiusDp).toFloat()
        }

    internal fun roundedDrawable(color: Int, radiusDp: Int): GradientDrawable = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = dp(radiusDp).toFloat()
        setColor(color)
    }

    internal fun topRoundedDrawable(color: Int, radiusDp: Int): GradientDrawable = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadii = floatArrayOf(
            dp(radiusDp).toFloat(), dp(radiusDp).toFloat(),
            dp(radiusDp).toFloat(), dp(radiusDp).toFloat(),
            0f, 0f, 0f, 0f
        )
        setColor(color)
    }

    internal fun posterFallbackDrawable(): GradientDrawable = GradientDrawable(
        GradientDrawable.Orientation.TL_BR,
        intArrayOf(COLOR_SURFACE, COLOR_CARD, COLOR_BACKGROUND)
    ).apply { cornerRadius = dp(10).toFloat() }

    internal fun showLanguageSettings() {
        val options = AppLanguage.options
        val selected = options.indexOfFirst { it.tag == AppLanguage.tag(this) }.coerceAtLeast(0)
        showBrandedOptionsDialog(t("language"), options.map { it.label }, selected) { which ->
            val languageTag = options[which].tag
            AppLanguage.save(this, languageTag)
            ShortDramaSdkManager.get(this).setContentLanguageForUi(languageTag)
            refreshSdkCatalogForContentLanguage(languageTag)
            renderActiveTab()
        }
    }

    internal fun t(key: String, vararg values: Any): String = AppLanguage.text(this, key, *values)
    internal fun toast(message: String) = runOnUiThread { Toast.makeText(this, message, Toast.LENGTH_SHORT).show() }
    internal fun logStatus(message: String) = android.util.Log.i(TAG, message)
    internal fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    companion object {
        fun intent(context: Context): Intent = Intent(context, DramaAppActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            putExtra(EXTRA_FRESH_LAUNCH, true)
        }

        private const val EXTRA_FRESH_LAUNCH = "com.dramaflow.app.extra.FRESH_LAUNCH"
    }
}
