package com.dramaflow.app.presentation

import android.animation.ObjectAnimator
import android.app.AlertDialog
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.dramaflow.app.R
import com.dramaflow.app.i18n.AppLanguage
import com.dramaflow.app.rewards.RewardsApiClient
import java.util.Locale
import java.util.UUID
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/** The wheel itself is visible and tappable; entering the page never launches an ad. */
internal fun DramaAppActivity.createLuckyWheelCard(snapshot: RewardsApiClient.Snapshot): View = LinearLayout(this).apply {
    orientation = LinearLayout.VERTICAL
    setPadding(dp(16), dp(16), dp(16), dp(14))
    background = rocketRewardCardDrawable(20)
    val header = LinearLayout(this@createLuckyWheelCard).apply {
        gravity = Gravity.CENTER_VERTICAL
        addView(createRocketRewardsCardHeader(t("wheel_title"), R.drawable.ic_extra_reward_chest_3d, tintColor = null), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        if (snapshot.luckyWheel.spinsAvailable > 0) {
            addView(TextView(this@createLuckyWheelCard).apply {
                text = "×${snapshot.luckyWheel.spinsAvailable}"
                textSize = 12f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(COLOR_GOLD_DARK_INK)
                setPadding(dp(9), dp(3), dp(9), dp(3))
                background = rewardActionDrawable(10)
            })
        }
    }
    addView(header, matchParams())
    val labels = snapshot.luckyWheel.prizes.map { formatCurrencyAmount(snapshot.wallet, it.rewardCash, null, false) }
    val preview = LuckyWheelView(this@createLuckyWheelCard, labels, showLabels = false).apply {
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
        contentDescription = t("wheel_preview_action")
        isClickable = true
        isFocusable = true
        setOnClickListener { showLuckyWheelDialog() }
    }
    val narrow = resources.configuration.screenWidthDp < 380 || resources.configuration.fontScale > 1.2f
    val featureRow = LinearLayout(this@createLuckyWheelCard).apply {
        orientation = if (narrow) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
    }
    val diameter = dp(min(RewardVisualPalette.wheelDiameterDp(resources.configuration.screenWidthDp.toFloat(), true), 136))
    featureRow.addView(preview, LinearLayout.LayoutParams(diameter, diameter).apply {
        gravity = Gravity.CENTER_HORIZONTAL
    })
    val copy = LinearLayout(this@createLuckyWheelCard).apply {
        orientation = LinearLayout.VERTICAL
        addView(TextView(this@createLuckyWheelCard).apply {
            text = t("wheel_available", snapshot.luckyWheel.spinsAvailable)
            textSize = 17f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(COLOR_TEXT_PRIMARY)
        }, matchParams())
        val largest = snapshot.luckyWheel.prizes.maxByOrNull { it.rewardCash.toBigDecimalOrNull() ?: java.math.BigDecimal.ZERO }
        if (largest != null) addView(TextView(this@createLuckyWheelCard).apply {
            text = t("wheel_preview_reward", formatCurrencyAmount(snapshot.wallet, largest.rewardCash, null, false))
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(COLOR_GOLD)
            setPadding(0, dp(6), 0, dp(6))
        }, matchParams())
        addView(TextView(this@createLuckyWheelCard).apply {
            text = luckyWheelProgressCopy(snapshot.luckyWheel)
            textSize = 12f
            setTextColor(COLOR_TEXT_MUTED)
            setLineSpacing(dp(2).toFloat(), 1f)
        }, matchParams())
    }
    featureRow.addView(copy, if (narrow) matchParams(top = 8) else
        LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(14) })
    addView(featureRow, matchParams(top = 10, bottom = 10))
    val canSpin = snapshot.luckyWheel.spinsAvailable > 0
    val cta = if (canSpin) {
        createRocketRewardsAction(t("wheel_watch_ad_spin")) {
            // startAd is opt-in from the explicit watch-ad CTA, never from page render or wheel artwork.
            showLuckyWheelDialog(startAd = rewardsSnapshot?.luckyWheel?.spinsAvailable?.let { it > 0 } == true)
        }
    } else {
        createRewardVisualLink(t("wheel_open")) {
            showLuckyWheelDialog(startAd = false)
        }
    }
    addView(cta, matchParams(top = 2))
}

private fun DramaAppActivity.luckyWheelProgressCopy(wheel: RewardsApiClient.LuckyWheel): String = when {
    wheel.spinsUsed >= wheel.dailyLimit -> t("wheel_daily_done")
    wheel.requiresCheckin -> t("wheel_checkin_hint")
    wheel.spinsAvailable > 0 -> t("wheel_ad_hint")
    else -> t("wheel_watch_hint", wheel.episodesToNextSpin)
}

/** Only a confirmed server result chooses the landing sector and updates the wallet. */
internal fun DramaAppActivity.showLuckyWheelDialog(startAd: Boolean = false) {
    val snapshot = rewardsSnapshot ?: return
    val initialWheel = snapshot.luckyWheel
    if (!initialWheel.enabled) { toast(t("wheel_unavailable")); return }
    if (luckyWheelRequestInFlight) { toast(t("wheel_processing")); return }
    recordUiAction("LUCKY_WHEEL_OPENED")
    val dialog = AlertDialog.Builder(this).create()
    val card = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(18), dp(18), dp(18), dp(14))
        background = rewardVisualSurface(0xFF1D202B.toInt(), COLOR_BACKGROUND, COLOR_CARD_STROKE, 24)
    }
    fun bodyText(value: String, size: Float = 12f, primary: Boolean = false): TextView = TextView(this).apply {
        text = value
        textSize = size
        setTextColor(if (primary) COLOR_TEXT_PRIMARY else COLOR_TEXT_MUTED)
        setPadding(0, dp(5), 0, dp(5))
    }
    card.addView(bodyText(t("wheel_title"), 22f, true).apply {
        typeface = Typeface.DEFAULT_BOLD
        gravity = Gravity.CENTER
    }, matchParams())
    val status = bodyText(t("wheel_available", initialWheel.spinsAvailable), 14f, true).apply {
        gravity = Gravity.CENTER
        setTextColor(COLOR_GOLD)
    }
    card.addView(status, matchParams())
    val labels = initialWheel.prizes.map { formatCurrencyAmount(snapshot.wallet, it.rewardCash, null, false) }
    val wheelView = LuckyWheelView(this, labels)
    val wheelHost = FrameLayout(this).apply {
        addView(wheelView, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        addView(TextView(this@showLuckyWheelDialog).apply {
            text = "▼"
            textSize = 26f
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            includeFontPadding = false
            setTextColor(COLOR_CORAL)
            setShadowLayer(dp(3).toFloat(), 0f, dp(1).toFloat(), Color.BLACK)
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(32), Gravity.TOP))
    }
    val wheelSize = min(dp(248), (resources.displayMetrics.widthPixels * .86f).toInt() - dp(36)).coerceAtLeast(dp(80))
    card.addView(wheelHost, LinearLayout.LayoutParams(wheelSize, wheelSize).apply {
        gravity = Gravity.CENTER_HORIZONTAL
        topMargin = dp(4)
        bottomMargin = dp(6)
    })
    val receipt = bodyText(luckyWheelProgressCopy(initialWheel), 13f, true).apply {
        gravity = Gravity.CENTER
        accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
    }
    card.addView(receipt, matchParams())
    val pendingStore = getSharedPreferences("noveldrama_lucky_wheel", Context.MODE_PRIVATE)
    // Old free-spin UUIDs may already be complete; do not show an ad for their historical receipt.
    val pendingKey = "pending_rewarded:${anonymousInstallationId()}"
    var processing = false
    var animator: ObjectAnimator? = null
    val spinButton = createRocketRewardsAction(t("wheel_watch_ad_spin")) { }
    fun hasVerifiedCheckpoint(referenceId: String?): Boolean = referenceId != null &&
        readPendingRewardedSettlement()?.let {
            it.userId == anonymousInstallationId() && it.placementId == "rv_lucky_wheel_spin" &&
                it.targetId == referenceId && it.stage == RewardedSettlementStage.VERIFIED
        } == true
    fun updateSpinButton() {
        val latest = rewardsSnapshot?.luckyWheel ?: initialWheel
        val referenceId = pendingStore.getString(pendingKey, null)
        val authorized = referenceId?.let { readLuckyWheelAdAuthorization(it) } != null
        spinButton.text = when {
            processing -> t("wheel_processing")
            authorized || hasVerifiedCheckpoint(referenceId) -> t("wheel_retry")
            latest.spinsAvailable > 0 -> t("wheel_watch_ad_spin")
            latest.requiresCheckin -> t("journey_checkin_action")
            else -> t("task_go_watch")
        }
        spinButton.isEnabled = !processing
        spinButton.alpha = if (processing) .6f else 1f
    }
    fun releaseBusy(message: String) {
        luckyWheelRequestInFlight = false
        processing = false
        if (dialog.isShowing) {
            receipt.text = message
            updateSpinButton()
        }
    }
    fun settleSpin(referenceId: String, adEventId: String) {
        processing = true
        luckyWheelRequestInFlight = true
        updateSpinButton()
        receipt.text = t("wheel_processing")
        recordUiAction("LUCKY_WHEEL_SPIN_REQUESTED", mapOf("retry" to true))
        rewardsApi.spinLuckyWheel(anonymousInstallationId(), referenceId, adEventId, onSuccess = { result -> runOnUiThread {
            luckyWheelRequestInFlight = false
            pendingStore.edit().remove(pendingKey)
                .remove("authorized:${anonymousInstallationId()}:$referenceId").commit()
            if (isFinishing || isDestroyed) return@runOnUiThread
            applyRewardsSnapshot(result.snapshot)
            recordUiAction("LUCKY_WHEEL_SPIN_CONFIRMED", mapOf("prize_index" to result.prizeIndex, "duplicate" to result.duplicate))
            val reward = if (result.snapshot.wallet.cashMode) {
                formatCurrencyAmount(result.snapshot.wallet, result.cashAdded, null, false)
            } else t("wheel_gems", result.gemsAdded)
            if (!dialog.isShowing) { processing = false; toast(t("wheel_result", reward)); return@runOnUiThread }
            status.text = t("wheel_available", result.snapshot.luckyWheel.spinsAvailable)
            val targetIndex = initialWheel.prizes.indexOfFirst { it.index == result.prizeIndex }
            if (targetIndex >= 0 && targetIndex < labels.size) {
                val target = LuckyWheelGeometry.targetRotation(wheelView.rotation, targetIndex, labels.size)
                animator = ObjectAnimator.ofFloat(wheelView, View.ROTATION, wheelView.rotation, target).apply {
                    duration = 1800L
                    interpolator = DecelerateInterpolator(2f)
                    addListener(object : android.animation.AnimatorListenerAdapter() {
                        override fun onAnimationEnd(animation: android.animation.Animator) {
                            if (!dialog.isShowing) return
                            processing = false
                            receipt.text = t("wheel_result", reward)
                            wheelView.contentDescription = receipt.text
                            updateSpinButton()
                        }
                    })
                    start()
                }
            } else {
                releaseBusy(t("wheel_result", reward))
            }
        } }, onFailure = { _ -> runOnUiThread {
            recordUiAction("LUCKY_WHEEL_SPIN_UNCONFIRMED")
            releaseBusy(t("wheel_retry_hint"))
        } })
    }
    spinButton.setOnClickListener {
        if (processing || luckyWheelRequestInFlight) return@setOnClickListener
        val latest = rewardsSnapshot?.luckyWheel ?: initialWheel
        val pendingId = pendingStore.getString(pendingKey, null)
        val authorization = pendingId?.let { readLuckyWheelAdAuthorization(it) }
        if (authorization == null && !hasVerifiedCheckpoint(pendingId) && latest.spinsAvailable <= 0) {
            dialog.dismiss()
            if (latest.requiresCheckin) {
                openRewardJourney("wheel_checkin")
                completeDailyCheckin(suppressStartupPrompt = true)
            } else {
                activeTab = DramaAppActivity.MainTab.HOME
                showCatalog()
            }
            return@setOnClickListener
        }
        val referenceId = pendingId ?: UUID.randomUUID().toString().also {
            // Reserve BEFORE the ad: prepared is not rewarded, and a restart retains this target.
            if (!pendingStore.edit().putString(pendingKey, it).commit()) {
                toast(t("wheel_unavailable")); return@setOnClickListener
            }
        }
        processing = true
        luckyWheelRequestInFlight = true
        updateSpinButton()
        if (authorization != null) {
            settleSpin(referenceId, authorization)
        } else {
            receipt.text = if (hasVerifiedCheckpoint(referenceId)) t("wheel_processing") else t("wheel_ad_wait")
            recordUiAction("LUCKY_WHEEL_AD_REQUESTED")
            requestRewardedAction(
                placementId = "rv_lucky_wheel_spin", targetId = referenceId,
                fallbackToInterstitialWhenUnavailable = false, deferCashAnimation = false,
                onSettled = { action ->
                    val adEventId = readLuckyWheelAdAuthorization(referenceId)
                    if (action.action != "LUCKY_WHEEL_AUTH" || adEventId == null) {
                        releaseBusy(t("wheel_ad_retry"))
                    } else {
                        recordUiAction("LUCKY_WHEEL_AD_AUTHORIZED")
                        settleSpin(referenceId, adEventId)
                    }
                },
                onSettlementUnavailable = { releaseBusy(t("wheel_ad_retry")) },
                onAdUnavailable = { releaseBusy(t("wheel_ad_not_completed")) },
            )
        }
    }
    updateSpinButton()
    card.addView(spinButton, matchParams(top = 8))

    // Collapsible rules & server odds panel keeps the wheel + Spin CTA above the fold on 360dp phones.
    val oddsContainer = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        visibility = View.GONE
        setPadding(dp(12), dp(10), dp(12), dp(10))
        background = roundedDrawable(COLOR_SURFACE, 14).apply {
            setStroke(dp(1), COLOR_CARD_STROKE)
        }
        addView(bodyText(t("wheel_rules", initialWheel.episodesPerSpin, initialWheel.dailyLimit), 11f, false), matchParams())
        addView(bodyText(t("wheel_odds_note"), 11f, false), matchParams())
        initialWheel.prizes.forEachIndexed { index, prize ->
            val odds = String.format(Locale.forLanguageTag(AppLanguage.tag(this@showLuckyWheelDialog)), "%.2f%%", prize.probabilityBps / 100.0)
            addView(bodyText(t("wheel_prize_odds", labels[index], odds), 12f, true), matchParams())
        }
        addView(bodyText(t("journey_disclaimer"), 10f, false), matchParams())
    }
    val oddsToggle = TextView(this).apply {
        text = "${t("wheel_open")} ▾"
        textSize = 12f
        typeface = Typeface.DEFAULT_BOLD
        gravity = Gravity.CENTER
        setTextColor(COLOR_EMERALD_BRIGHT)
        minimumHeight = dp(40)
        setPadding(dp(8), dp(8), dp(8), dp(8))
        isClickable = true
        isFocusable = true
        setOnClickListener {
            val showing = oddsContainer.visibility == View.VISIBLE
            oddsContainer.visibility = if (showing) View.GONE else View.VISIBLE
            text = if (showing) "${t("wheel_open")} ▾" else "${t("wheel_open")} ▴"
        }
    }
    card.addView(oddsToggle, matchParams(top = 6))
    card.addView(oddsContainer, matchParams(bottom = 4))
    card.addView(TextView(this).apply {
        text = t("done")
        textSize = 14f
        gravity = Gravity.CENTER
        setTextColor(COLOR_TEXT_MUTED)
        minimumHeight = dp(40)
        setPadding(dp(8), dp(8), dp(8), dp(8))
        isClickable = true
        isFocusable = true
        setOnClickListener { dialog.dismiss() }
    }, matchParams())
    val scroll = object : ScrollView(this) {
        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            val cap = (resources.displayMetrics.heightPixels * .86f).toInt()
            val height = if (MeasureSpec.getMode(heightMeasureSpec) == MeasureSpec.UNSPECIFIED) cap
                else min(MeasureSpec.getSize(heightMeasureSpec), cap)
            super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(height, MeasureSpec.AT_MOST))
        }
    }.apply { addView(card) }
    dialog.setView(scroll)
    dialog.setOnDismissListener { animator?.cancel() }
    dialog.show()
    dialog.window?.apply {
        setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        setLayout((resources.displayMetrics.widthPixels * .92f).toInt(), ViewGroup.LayoutParams.WRAP_CONTENT)
    }
    if (startAd && initialWheel.spinsAvailable > 0) spinButton.performClick()
}

private class LuckyWheelView(
    context: Context,
    private val labels: List<String>,
    private val showLabels: Boolean = true,
) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    init { importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO }
    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (labels.isEmpty()) return
        val density = resources.displayMetrics.density
        val cx = width / 2f
        val cy = height / 2f
        val radius = min(width, height) / 2f - density * 10
        if (radius <= 0) return
        val bounds = RectF(cx - radius, cy - radius, cx + radius, cy + radius)
        val sector = 360f / labels.size
        // Outer metallic gold rim
        paint.style = Paint.Style.FILL
        paint.color = RewardVisualPalette.GOLD
        canvas.drawCircle(cx, cy, radius + density * 8, paint)
        paint.color = RewardVisualPalette.DEEP_TEAL
        canvas.drawCircle(cx, cy, radius + density * 3.5f, paint)
        labels.forEachIndexed { index, label ->
            paint.style = Paint.Style.FILL
            paint.color = RewardVisualPalette.wheelSectorColor(index)
            canvas.drawArc(bounds, -90f + index * sector, sector, true, paint)
            if (showLabels) {
                val angle = Math.toRadians((-90f + (index + .5f) * sector).toDouble())
                val x = cx + cos(angle).toFloat() * radius * .64f
                val y = cy + sin(angle).toFloat() * radius * .64f
                paint.color = RewardVisualPalette.INK
                paint.typeface = Typeface.DEFAULT_BOLD
                paint.textAlign = Paint.Align.CENTER
                paint.textSize = android.util.TypedValue.applyDimension(android.util.TypedValue.COMPLEX_UNIT_SP,
                    13f, resources.displayMetrics)
                val available = radius * .64f
                if (paint.measureText(label) > available) paint.textSize *= available / paint.measureText(label)
                canvas.drawText(label, x, y - (paint.ascent() + paint.descent()) / 2f, paint)
            }
            val edgeAngle = Math.toRadians((-90f + index * sector).toDouble())
            paint.color = 0xAA0D0F14.toInt()
            paint.strokeWidth = density * 1.2f
            canvas.drawLine(cx, cy, cx + cos(edgeAngle).toFloat() * radius,
                cy + sin(edgeAngle).toFloat() * radius, paint)
        }
        // Static rim bulbs
        repeat(24) { index ->
            val angle = Math.toRadians(index * 15.0)
            paint.color = if (index % 2 == 0) RewardVisualPalette.CREAM else 0xFFFF8A00.toInt()
            canvas.drawCircle(cx + cos(angle).toFloat() * (radius + density * 5.8f),
                cy + sin(angle).toFloat() * (radius + density * 5.8f), density * 1.8f, paint)
        }
        // Center royal emerald & gold hub
        paint.style = Paint.Style.FILL
        paint.color = RewardVisualPalette.DEEP_TEAL
        canvas.drawCircle(cx, cy, radius * .26f, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = density * 2.5f
        paint.color = RewardVisualPalette.GOLD
        canvas.drawCircle(cx, cy, radius * .26f, paint)
        paint.style = Paint.Style.FILL
        paint.color = RewardVisualPalette.GOLD
        canvas.drawRoundRect(RectF(cx - radius * .15f, cy - radius * .09f,
            cx + radius * .15f, cy + radius * .09f), density * 2.5f, density * 2.5f, paint)
        paint.color = RewardVisualPalette.DEEP_TEAL
        canvas.drawCircle(cx, cy, radius * .05f, paint)
        if (!showLabels) {
            val pointer = android.graphics.Path().apply {
                moveTo(cx - density * 7, cy - radius - density * 9)
                lineTo(cx + density * 7, cy - radius - density * 9)
                lineTo(cx, cy - radius + density * 9)
                close()
            }
            paint.color = COLOR_CORAL
            canvas.drawPath(pointer, paint)
        }
    }
}
