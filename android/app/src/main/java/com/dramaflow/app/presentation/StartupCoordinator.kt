package com.dramaflow.app.presentation

import coil.imageLoader
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.dramaflow.app.content.ShortDramaSdkManager
import com.dramaflow.app.local.LocalDrama

internal fun DramaAppActivity.beginStartupExperience() {
    if (startupContentInitializationStarted) return
    startupCatalogFinished = false
    startupCatalogFailure = null
    startupPosterPreloadFinished = false
    startupMinimumVisualFinished = false
    startupContentHandoffFinished = false
    startupPosterPreloadPercent = 0
    shortDramaRetryAttempt = 0
    shortDramaRetryScheduled = false
    shortDramaRetryGeneration += 1
    pendingShortDramaDiagnostic = null
    shownShortDramaDiagnostic = null
    shortDramaDiagnosticDialogShowing = false
    shortDramaDiagnosticNotBeforeElapsedMillis = 0L
    shortDramaDiagnosticDialog = null
    renderStartupLoading()
    updateStartupProgress(0, t("startup_preparing"))
    root.postDelayed({
        startupMinimumVisualFinished = true
        completeStartupWhenReady()
    }, MINIMUM_STARTUP_VISUAL_MS)
    root.postDelayed({
        startupContentHandoffFinished = true
        completeStartupWhenReady()
    }, STARTUP_CONTENT_HANDOFF_GRACE_MS)
    preloadCatalog()
}

/** Uses persisted metadata when the cold-start discovery page does not contain the saved title. */
internal fun DramaAppActivity.restorePendingPlayerAfterCatalogIfPossible(): Boolean {
    val restoredId = restoredDramaId ?: return false
    val drama = findRestorableDrama(restoredId) ?: return false
    restorePlayerAfterCatalog = false
    logStatus("后台返回：恢复播放器 $restoredId #${restoredEpisodeIndex + 1}")
    restoringBackgroundReturn = false
    showPlayer(drama, restoredEpisodeIndex, restoredPositionSeconds)
    return true
}

internal fun DramaAppActivity.preloadCatalog() {
    preloadShortDramaSdkCatalog()
}

private fun DramaAppActivity.preloadShortDramaSdkCatalog() {
    shortDramaSdk.initializeIfEnabled { initialization -> runOnUiThread {
        if (initialization != ShortDramaSdkManager.Initialization.Ready) {
            startupCatalogFinished = true
            startupPosterPreloadFinished = true
            val retryAllowed = initialization is ShortDramaSdkManager.Initialization.Failed
            startupCatalogFailure = when (initialization) {
                is ShortDramaSdkManager.Initialization.InvalidConfiguration -> initialization.message
                is ShortDramaSdkManager.Initialization.Failed -> initialization.message
                ShortDramaSdkManager.Initialization.Disabled -> "Short-drama SDK is disabled in this build"
                ShortDramaSdkManager.Initialization.Ready -> error("unreachable")
            }
            if (startupContentInitializationStarted) renderActiveTab() else completeStartupWhenReady()
            queueShortDramaCatalogDiagnostic(startupCatalogFailure.orEmpty())
            if (retryAllowed) scheduleShortDramaCatalogRetry(startupCatalogFailure.orEmpty())
            return@runOnUiThread
        }
        shortDramaSdk.loadDiscovery(
            onSuccess = { discovery -> runOnUiThread {
                val cards = (discovery.popular + discovery.latest)
                    .distinctBy { it.id }
                    .filter { it.title.isNotBlank() }
                startupCatalogFinished = true
                startupContentHandoffFinished = true
                if (cards.isEmpty()) {
                    startupCatalogFailure = t("catalog_empty")
                    startupPosterPreloadFinished = true
                    if (restorePendingPlayerAfterCatalogIfPossible()) {
                        return@runOnUiThread
                    }
                    if (startupContentInitializationStarted) renderActiveTab() else completeStartupWhenReady()
                    queueShortDramaCatalogDiagnostic(startupCatalogFailure.orEmpty())
                    scheduleShortDramaCatalogRetry(startupCatalogFailure.orEmpty())
                    return@runOnUiThread
                }
                shortDramaRetryAttempt = 0
                shortDramaRetryScheduled = false
                clearShortDramaCatalogDiagnostic()
                sdkDramaCardsByCatalogId.clear()
                cards.forEach { card -> sdkDramaCardsByCatalogId[sdkCatalogId(card.id)] = card }
                catalogItems = cards.map(::sdkCatalogDrama)
                catalogNextPage = 2
                catalogHasMorePages = discovery.hasMore
                catalogPageLoadInFlight = false
                refreshSdkCategories()
                updateStartupProgress(50, t("startup_content_ready"))
                if (restorePendingPlayerAfterCatalogIfPossible()) return@runOnUiThread
                if (startupContentInitializationStarted) renderActiveTab()
                preloadCatalogCovers(
                    items = catalogItems,
                    onProgress = { percent ->
                        startupPosterPreloadPercent = percent
                        updateStartupProgress(computeStartupProgress(), t("startup_content_ready"))
                    },
                    onFinished = {
                        startupPosterPreloadFinished = true
                        startupPosterPreloadPercent = 100
                        if (startupContentInitializationStarted) renderActiveTab() else completeStartupWhenReady()
                    },
                    onTimedOut = {
                        startupCatalogFailure = t("startup_resources_timeout")
                        startupPosterPreloadFinished = true
                        if (startupContentInitializationStarted) renderActiveTab() else completeStartupWhenReady()
                    },
                )
            } },
            onFailure = { message -> runOnUiThread {
                startupCatalogFinished = true
                startupContentHandoffFinished = true
                startupPosterPreloadFinished = true
                startupCatalogFailure = t("catalog_load_failed", message)
                if (restorePendingPlayerAfterCatalogIfPossible()) {
                    return@runOnUiThread
                }
                if (startupContentInitializationStarted) renderActiveTab() else completeStartupWhenReady()
                queueShortDramaCatalogDiagnostic(message)
                scheduleShortDramaCatalogRetry(message)
            } },
        )
    } }
}

/** Delays transient provider failures so a late PSSDK success does not interrupt the first experience. */
internal fun DramaAppActivity.queueShortDramaCatalogDiagnostic(message: String) {
    if (message.isBlank()) return
    pendingShortDramaDiagnostic = message.take(MAX_SHORT_DRAMA_DIAGNOSTIC_LENGTH)
    shortDramaDiagnosticNotBeforeElapsedMillis = android.os.SystemClock.elapsedRealtime() + SHORT_DRAMA_DIAGNOSTIC_GRACE_MS
    root.postDelayed(::showPendingShortDramaCatalogDiagnostic, SHORT_DRAMA_DIAGNOSTIC_GRACE_MS)
}

internal fun DramaAppActivity.showPendingShortDramaCatalogDiagnostic() {
    val message = pendingShortDramaDiagnostic ?: return
    if (catalogItems.isNotEmpty() || isFinishing || isDestroyed) return
    val remainingGrace = shortDramaDiagnosticNotBeforeElapsedMillis - android.os.SystemClock.elapsedRealtime()
    if (remainingGrace > 0L) {
        root.postDelayed(::showPendingShortDramaCatalogDiagnostic, remainingGrace)
        return
    }
    if (shortDramaDiagnosticDialogShowing || shownShortDramaDiagnostic == message) return
    shortDramaDiagnosticDialogShowing = true
    logStatus("Catalog diagnostic detail: $message")
    val dialog = showBrandedChoiceDialog(
        title = t("short_drama_diagnostic_title"),
        message = t("short_drama_region_or_network_message"),
        primaryLabel = t("retry"),
        onPrimary = {
            shownShortDramaDiagnostic = message
            pendingShortDramaDiagnostic = null
            shortDramaDiagnosticDialogShowing = false
            shortDramaRetryGeneration += 1
            shortDramaRetryScheduled = false
            shortDramaRetryAttempt = 0
            preloadShortDramaSdkCatalog()
        },
        secondaryLabel = t("close"),
        onSecondary = {
            shownShortDramaDiagnostic = message
            pendingShortDramaDiagnostic = null
            shortDramaDiagnosticDialogShowing = false
        },
    )
    shortDramaDiagnosticDialog = dialog
    dialog.setOnDismissListener {
        if (shortDramaDiagnosticDialog === dialog) {
            shortDramaDiagnosticDialog = null
            shortDramaDiagnosticDialogShowing = false
        }
    }
}

internal fun DramaAppActivity.clearShortDramaCatalogDiagnostic() {
    pendingShortDramaDiagnostic = null
    shownShortDramaDiagnostic = null
    shortDramaDiagnosticNotBeforeElapsedMillis = 0L
    shortDramaDiagnosticDialog?.dismiss()
    shortDramaDiagnosticDialog = null
    shortDramaDiagnosticDialogShowing = false
}

private fun DramaAppActivity.scheduleShortDramaCatalogRetry(reason: String) {
    if (catalogItems.isNotEmpty() || shortDramaRetryScheduled || shortDramaRetryAttempt >= MAX_SHORT_DRAMA_RETRY_ATTEMPTS || isFinishing || isDestroyed) return
    shortDramaRetryScheduled = true
    val nextAttempt = shortDramaRetryAttempt + 1
    val delayMillis = SHORT_DRAMA_RETRY_DELAYS_MS[shortDramaRetryAttempt]
    val generation = shortDramaRetryGeneration
    logStatus("短剧目录加载未完成，${delayMillis / 1_000} 秒后进行第 $nextAttempt 次后台重试：$reason")
    root.postDelayed({
        if (generation != shortDramaRetryGeneration) return@postDelayed
        shortDramaRetryScheduled = false
        if (!isFinishing && !isDestroyed && catalogItems.isEmpty()) {
            shortDramaRetryAttempt = nextAttempt
            preloadShortDramaSdkCatalog()
        }
    }, delayMillis)
}

internal fun DramaAppActivity.preloadCatalogCovers(
    items: List<LocalDrama>,
    onProgress: (Int) -> Unit,
    onFinished: () -> Unit,
    onTimedOut: () -> Unit,
) {
    val urls = items.asSequence().map { it.coverImage.trim() }.filter { it.isNotBlank() }.distinct().take(12).toList()
    if (urls.isEmpty()) { onProgress(100); onFinished(); return }
    var remaining = urls.size
    var complete = false
    lateinit var timeout: Runnable
    fun requestSettled() {
        if (complete) return
        remaining -= 1
        val settled = urls.size - remaining
        onProgress(settled * 100 / urls.size)
        if (remaining == 0) {
            complete = true
            root.removeCallbacks(timeout)
            onFinished()
        }
    }
    timeout = Runnable {
        if (!complete) {
            complete = true
            onTimedOut()
        }
    }
    root.postDelayed(timeout, 12_000L)
    urls.forEach { url ->
        imageLoader.enqueue(
            ImageRequest.Builder(applicationContext)
                .data(url)
                .memoryCachePolicy(CachePolicy.ENABLED)
                .diskCachePolicy(CachePolicy.ENABLED)
                .networkCachePolicy(CachePolicy.ENABLED)
                .listener(
                    onSuccess = { _, _ -> root.post(::requestSettled) },
                    onError = { _, _ -> root.post(::requestSettled) },
                )
                .build(),
        )
    }
}

internal fun DramaAppActivity.computeStartupProgress(): Int {
    val catalogWeight = if (startupCatalogFinished) 50 else 0
    val posterWeight = startupPosterPreloadPercent * 50 / 100
    return (catalogWeight + posterWeight).coerceIn(0, 100)
}

internal fun DramaAppActivity.completeStartupWhenReady() {
    if (startupContentInitializationStarted || !startupMinimumVisualFinished || !startupContentHandoffFinished || isFinishing || isDestroyed) return
    startupContentInitializationStarted = true
    updateStartupProgress(100, t("startup_ready"))
    if (restorePendingPlayerAfterCatalogIfPossible()) return
    if (restorePlayerAfterCatalog) return
    renderActiveTab()
    restoringBackgroundReturn = false
}

private const val MAX_SHORT_DRAMA_RETRY_ATTEMPTS = 3
private const val MINIMUM_STARTUP_VISUAL_MS = 1_200L
private const val STARTUP_CONTENT_HANDOFF_GRACE_MS = 4_000L
private val SHORT_DRAMA_RETRY_DELAYS_MS = longArrayOf(3_000L, 6_000L, 12_000L)
private const val MAX_SHORT_DRAMA_DIAGNOSTIC_LENGTH = 1_000
private const val SHORT_DRAMA_DIAGNOSTIC_GRACE_MS = 8_000L
