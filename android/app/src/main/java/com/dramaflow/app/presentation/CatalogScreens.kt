package com.dramaflow.app.presentation

import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.app.AlertDialog
import android.app.Dialog
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.text.TextUtils
import android.util.TypedValue
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.animation.AccelerateDecelerateInterpolator
import android.view.animation.LinearInterpolator
import android.view.WindowManager
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.EditText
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
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.datasource.HttpDataSource
import androidx.media3.ui.PlayerView
import coil.load
import coil.imageLoader
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.dramaflow.app.BuildConfig
import com.dramaflow.app.R
import com.dramaflow.app.presentation.DramaAppActivity.MainTab
import com.dramaflow.app.i18n.AppLanguage
import com.dramaflow.app.content.ShortDramaSdkManager
import com.dramaflow.app.local.LocalDrama
import com.dramaflow.app.local.LocalEpisode
import java.util.Locale

/** 剧场: optional continue-watching rail + borderless 3:4 cinema poster grid. */
internal fun DramaAppActivity.createHomePage(): View = scrollPage { content ->
    val filtered = filteredCatalogItems()
    if (shortDramaSdk.playbackService().isRegionUnsupported) {
        content.addView(createRegionNoticeBanner(), matchParams(bottom = 14))
    }
    val recentWatched = recentWatchedDramas().take(6)
    if (recentWatched.isNotEmpty() && selectedCatalogCategoryId == null && selectedCatalogGenre == null) {
        content.addView(createSectionHeader(t("continue_watching"), ""), matchParams(bottom = 8))
        content.addView(createTheaterContinueWatchingRail(recentWatched), matchParams(bottom = 14))
    }
    if (catalogItems.isEmpty()) {
        content.addView(createCatalogLoadingSkeleton(), matchParams(bottom = 18))
        return@scrollPage
    }
    content.addView(createSectionHeader(t("all_dramas"), t("discover_subtitle")), matchParams(bottom = 10))
    addDramaGrid(content, filtered)
    if ((selectedCatalogCategoryId == null && catalogHasMorePages) || (selectedCatalogCategoryId != null && categoryHasMorePages)) {
        content.addView(createCatalogLoadMoreFooter(), matchParams(top = 2, bottom = 8))
    }
}.also { page ->
    val scrollPage = page as? ScrollView ?: return@also
    scrollPage.setOnScrollChangeListener { scroll, _, scrollY, _, _ ->
        val scrollContainer = scroll as? ScrollView ?: return@setOnScrollChangeListener
        val contentHeight = scrollContainer.getChildAt(0)?.height ?: return@setOnScrollChangeListener
        val hasMore = if (selectedCatalogCategoryId == null) catalogHasMorePages else categoryHasMorePages
        val loading = if (selectedCatalogCategoryId == null) catalogPageLoadInFlight else categoryPageLoadInFlight
        if (activeTab == MainTab.HOME && hasMore && !loading &&
            scrollY >= (contentHeight - scrollContainer.height - dp(240)).coerceAtLeast(0)
        ) loadNextCatalogPage(scrollY)
    }
}

internal fun DramaAppActivity.createCatalogLoadMoreFooter(): View = LinearLayout(this).apply {
    gravity = Gravity.CENTER
    setPadding(dp(12), dp(10), dp(12), dp(10))
    addView(WhiteLoadingRingView(this@createCatalogLoadMoreFooter), LinearLayout.LayoutParams(dp(20), dp(20)))
    addView(TextView(this@createCatalogLoadMoreFooter).apply {
        text = t("catalog_loading")
        textSize = 12f
        setTextColor(COLOR_TEXT_MUTED)
        setPadding(dp(8), 0, 0, 0)
    })
}

/** Avoids an empty home page while PSSDK finishes the first remote catalogue request. */
internal fun DramaAppActivity.createCatalogLoadingSkeleton(): View = LinearLayout(this).apply {
    orientation = LinearLayout.VERTICAL
    setPadding(dp(16), dp(20), dp(16), dp(22))
    background = roundedDrawable(COLOR_CARD, 20)
    addView(WhiteLoadingRingView(this@createCatalogLoadingSkeleton), LinearLayout.LayoutParams(dp(32), dp(32)).apply { gravity = Gravity.CENTER_HORIZONTAL })
    addView(TextView(this@createCatalogLoadingSkeleton).apply {
        text = t("catalog_loading")
        textSize = 17f
        typeface = Typeface.DEFAULT_BOLD
        gravity = Gravity.CENTER
        setTextColor(COLOR_TEXT_PRIMARY)
        setPadding(0, dp(12), 0, dp(5))
    })
    addView(TextView(this@createCatalogLoadingSkeleton).apply {
        text = t("catalog_loading_hint")
        textSize = 13f
        gravity = Gravity.CENTER
        setTextColor(COLOR_TEXT_MUTED)
    })
}

internal fun DramaAppActivity.createDiscoverPage(): View = scrollPage { content ->
        val recommended = recommendedCatalogItems()
        if (catalogItems.isEmpty()) {
            content.addView(createCatalogLoadingSkeleton(), matchParams(bottom = 18))
            return@scrollPage
        }
        if (shortDramaSdk.playbackService().isRegionUnsupported) {
            content.addView(createRegionNoticeBanner(), matchParams(bottom = 14))
            content.addView(createSectionHeader(t("recommended"), t("region_preview_badge")), matchParams(bottom = 10))
            addDramaGrid(content, recommended.ifEmpty { catalogItems })
            return@scrollPage
        }
        // PSSDK exposes a universal requestFeedList catalogue but no separately embeddable feed-player
        // Fragment. Enter the first recommended detail page as a lightweight, title-tappable preview:
        // its first episode starts immediately and the native vertical episode gestures remain intact.
        if (!discoverPreviewPresented) {
            primaryFeaturedDrama(recommended)?.let { previewDrama ->
                discoverPreviewPresented = true
                content.addView(createCatalogLoadingSkeleton(), matchParams(bottom = 18))
                root.post {
                    if (activeTab == MainTab.DISCOVER && !sdkPlayerShown && !isFinishing && !isDestroyed) {
                        showSdkDiscoverPreview(previewDrama)
                    }
                }
                return@scrollPage
            }
        }
        // Discover only exposes the PSSDK first-episode preview. Never fall back to the old poster grid.
        content.addView(createCatalogLoadingSkeleton(), matchParams(bottom = 18))
    }

internal fun DramaAppActivity.primaryFeaturedDrama(recommended: List<LocalDrama>): LocalDrama? = recommended.firstOrNull() ?: catalogItems.firstOrNull()

/** Placeholder tab for the white-label pure-drama build: clean Coming Soon card with CTA to Theater. */
internal fun DramaAppActivity.createRewardsComingSoonPage(): View = scrollPage { content ->
    content.gravity = Gravity.CENTER_HORIZONTAL
    val card = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        setPadding(dp(24), dp(36), dp(24), dp(30))
        background = rewardVisualSurface(0xFF1F232F.toInt(), COLOR_CARD, COLOR_CARD_STROKE, 24)
    }
    card.addView(FrameLayout(this).apply {
        background = roundedDrawable(COLOR_SURFACE, 38).apply {
            setStroke(dp(1), COLOR_CARD_STROKE)
        }
        addView(ImageView(this@createRewardsComingSoonPage).apply {
            setImageResource(R.drawable.ic_nav_rewards)
            imageTintList = ColorStateList.valueOf(COLOR_ACCENT)
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }, FrameLayout.LayoutParams(dp(36), dp(36), Gravity.CENTER))
    }, LinearLayout.LayoutParams(dp(76), dp(76)).apply { bottomMargin = dp(18) })
    card.addView(TextView(this).apply {
        text = t("rewards_coming_soon_badge")
        textSize = 11f
        typeface = Typeface.DEFAULT_BOLD
        letterSpacing = 0.08f
        setTextColor(COLOR_INK)
        background = primaryActionDrawable(12)
        setPadding(dp(12), dp(4), dp(12), dp(4))
    }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
        bottomMargin = dp(14)
    })
    card.addView(TextView(this).apply {
        text = t("rewards_coming_soon_title")
        textSize = 21f
        typeface = Typeface.DEFAULT_BOLD
        gravity = Gravity.CENTER
        setTextColor(COLOR_TEXT_PRIMARY)
    }, matchParams(bottom = 10))
    card.addView(TextView(this).apply {
        text = t("rewards_coming_soon_desc")
        textSize = 14f
        gravity = Gravity.CENTER
        setTextColor(COLOR_TEXT_MUTED)
        setLineSpacing(dp(4).toFloat(), 1f)
    }, matchParams(bottom = 26))
    card.addView(TextView(this).apply {
        text = t("rewards_coming_soon_cta")
        textSize = 15f
        typeface = Typeface.DEFAULT_BOLD
        gravity = Gravity.CENTER
        setTextColor(COLOR_INK)
        background = primaryActionDrawable(24)
        setPadding(dp(24), dp(12), dp(24), dp(12))
        isClickable = true
        isFocusable = true
        setOnClickListener {
            activeTab = MainTab.HOME
            renderActiveTab()
        }
    }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(48)))
    content.addView(card, matchParams(top = 36, bottom = 24))
}


internal fun DramaAppActivity.createProfilePage(): View = scrollPage { content ->
        content.addView(createProfileHero(), matchParams(bottom = 18))
        val watchedItems = recentWatchedDramas()
        content.addView(
            createProfileSectionHeader(
                title = t("continue_watching"),
                subtitle = t("home_subtitle"),
                showAll = watchedItems.size > 3,
                viewAllLabel = t("all_history"),
                onShowAll = { showProfileCollectionPage(showFavorites = false) },
            ),
            matchParams(bottom = 12),
        )
        if (watchedItems.isEmpty()) content.addView(createInlineNotice(t("watch_history_empty")), matchParams(bottom = 14))
        else {
            watchedItems.take(3).forEach { content.addView(createHistoryRow(it), matchParams(bottom = 10)) }
        }

        val favoriteItems = favoriteDramas()
        content.addView(
            createProfileSectionHeader(
                title = t("favorites"),
                subtitle = t("favorites_subtitle"),
                showAll = favoriteItems.size > 3,
                viewAllLabel = t("all_favorites"),
                onShowAll = { showProfileCollectionPage(showFavorites = true) },
            ),
            matchParams(top = 4, bottom = 12),
        )
        if (favoriteItems.isEmpty()) content.addView(createInlineNotice(t("favorites_empty")), matchParams(bottom = 14))
        else {
            favoriteItems.take(3).forEach { content.addView(createFavoriteRow(it), matchParams(bottom = 10)) }
        }

        content.addView(createSectionHeader(t("other_settings"), ""), matchParams(top = 4, bottom = 10))
        content.addView(createSettingsRow(t("settings"), t("privacy_terms"), "›") { showSettingsCenter() }, matchParams(bottom = 8))
        content.addView(createSettingsRow(t("language"), AppLanguage.label(this), "›") { showLanguageSettings() }, matchParams(bottom = 8))
        content.addView(createSettingsRow(t("view_supported_regions"), "41", "›") { showSupportedRegionsDialog() }, matchParams(bottom = 16))
    }

/** Recent viewing and favorites remain concise on the profile landing page, with a full secondary list on demand. */
internal fun DramaAppActivity.recentWatchedDramas(): List<LocalDrama> = savedDramaLibraryItems()
    .filter { playbackHistory.contains(resumePreferenceKey(it.id, "episode")) }
    .sortedByDescending { playbackHistory.getLong(resumePreferenceKey(it.id, "last_watched_at"), 0L) }

internal fun DramaAppActivity.favoriteDramas(): List<LocalDrama> = savedDramaLibraryItems()
    .filter { favorites.getBoolean("favorite_${it.id}", false) }
    .sortedByDescending { playbackHistory.getLong(resumePreferenceKey(it.id, "last_watched_at"), 0L) }

/** Keeps “View all” aligned with the section it expands rather than creating a fourth history row. */
internal fun DramaAppActivity.createProfileSectionHeader(
    title: String,
    subtitle: String,
    showAll: Boolean,
    viewAllLabel: String,
    onShowAll: () -> Unit,
): View = LinearLayout(this).apply {
    gravity = Gravity.CENTER_VERTICAL
    addView(LinearLayout(this@createProfileSectionHeader).apply {
        orientation = LinearLayout.VERTICAL
        addView(TextView(this@createProfileSectionHeader).apply {
            text = title
            textSize = 21f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(COLOR_TEXT_PRIMARY)
        })
        if (subtitle.isNotBlank()) addView(TextView(this@createProfileSectionHeader).apply {
            text = subtitle
            textSize = 13f
            setTextColor(COLOR_TEXT_MUTED)
            setPadding(0, dp(4), 0, 0)
        })
    }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
    if (showAll) addView(TextView(this@createProfileSectionHeader).apply {
        text = "$viewAllLabel ›"
        textSize = 13f
        typeface = Typeface.DEFAULT_BOLD
        gravity = Gravity.CENTER
        setTextColor(Color.WHITE)
        setPadding(dp(10), dp(8), 0, dp(8))
        isClickable = true
        setOnClickListener { onShowAll() }
    }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(42)))
}

internal fun DramaAppActivity.createProfileViewAllRow(title: String, onClick: () -> Unit): View = TextView(this).apply {
    text = "${t("view_all")} $title  ›"
    textSize = 14f
    typeface = Typeface.DEFAULT_BOLD
    gravity = Gravity.CENTER
    setTextColor(Color.WHITE)
    background = roundedDrawable(COLOR_SURFACE, 15)
    isClickable = true
    setOnClickListener { onClick() }
}

/** Full-screen secondary list with the clean header and bottom navigation retained. */
internal fun DramaAppActivity.showProfileCollectionPage(showFavorites: Boolean) {
    profileCollectionPageShown = true
    profileCollectionShowsFavorites = showFavorites
    activeTab = MainTab.PROFILE
    configureCatalogWindow()
    val title = if (showFavorites) t("favorites") else t("watch_history")
    val items = if (showFavorites) favoriteDramas() else recentWatchedDramas()
    val content = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(16), dp(RocketBrowseHeaderLayoutPolicy.scrollTopDp(hasCategories = false)), dp(16), dp(96))
        val toolbar = LinearLayout(this@showProfileCollectionPage).apply { gravity = Gravity.CENTER_VERTICAL }
        toolbar.addView(ImageView(this@showProfileCollectionPage).apply {
            setImageResource(R.drawable.ic_arrow_back)
            imageTintList = ColorStateList.valueOf(COLOR_TEXT_PRIMARY)
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            contentDescription = t("back")
            isClickable = true
            setOnClickListener {
                profileCollectionPageShown = false
                profileCollectionShowsFavorites = false
                renderActiveTab()
            }
        }, LinearLayout.LayoutParams(dp(40), dp(40)))
        toolbar.addView(TextView(this@showProfileCollectionPage).apply {
            text = title
            textSize = 24f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(COLOR_TEXT_PRIMARY)
            setPadding(dp(5), 0, 0, 0)
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        addView(toolbar, matchParams(bottom = 14))
        if (items.isEmpty()) addView(createInlineNotice(if (showFavorites) t("favorites_empty") else t("watch_history_empty")))
        else items.forEach { drama ->
            addView(
                if (showFavorites) createFavoriteRow(drama) else createHistoryRow(drama),
                matchParams(bottom = 10),
            )
        }
    }
    val page = ScrollView(this).apply {
        isFillViewport = true
        background = pageCanvasDrawable()
        addView(content, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    }
    catalogPage = page
    root.removeAllViews()
    root.addView(page, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
    root.addView(createPureDramaHeader(includeSearch = false), FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(RocketBrowseHeaderLayoutPolicy.HEADER_HEIGHT_DP), Gravity.TOP))
    root.addView(createBottomNavigation(), FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(BOTTOM_NAV_HEIGHT_DP), Gravity.BOTTOM))
}

internal fun DramaAppActivity.createProfileHero(): View = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(16), dp(16), dp(16), dp(14))
        background = rewardVisualSurface(0xFF1F232F.toInt(), COLOR_CARD, COLOR_CARD_STROKE, 20)
        val topRow = LinearLayout(this@createProfileHero).apply { gravity = Gravity.CENTER_VERTICAL }
        topRow.addView(FrameLayout(this@createProfileHero).apply {
            background = roundedDrawable(COLOR_SURFACE, 29).apply { setStroke(dp(1), COLOR_CARD_STROKE) }
            addView(ImageView(this@createProfileHero).apply {
                setImageResource(R.drawable.ic_rocket_brand)
                scaleType = ImageView.ScaleType.CENTER_INSIDE
                setPadding(dp(10), dp(10), dp(10), dp(10))
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            }, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        }, LinearLayout.LayoutParams(dp(58), dp(58)))
        val shortUid = anonymousInstallationId().take(8).uppercase(Locale.ROOT)
        topRow.addView(LinearLayout(this@createProfileHero).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), 0, 0, 0)
            addView(TextView(this@createProfileHero).apply {
                text = t("brand_name")
                textSize = 20f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(COLOR_TEXT_PRIMARY)
            })
            addView(TextView(this@createProfileHero).apply {
                text = "ID: $shortUid · ${t("profile_subtitle")}"
                textSize = 11f
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                setTextColor(COLOR_TEXT_MUTED)
                setPadding(0, dp(3), 0, 0)
            })
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        addView(topRow, matchParams(bottom = 14))

        // Quick stats row: watched count and favorites count
        val statsRow = LinearLayout(this@createProfileHero).apply { orientation = LinearLayout.HORIZONTAL }
        val stats = listOf(
            Triple(t("watch_history"), recentWatchedDramas().size.toString()) { showProfileCollectionPage(showFavorites = false) },
            Triple(t("favorites"), favoriteDramas().size.toString()) { showProfileCollectionPage(showFavorites = true) },
        )
        stats.forEachIndexed { idx, (label, value, action) ->
            statsRow.addView(LinearLayout(this@createProfileHero).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(dp(10), dp(10), dp(10), dp(10))
                background = roundedDrawable(COLOR_SURFACE, 14).apply { setStroke(dp(1), COLOR_CARD_STROKE) }
                isClickable = true
                isFocusable = true
                setOnClickListener { action() }
                addView(TextView(this@createProfileHero).apply {
                    text = value
                    typeface = Typeface.DEFAULT_BOLD
                    gravity = Gravity.CENTER
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                    includeFontPadding = false
                    setTextColor(if (idx == 0) COLOR_ACCENT else COLOR_TEXT_PRIMARY)
                    setAutoSizeTextTypeUniformWithConfiguration(13, 18, 1, TypedValue.COMPLEX_UNIT_SP)
                }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(24)))
                addView(TextView(this@createProfileHero).apply {
                    text = label
                    textSize = 11f
                    gravity = Gravity.CENTER
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                    setTextColor(COLOR_TEXT_MUTED)
                    setPadding(0, dp(3), 0, 0)
                }, matchParams())
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                if (idx > 0) marginStart = dp(10)
            })
        }
        addView(statsRow, matchParams())
    }

internal fun DramaAppActivity.scrollPage(build: (LinearLayout) -> Unit): View {
        val topInset = when (activeTab) {
            MainTab.HOME -> RocketBrowseHeaderLayoutPolicy.scrollTopDp(hasCategories = true)
            else -> RocketBrowseHeaderLayoutPolicy.scrollTopDp(hasCategories = false)
        }
        val bottomInset = 92
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(topInset), dp(16), dp(bottomInset))
        }
        build(content)
        return ScrollView(this).apply {
            isFillViewport = true
            background = pageCanvasDrawable()
            addView(content, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }
    }

internal fun DramaAppActivity.matchParams(top: Int = 0, bottom: Int = 0): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(top)
            bottomMargin = dp(bottom)
        }

internal fun DramaAppActivity.createPageTitle(title: String, subtitle: String): View = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        addView(TextView(this@createPageTitle).apply {
            text = title
            textSize = 26f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(COLOR_TEXT_PRIMARY)
        })
        addView(TextView(this@createPageTitle).apply {
            text = subtitle
            textSize = 13f
            setTextColor(COLOR_TEXT_MUTED)
            setPadding(0, dp(4), 0, 0)
        })
    }

internal fun DramaAppActivity.createBalanceMissionCard(): View = createInlineNotice(t("ledger_note"))

internal fun DramaAppActivity.createCategoryTabs(): View = android.widget.HorizontalScrollView(this).apply {
        isHorizontalScrollBarEnabled = false
        val row = LinearLayout(this@createCategoryTabs).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val allLabel = t("home_for_you")
        data class Tab(val label: String, val category: ShortDramaSdkManager.Category?, val fallbackGenre: String? = null)
        val tabs = buildList {
            add(Tab(allLabel, null))
            if (sdkCatalogCategories.isNotEmpty()) sdkCatalogCategories.take(MAX_CATALOG_GENRES).forEach { add(Tab(providerCategoryLabel(it.name), it)) }
            else catalogGenreGroups().forEachIndexed { index, (name, dramas) ->
                add(Tab(providerCategoryLabel(name), ShortDramaSdkManager.Category(-(index + 1L), name, dramas.size), name))
            }
        }
        tabs.forEachIndexed { index, tab ->
            val selected = if (tab.category == null) {
                selectedCatalogCategoryId == null && selectedCatalogGenre == null
            } else if (tab.category.id < 0) {
                selectedCatalogCategoryId == null && tab.fallbackGenre != null && tab.fallbackGenre == selectedCatalogGenre
            } else {
                tab.category.id == selectedCatalogCategoryId
            }
            row.addView(TextView(this@createCategoryTabs).apply {
                text = tab.label
                gravity = Gravity.CENTER
                setTextColor(if (selected) COLOR_INK else COLOR_TEXT_MUTED)
                typeface = if (selected) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                background = if (selected) roundedDrawable(COLOR_TEXT_PRIMARY, 18) else roundedDrawable(COLOR_CARD, 18).apply {
                    setStroke(dp(1), COLOR_CARD_STROKE)
                }
                setPadding(dp(14), dp(6), dp(14), dp(6))
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                maxWidth = dp((resources.configuration.screenWidthDp * 0.55f).toInt().coerceIn(96, 220))
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    setAutoSizeTextTypeUniformWithConfiguration(10, 13, 1, TypedValue.COMPLEX_UNIT_SP)
                } else {
                    textSize = (13f / resources.configuration.fontScale.coerceAtLeast(1f)).coerceAtLeast(10f)
                }
                isSelected = selected
                isClickable = true
                isFocusable = true
                contentDescription = tab.label
                setOnClickListener {
                    if (tab.category == null) selectSdkCatalogCategory(null)
                    else if (tab.category.id < 0) { selectedCatalogCategoryId = null; selectedCatalogGenre = tab.fallbackGenre ?: tab.category.name; renderActiveTab() }
                    else selectSdkCatalogCategory(tab.category)
                }
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(34)).apply {
                if (index > 0) marginStart = dp(8)
            })
        }
        addView(row, ViewGroup.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(48)))
    }

/**
 * PSSDK category IDs are used for requests, but its category-name field is often returned in
 * Chinese regardless of the app locale. Localise the common provider taxonomy at the host UI
 * boundary while preserving the original category name/ID for filtering and analytics.
 */
internal fun DramaAppActivity.providerCategoryLabel(rawName: String): String {
    val name = rawName.trim().lowercase(Locale.ROOT)
        .replace("短剧", "").replace("剧", "")
        .replace("短劇", "").replace("劇", "")
    fun has(vararg terms: String) = terms.any(name::contains)
    return when {
        has("男频", "男頻", "男生", "male-focused", "male focused", "male audience", "male-oriented", "male oriented") -> t("category_male_audience")
        has("女频", "女頻", "女生", "female-focused", "female focused", "female audience", "female-oriented", "female oriented") -> t("category_female_audience")
        has("甜宠", "甜寵", "甜蜜", "宠爱", "寵愛", "sweet romance", "sweet love", "romance doce", "romantis manis") -> t("category_sweet_romance")
        has("古言", "古代言情", "historical romance", "ancient romance", "romance historique", "romansa klasik") -> t("category_ancient_romance")
        has("古装", "古裝", "古风", "古風", "宫斗", "宮鬥", "宅斗", "宅鬥", "costume", "period", "histor", "época", "epoca", "koloseum") -> t("category_costume")
        has("军事", "軍事", "军旅", "軍旅", "军事战争", "military", "warfare", "army", "militer") -> t("category_military")
        has("穿越", "重生", "time travel", "reincarnation", "rebirth", "viagem no tempo", "viaje en el tiempo", "voyage dans", "lintas waktu") -> t("category_time_travel")
        has("闪婚", "閃婚", "先婚", "quick marriage", "flash marriage", "casamento rápido", "matrimonio rápido", "mariage éclair", "nikah kilat") -> t("category_quick_marriage")
        has("萌宝", "萌寶", "萌娃", "亲子", "親子", "cute kids", "kids", "children", "crianças", "niños", "enfants", "anak") -> t("category_cute_kids")
        has("总裁", "總裁", "霸总", "霸總", "霸道", "ceo", "pdg", "diretor") -> t("category_ceo_romance")
        has("豪门", "豪門", "名门", "名門", "tycoon", "elite", "billionaire", "konglomerat") -> t("category_tycoon")
        has("战神", "戰神", "热血", "熱血", "heroic", "war god", "action", "herói", "heroico", "pahlawan") -> t("category_heroic")
        has("逆袭", "逆襲", "逆转", "逆轉", "成长", "成長", "comeback", "turnaround", "virada", "remontada", "revanche", "bangkit") -> t("category_comeback")
        has("复仇", "復仇", "revenge", "vengeance", "vingança", "venganza", "balas dendam") -> t("category_revenge")
        has("虐恋", "虐戀", "虐心", "angst", "tragic", "dramático", "intenso", "tragique") -> t("category_angst_romance")
        has("悬疑", "懸疑", "惊悚", "驚悚", "灵异", "靈異", "推理", "mystery", "suspense", "thriller", "crime", "mistério", "misterio", "mystère", "misteri") -> t("category_mystery")
        has("家庭", "family", "família", "familia", "famille", "keluarga") -> t("category_family")
        has("校园", "校園", "school", "campus", "escola", "escolar", "école", "sekolah") -> t("category_school")
        has("奇幻", "玄幻", "仙侠", "仙俠", "fantasy", "fantasia", "fantasía", "fantastique", "fantasi") -> t("category_fantasy")
        has("都市", "现代", "現代", "现实", "現實", "现言", "現言", "urban", "modern", "urbano", "urbain", "moderna") -> t("category_urban")
        has("言情", "愛情", "爱情", "恋爱", "戀愛", "婚恋", "婚戀", "情感", "romantic", "romance", "romansa", "romantis", "love") -> t("category_romance")
        // Unknown provider categories must remain distinct. A generic localised “Drama” label
        // creates several indistinguishable tabs and is worse than retaining the provider label.
        else -> rawName
    }
}

    /** 分类、推荐与排序均读取统一内容模型；未来 PSSDK 接通后仅替换 catalogItems 的数据来源。 */
internal fun DramaAppActivity.catalogGenreGroups(): List<Pair<String, List<LocalDrama>>> = catalogItems
        .flatMap { drama -> drama.genres.mapNotNull { genre -> genre.trim().takeIf(String::isNotBlank)?.let { it to drama } } }
        .groupBy({ it.first }, { it.second })
        .map { (genre, dramas) -> genre to dramas.distinctBy { it.id } }
        .sortedByDescending { it.second.size }
        .take(MAX_CATALOG_GENRES)

internal fun DramaAppActivity.filteredCatalogItems(): List<LocalDrama> {
        if (selectedCatalogCategoryId != null) return categoryCatalogItems
        val genre = selectedCatalogGenre ?: return catalogItems
        return catalogItems.filter { drama -> drama.genres.any { it.equals(genre, ignoreCase = true) } }
}

internal fun DramaAppActivity.hasCatalogPreferenceSignals(): Boolean = savedDramaLibraryItems().any { drama ->
        favorites.getBoolean("favorite_${drama.id}", false) || playbackHistory.contains(resumePreferenceKey(drama.id, "episode"))
    }

internal fun DramaAppActivity.recommendedCatalogItems(): List<LocalDrama> {
        val preferredGenres = savedDramaLibraryItems()
            .filter { drama -> favorites.getBoolean("favorite_${drama.id}", false) || playbackHistory.contains(resumePreferenceKey(drama.id, "episode")) }
            .flatMap { it.genres }
            .map { it.trim().lowercase(Locale.ROOT) }
            .filter { it.isNotBlank() }
            .toSet()
        return catalogItems.sortedBy { drama ->
            when {
                favorites.getBoolean("favorite_${drama.id}", false) -> 0
                playbackHistory.contains(resumePreferenceKey(drama.id, "episode")) -> 1
                drama.genres.any { it.trim().lowercase(Locale.ROOT) in preferredGenres } -> 2
                else -> 3
            }
        }
    }

internal fun DramaAppActivity.createHeroBanner(drama: LocalDrama): View = createRocketHomeCarousel(listOf(drama))

internal fun DramaAppActivity.createSearchPrompt(): View = LinearLayout(this).apply {
        gravity = Gravity.CENTER_VERTICAL; setPadding(dp(15), dp(12), dp(15), dp(12)); background = roundedDrawable(COLOR_CARD, 26); elevation = dp(2).toFloat(); isClickable = true
        setOnClickListener { showSearchPage() }
        addView(ImageView(this@createSearchPrompt).apply { setImageResource(R.drawable.ic_search); imageTintList = ColorStateList.valueOf(COLOR_TEXT_MUTED); scaleType = ImageView.ScaleType.CENTER_INSIDE }, LinearLayout.LayoutParams(dp(23), dp(23)))
        addView(TextView(this@createSearchPrompt).apply { text = t("search_hint"); textSize = 14f; setTextColor(COLOR_TEXT_MUTED); setPadding(dp(10), 0, 0, 0) })
    }

internal fun DramaAppActivity.showSearchPage() {
        if (sdkDiscoverPreviewActive) {
            releasePlayer()
            dismissSdkDramaPlayerIfShown()
            discoverPreviewPresented = false
        }
        playerShown = false
        val content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(RocketBrowseHeaderLayoutPolicy.scrollTopDp(hasCategories = false)), dp(16), dp(36)) }
        val titleRow = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        titleRow.addView(ImageView(this@showSearchPage).apply { setImageResource(R.drawable.ic_arrow_back); imageTintList = ColorStateList.valueOf(COLOR_TEXT_PRIMARY); scaleType = ImageView.ScaleType.CENTER_INSIDE; contentDescription = t("back"); isClickable = true; setOnClickListener { renderActiveTab() } }, LinearLayout.LayoutParams(dp(40), dp(40)))
        titleRow.addView(TextView(this@showSearchPage).apply { text = t("search"); textSize = 24f; typeface = Typeface.DEFAULT_BOLD; setTextColor(COLOR_TEXT_PRIMARY); setPadding(dp(5), 0, 0, 0) })
        content.addView(titleRow, matchParams(bottom = 12))
        val results = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val input = EditText(this).apply {
            hint = t("search_hint"); textSize = 15f; setSingleLine(true); setTextColor(COLOR_TEXT_PRIMARY); setHintTextColor(COLOR_TEXT_MUTED)
            setCompoundDrawablesWithIntrinsicBounds(R.drawable.ic_search, 0, 0, 0); compoundDrawablePadding = dp(10)
            background = roundedDrawable(COLOR_CARD, 26); setPadding(dp(15), dp(7), dp(15), dp(7))
        }
        val scroll = ScrollView(this).apply { background = pageCanvasDrawable(); addView(content) }
        var queryGeneration = 0
        var activeQuery = ""
        var sdkPage = 1
        var sdkHasMore = false
        var sdkLoading = false
        var pendingInput: Runnable? = null
        val sdkResults = mutableListOf<ShortDramaSdkManager.DramaCard>()

        fun render(query: String, includeProvider: Boolean = true) {
            results.removeAllViews()
            val normalized = query.trim()
            val local = if (normalized.isBlank()) catalogItems else catalogItems.filter { drama ->
                listOf(drama.title, drama.desc).plus(drama.genres).any { it.contains(normalized, ignoreCase = true) }
            }
            if (local.isEmpty() && sdkResults.isEmpty() && !sdkLoading) results.addView(createInlineNotice(t("search_empty")), matchParams(top = 16))
            else local.forEach { drama -> results.addView(createDiscoverDramaCard(drama), matchParams(top = 10)) }
            if (sdkResults.isNotEmpty()) {
                results.addView(createSectionHeader(t("sdk_search_results"), t("sdk_search_loaded", sdkResults.size)), matchParams(top = 18, bottom = 4))
                sdkResults.forEach { card -> results.addView(createSdkSearchDramaCard(card), matchParams(top = 10)) }
            }
            if (includeProvider && sdkLoading) results.addView(createInlineNotice(t("catalog_loading")), matchParams(top = 14))
            else if (includeProvider && sdkHasMore) results.addView(createInlineNotice(t("load_more")), matchParams(top = 14))
        }

        fun requestProviderPage(reset: Boolean) {
            val query = activeQuery
            if (query.isBlank() || sdkLoading) return
            if (!reset && !sdkHasMore) return
            if (reset) { sdkPage = 1; sdkHasMore = false; sdkResults.clear() }
            sdkLoading = true
            render(query)
            val generation = queryGeneration
            ShortDramaSdkManager.get(this).searchPage(query, sdkPage, onSuccess = { page -> runOnUiThread {
                if (generation != queryGeneration || query != activeQuery) return@runOnUiThread
                sdkResults += page.cards.filter { it.title.isNotBlank() }
                val unique = sdkResults.distinctBy { it.id }
                sdkResults.clear(); sdkResults.addAll(unique)
                sdkHasMore = page.hasMore && page.cards.isNotEmpty()
                sdkPage += 1
                sdkLoading = false
                render(query)
            } }, onFailure = { message -> runOnUiThread {
                if (generation != queryGeneration || query != activeQuery) return@runOnUiThread
                sdkLoading = false
                sdkHasMore = false
                logStatus("PSSDK search unavailable: $message")
                render(query)
            } })
        }
        fun onQueryChanged(raw: String) {
            pendingInput?.let(root::removeCallbacks)
            pendingInput = Runnable {
                activeQuery = raw.trim()
                queryGeneration += 1
                sdkResults.clear(); sdkPage = 1; sdkHasMore = false; sdkLoading = false
                render(activeQuery, includeProvider = false)
                if (activeQuery.isNotBlank()) requestProviderPage(reset = true)
            }.also { root.postDelayed(it, 260L) }
        }
        input.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = onQueryChanged(s?.toString().orEmpty())
            override fun afterTextChanged(s: Editable?) = Unit
        })
        scroll.setOnScrollChangeListener { view, _, y, _, _ ->
            val scrollView = view as? ScrollView ?: return@setOnScrollChangeListener
            val childHeight = scrollView.getChildAt(0)?.height ?: return@setOnScrollChangeListener
            if (sdkHasMore && !sdkLoading && y >= (childHeight - scrollView.height - dp(200)).coerceAtLeast(0)) requestProviderPage(reset = false)
        }
        content.addView(input, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(54)))
        content.addView(results, matchParams(top = 6))
        render("")
        root.removeAllViews()
        root.addView(scroll, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        root.addView(createPureDramaHeader(includeSearch = false), FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(RocketBrowseHeaderLayoutPolicy.HEADER_HEIGHT_DP), Gravity.TOP))
    }

internal fun DramaAppActivity.createSdkSearchDramaCard(card: ShortDramaSdkManager.DramaCard): View = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL; setPadding(dp(10), dp(10), dp(12), dp(10)); background = roundedDrawable(COLOR_CARD, 18); isClickable = true
        setOnClickListener {
            showSdkDramaPlayer(card)
        }
        addView(ImageView(this@createSdkSearchDramaCard).apply { scaleType = ImageView.ScaleType.CENTER_CROP; background = posterFallbackDrawable(); load(card.coverUrl) { placeholder(posterFallbackDrawable()); error(posterFallbackDrawable()) } }, LinearLayout.LayoutParams(dp(92), dp(122)))
        addView(LinearLayout(this@createSdkSearchDramaCard).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(12), dp(6), 0, dp(4))
            addView(TextView(this@createSdkSearchDramaCard).apply { text = card.title; textSize = 17f; typeface = Typeface.DEFAULT_BOLD; setTextColor(COLOR_TEXT_PRIMARY); maxLines = 2 })
            addView(TextView(this@createSdkSearchDramaCard).apply { text = t("episodes_count", card.totalEpisodes.coerceAtLeast(1)); textSize = 13f; setTextColor(COLOR_TEXT_MUTED); setPadding(0, dp(8), 0, 0) })
            addView(TextView(this@createSdkSearchDramaCard).apply { text = t("watch_now"); textSize = 13f; typeface = Typeface.DEFAULT_BOLD; setTextColor(COLOR_ACCENT); setPadding(0, dp(18), 0, 0) })
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))
    }

internal fun DramaAppActivity.showSdkDramaPlayer(card: ShortDramaSdkManager.DramaCard) {
        val catalogDrama = sdkCatalogDrama(card)
        if (shortDramaSdk.playbackService().isRegionUnsupported) {
            showRegionDramaPreviewDialog(catalogDrama)
            return
        }
        shortDramaSdk.checkPlaybackService { status -> runOnUiThread {
            if (isFinishing || isDestroyed) return@runOnUiThread
            if (!status.supported) {
                logStatus("PSSDK 播放服务不可用：${status.reason}")
                if (status.isRegionUnsupported) {
                    if (!playerShown) renderActiveTab()
                    showRegionDramaPreviewDialog(catalogDrama)
                } else {
                    showBrandedChoiceDialog(
                        title = t("sdk_playback_unavailable_title"),
                        message = t("sdk_service_unavailable_message"),
                        primaryLabel = t("retry"),
                        onPrimary = { showSdkDramaPlayer(card) },
                        secondaryLabel = t("back"),
                        onSecondary = ::renderActiveTab,
                    )
                }
                return@runOnUiThread
            }
            val catalogId = sdkCatalogId(card.id)
            sdkDramaCardsByCatalogId[catalogId] = card
            showSdkDramaPlayer(catalogDrama, card, startIndex = 0, playbackServiceVerified = true)
        } }
    }

internal fun DramaAppActivity.createHorizontalDramaShelf(items: List<LocalDrama>): View = android.widget.HorizontalScrollView(this).apply {
        isHorizontalScrollBarEnabled = false
        val row = LinearLayout(this@createHorizontalDramaShelf).apply { orientation = LinearLayout.HORIZONTAL }
        items.forEachIndexed { index, drama ->
            row.addView(createCompactDramaCard(drama), LinearLayout.LayoutParams(dp(132), ViewGroup.LayoutParams.WRAP_CONTENT).apply { if (index > 0) marginStart = dp(10) })
        }
        addView(row)
    }

internal fun DramaAppActivity.createTheaterContinueWatchingRail(items: List<LocalDrama>): View = android.widget.HorizontalScrollView(this).apply {
    isHorizontalScrollBarEnabled = false
    val row = LinearLayout(this@createTheaterContinueWatchingRail).apply { orientation = LinearLayout.HORIZONTAL }
    items.forEachIndexed { index, drama ->
        val resumeEp = savedResumeEpisodeIndex(drama)
        val resumeSec = savedResumePositionSeconds(drama)
        val total = drama.total.coerceAtLeast(1)
        val pct = (((resumeEp + 1).toFloat() / total) * 100f).toInt().coerceIn(4, 100)
        val card = LinearLayout(this@createTheaterContinueWatchingRail).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(8), dp(10), dp(8))
            background = roundedDrawable(COLOR_CARD, 14).apply { setStroke(dp(1), COLOR_CARD_STROKE) }
            isClickable = true
            isFocusable = true
            setOnClickListener { showPlayer(drama, resumeEp, resumeSec) }
            addView(ImageView(this@createTheaterContinueWatchingRail).apply {
                scaleType = ImageView.ScaleType.CENTER_CROP
                background = roundedDrawable(COLOR_SURFACE, 8)
                clipToOutline = true
                load(drama.coverImage) { crossfade(true); placeholder(posterFallbackDrawable()); error(posterFallbackDrawable()) }
            }, LinearLayout.LayoutParams(dp(44), dp(58)))
            addView(LinearLayout(this@createTheaterContinueWatchingRail).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(10), 0, 0, 0)
                addView(TextView(this@createTheaterContinueWatchingRail).apply {
                    text = drama.title.ifBlank { t("drama_fallback") }
                    textSize = 13f
                    typeface = Typeface.DEFAULT_BOLD
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                    setTextColor(COLOR_TEXT_PRIMARY)
                })
                addView(TextView(this@createTheaterContinueWatchingRail).apply {
                    text = "Ep.${resumeEp + 1} / $total"
                    textSize = 11f
                    setTextColor(COLOR_GOLD)
                    setPadding(0, dp(3), 0, dp(5))
                })
                addView(createVisualProgressBar(pct, 100, COLOR_CORAL_START, COLOR_CORAL_END, 4), matchParams())
            }, LinearLayout.LayoutParams(dp(126), ViewGroup.LayoutParams.WRAP_CONTENT))
        }
        row.addView(card, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            if (index > 0) marginStart = dp(10)
        })
    }
    addView(row)
}

internal fun DramaAppActivity.addDramaGrid(parent: LinearLayout, dramas: List<LocalDrama>) {
        var globalIndex = 0
        dramas.chunked(2).forEach { rowItems ->
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            rowItems.forEachIndexed { index, drama ->
                val rank = if (selectedCatalogCategoryId == null && selectedCatalogGenre == null && globalIndex < 3) globalIndex + 1 else -1
                globalIndex += 1
                row.addView(createDramaCard(drama, rank), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (index == 0) marginEnd = dp(6) else marginStart = dp(6)
                })
            }
            if (rowItems.size == 1) row.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f).apply { marginStart = dp(6) })
            parent.addView(row, matchParams(bottom = 16))
        }
    }

internal fun DramaAppActivity.createCompactDramaCard(drama: LocalDrama): View = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        isClickable = true
        setOnClickListener {
            showPlayer(drama, 0)
        }
        val poster = FrameLayout(this@createCompactDramaCard).apply {
            clipToOutline = true
            background = roundedDrawable(COLOR_INK, 17)
            addView(ImageView(this@createCompactDramaCard).apply {
                scaleType = ImageView.ScaleType.CENTER_CROP
                background = posterFallbackDrawable()
                load(drama.coverImage) { crossfade(true); placeholder(posterFallbackDrawable()); error(posterFallbackDrawable()) }
            }, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            addView(View(this@createCompactDramaCard).apply {
                background = GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP, intArrayOf(0xB015171C.toInt(), Color.TRANSPARENT))
            }, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            addView(createPill(t("episodes_count", drama.total.coerceAtLeast(1)), COLOR_HOME_EPISODE_GOLD, COLOR_INK), FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM or Gravity.START).apply { leftMargin = dp(8); bottomMargin = dp(8) })
        }
        addView(poster, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(184)))
        addView(TextView(this@createCompactDramaCard).apply {
            text = drama.title.ifBlank { t("drama_fallback") }
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(COLOR_TEXT_PRIMARY)
            setPadding(dp(2), dp(8), dp(2), 0)
        })
    }

internal fun DramaAppActivity.createDiscoverDramaCard(drama: LocalDrama): View = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        setPadding(dp(10), dp(10), dp(12), dp(10))
        background = roundedDrawable(COLOR_CARD, 18)
        isClickable = true
        setOnClickListener { showPlayer(drama, 0) }
        addView(ImageView(this@createDiscoverDramaCard).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            background = posterFallbackDrawable()
            load(drama.coverImage) { placeholder(posterFallbackDrawable()); error(posterFallbackDrawable()) }
        }, LinearLayout.LayoutParams(dp(92), dp(122)))
        addView(LinearLayout(this@createDiscoverDramaCard).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(6), 0, dp(4))
            addView(TextView(this@createDiscoverDramaCard).apply { text = drama.title; textSize = 17f; typeface = Typeface.DEFAULT_BOLD; setTextColor(COLOR_TEXT_PRIMARY); maxLines = 2 })
            addView(TextView(this@createDiscoverDramaCard).apply { text = "${t("episodes_count", drama.total.coerceAtLeast(1))} · ${t("portrait_drama")}"; textSize = 13f; setTextColor(COLOR_TEXT_MUTED); setPadding(0, dp(8), 0, 0) })
            addView(TextView(this@createDiscoverDramaCard).apply { text = "${t("continue_watching")} ›"; textSize = 13f; typeface = Typeface.DEFAULT_BOLD; setTextColor(COLOR_ACCENT); setPadding(0, dp(18), 0, 0) })
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))
    }

internal fun DramaAppActivity.createFavoriteRow(drama: LocalDrama): View = LinearLayout(this).apply {
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(10), dp(10), dp(12), dp(10))
        background = roundedDrawable(COLOR_CARD, 16)
        isClickable = true
        setOnClickListener { showPlayer(drama, savedResumeEpisodeIndex(drama), savedResumePositionSeconds(drama)) }
        addView(ImageView(this@createFavoriteRow).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            background = posterFallbackDrawable()
            load(drama.coverImage) { placeholder(posterFallbackDrawable()); error(posterFallbackDrawable()) }
        }, LinearLayout.LayoutParams(dp(48), dp(64)))
        addView(LinearLayout(this@createFavoriteRow).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(3), dp(8), 0)
            addView(TextView(this@createFavoriteRow).apply {
                text = drama.title.ifBlank { t("drama_fallback") }
                textSize = 15f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(COLOR_TEXT_PRIMARY)
                maxLines = 1
            })
            addView(TextView(this@createFavoriteRow).apply {
                text = t("episodes_count", drama.total.coerceAtLeast(1))
                textSize = 12f
                setTextColor(COLOR_TEXT_MUTED)
                setPadding(0, dp(5), 0, 0)
            })
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        addView(TextView(this@createFavoriteRow).apply {
            text = "♥"
            textSize = 20f
            gravity = Gravity.CENTER
            setTextColor(COLOR_CORAL)
            contentDescription = t("favorites")
        }, LinearLayout.LayoutParams(dp(32), dp(48)))
    }

internal fun DramaAppActivity.createHistoryRow(drama: LocalDrama): View = LinearLayout(this).apply {
        val resumeEpisode = savedResumeEpisodeIndex(drama)
        val resumeSecond = savedResumePositionSeconds(drama)
        val open = { showPlayer(drama, resumeEpisode, resumeSecond) }
        val totalEpisodes = drama.total.coerceAtLeast(1)
        val episodeDuration = drama.episodes.getOrNull(resumeEpisode)?.durationSeconds?.takeIf { it > 0 }
        val episodeFraction = if (episodeDuration != null) {
            (resumeSecond.toFloat() / episodeDuration).coerceIn(0f, 1f)
        } else 0f
        val progressLabel = t("episode_progress", resumeEpisode + 1, totalEpisodes, " · ${formatPlaybackTime(resumeSecond)}")
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        minimumHeight = dp(84)
        setPadding(dp(10), dp(10), dp(10), dp(10))
        background = roundedDrawable(COLOR_CARD, 16)
        isClickable = true
        isFocusable = true
        setOnClickListener { open() }
        addView(ImageView(this@createHistoryRow).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            background = roundedDrawable(COLOR_BACKGROUND, 8)
            clipToOutline = true
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            load(drama.coverImage) { placeholder(posterFallbackDrawable()); error(posterFallbackDrawable()) }
        }, LinearLayout.LayoutParams(dp(48), dp(64)))
        addView(LinearLayout(this@createHistoryRow).apply {
            orientation = LinearLayout.VERTICAL
            addView(TextView(this@createHistoryRow).apply {
                text = drama.title.ifBlank { t("drama_fallback") }
                textSize = 15f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(COLOR_TEXT_PRIMARY)
                maxLines = 2
                ellipsize = TextUtils.TruncateAt.END
            })
            addView(TextView(this@createHistoryRow).apply {
                text = progressLabel
                textSize = 12f
                setTextColor(COLOR_TEXT_MUTED)
                maxLines = 2
                ellipsize = TextUtils.TruncateAt.END
                setPadding(0, dp(4), 0, 0)
            })
            addView(ProgressBar(this@createHistoryRow, null, android.R.attr.progressBarStyleHorizontal).apply {
                max = 1000
                progress = (((resumeEpisode + episodeFraction) / totalEpisodes) * max).toInt().coerceIn(0, max)
                isIndeterminate = false
                progressTintList = ColorStateList.valueOf(COLOR_ACCENT)
                progressBackgroundTintList = ColorStateList.valueOf(0xFF42464F.toInt())
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(5)).apply {
                topMargin = dp(7)
            })
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
            marginStart = dp(10)
            marginEnd = dp(8)
        })
        addView(ImageView(this@createHistoryRow).apply {
            setImageResource(R.drawable.ic_rocket_play)
            imageTintList = ColorStateList.valueOf(COLOR_TEXT_PRIMARY)
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            setPadding(dp(13), dp(13), dp(13), dp(13))
            background = roundedDrawable(Color.TRANSPARENT, 24).apply {
                setStroke(dp(1), COLOR_TEXT_MUTED)
            }
            contentDescription = "${t("continue_label")}: ${drama.title.ifBlank { t("drama_fallback") }}"
            isClickable = true
            isFocusable = true
            setOnClickListener { open() }
        }, LinearLayout.LayoutParams(dp(48), dp(48)))
    }

internal fun DramaAppActivity.createSettingsRow(title: String, subtitle: String, trailing: String, action: () -> Unit): View = LinearLayout(this).apply {
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(16), dp(14), dp(16), dp(14))
        background = roundedDrawable(COLOR_CARD, 16)
        isClickable = true
        setOnClickListener { action() }
        addView(LinearLayout(this@createSettingsRow).apply {
            orientation = LinearLayout.VERTICAL
            addView(TextView(this@createSettingsRow).apply { text = title; textSize = 15f; typeface = Typeface.DEFAULT_BOLD; setTextColor(COLOR_TEXT_PRIMARY) })
            addView(TextView(this@createSettingsRow).apply { text = subtitle; textSize = 12f; setTextColor(COLOR_TEXT_MUTED); setPadding(0, dp(4), 0, 0) })
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        if (trailing == "›") {
            addView(ImageView(this@createSettingsRow).apply { setImageResource(R.drawable.ic_chevron_right); imageTintList = ColorStateList.valueOf(COLOR_TEXT_MUTED); scaleType = ImageView.ScaleType.CENTER_INSIDE }, LinearLayout.LayoutParams(dp(22), dp(22)))
        } else {
            addView(TextView(this@createSettingsRow).apply { text = trailing; textSize = 14f; setTextColor(COLOR_TEXT_MUTED) })
        }
    }

/** A release-facing settings surface: legal policies, version and anonymous support identifier. */
internal fun DramaAppActivity.showSettingsCenter() {
    val details = "${t("app_version")} ${BuildConfig.VERSION_NAME}\n${t("user_uid")}: ${anonymousInstallationId()}"
    showBrandedChoiceDialog(
        title = t("settings"),
        message = details,
        primaryLabel = t("privacy_terms"),
        onPrimary = { showPrivacyPolicyPage() },
        secondaryLabel = t("terms_of_use"),
        onSecondary = { showTermsOfUsePage() },
    )
}

internal fun DramaAppActivity.showPrivacyPolicyPage() =
    showLegalDocumentPage(t("privacy_terms"), "https://www.joyelleasia.com/noveldrama/privacy-policy.html")

internal fun DramaAppActivity.showTermsOfUsePage() =
    showLegalDocumentPage(t("terms_of_use"), "https://www.joyelleasia.com/noveldrama/terms-of-use.html")

/** Shows a remotely maintained legal document inside the app without leaving the current session. */
internal fun DramaAppActivity.showLegalDocumentPage(title: String, documentUrl: String) {
    val dialog = Dialog(this)
    val page = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setBackgroundColor(COLOR_BACKGROUND)
    }
    val toolbar = LinearLayout(this).apply {
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(16), dp(10), dp(10), dp(10))
        setBackgroundColor(COLOR_CARD)
    }
    toolbar.addView(TextView(this).apply {
        text = title
        textSize = 19f
        typeface = Typeface.DEFAULT_BOLD
        setTextColor(COLOR_TEXT_PRIMARY)
    }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
    toolbar.addView(TextView(this).apply {
        text = t("open_in_browser")
        textSize = 12f
        typeface = Typeface.DEFAULT_BOLD
        gravity = Gravity.CENTER
        setTextColor(COLOR_SUNSET)
        setPadding(dp(8), 0, dp(8), 0)
        isClickable = true
        setOnClickListener {
            val browserIntent = Intent(Intent.ACTION_VIEW, Uri.parse(documentUrl))
            if (browserIntent.resolveActivity(packageManager) != null) {
                dialog.dismiss()
                startActivity(browserIntent)
            } else {
                toast(t("browser_unavailable"))
            }
        }
    }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(48)))
    toolbar.addView(TextView(this).apply {
        text = "×"
        textSize = 28f
        gravity = Gravity.CENTER
        setTextColor(COLOR_TEXT_PRIMARY)
        setPadding(dp(12), 0, dp(8), 0)
        isClickable = true
        setOnClickListener { dialog.dismiss() }
    }, LinearLayout.LayoutParams(dp(52), dp(48)))
    page.addView(toolbar, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(64)))
    page.addView(WebView(this).apply {
        webViewClient = WebViewClient()
        settings.javaScriptEnabled = false
        settings.domStorageEnabled = false
        settings.builtInZoomControls = false
        settings.displayZoomControls = false
        loadUrl(documentUrl)
    }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
    dialog.setContentView(page)
    dialog.setCanceledOnTouchOutside(true)
    dialog.show()
    dialog.window?.apply {
        setBackgroundDrawable(android.graphics.drawable.ColorDrawable(Color.TRANSPARENT))
        setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
    }
}


internal fun DramaAppActivity.createDramaCard(drama: LocalDrama, topRank: Int = -1): View = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        isClickable = true
        isFocusable = true
        setOnClickListener { showPlayer(drama, 0) }
        val poster = FrameLayout(this@createDramaCard).apply {
            clipToOutline = true
            background = roundedDrawable(COLOR_CARD, 14)
            addView(ImageView(this@createDramaCard).apply {
                scaleType = ImageView.ScaleType.CENTER_CROP
                background = posterFallbackDrawable()
                contentDescription = drama.title
                load(drama.coverImage) { crossfade(true); placeholder(posterFallbackDrawable()); error(posterFallbackDrawable()) }
            }, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            addView(View(this@createDramaCard).apply {
                background = GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP, intArrayOf(0xCC0D0F14.toInt(), 0x330D0F14, Color.TRANSPARENT))
            }, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            if (topRank in 1..3) {
                addView(TextView(this@createDramaCard).apply {
                    text = "TOP $topRank"
                    textSize = 10f
                    typeface = Typeface.DEFAULT_BOLD
                    setTextColor(Color.WHITE)
                    setPadding(dp(8), dp(3), dp(8), dp(3))
                    background = GradientDrawable(
                        GradientDrawable.Orientation.LEFT_RIGHT,
                        intArrayOf(COLOR_CORAL, COLOR_GOLD_END),
                    ).apply { cornerRadius = dp(8).toFloat() }
                }, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.START).apply {
                    leftMargin = dp(8); topMargin = dp(8)
                })
            }
            addView(TextView(this@createDramaCard).apply {
                text = t("episodes_count", drama.total.coerceAtLeast(1))
                textSize = 10f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(Color.WHITE)
                setPadding(dp(8), dp(3), dp(8), dp(3))
                background = roundedDrawable(0xB30D0F14.toInt(), 8)
            }, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM or Gravity.START).apply {
                leftMargin = dp(8); bottomMargin = dp(8)
            })
        }
        addView(poster, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(212)))
        addView(TextView(this@createDramaCard).apply {
            text = drama.title.ifBlank { t("drama_fallback") }
            textSize = 14f
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(COLOR_TEXT_PRIMARY)
            setPadding(dp(2), dp(8), dp(2), 0)
        })
        val genreSubtitle = drama.genres.map { providerCategoryLabel(it) }.filter { it.isNotBlank() }.distinct().take(2).joinToString(" · ")
        if (genreSubtitle.isNotBlank()) {
            addView(TextView(this@createDramaCard).apply {
                text = genreSubtitle
                textSize = 11f
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                setTextColor(COLOR_TEXT_MUTED)
                setPadding(dp(2), dp(2), dp(2), 0)
            })
        }
    }

internal fun DramaAppActivity.createPill(
    text: String,
    color: Int,
    textColor: Int = Color.WHITE,
): TextView = TextView(this).apply {
        this.text = text
        textSize = 11f
        typeface = Typeface.DEFAULT_BOLD
        setTextColor(textColor)
        gravity = Gravity.CENTER
        setPadding(dp(8), dp(4), dp(8), dp(4))
        background = roundedDrawable(color, 12)
    }
