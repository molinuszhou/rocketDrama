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
import com.dramaflow.app.R
import com.dramaflow.app.rewards.RewardsApiClient

/** This is a guide to real server-issued rewards, not a promised income or a simulated wallet. */
internal fun DramaAppActivity.openRewardJourney(source: String) {
    recordUiAction("REWARD_JOURNEY_OPENED", mapOf("source" to source))
    exoPlayer?.pause()
    playerIsPaused = true
    activeTab = DramaAppActivity.MainTab.TASKS
    rocketRewardsShowProgress = false
    rewardsTasksScrollY = 0
    showCatalog()
}

private fun nextRewardAction(snapshot: RewardsApiClient.Snapshot): RewardJourneyAction = RewardJourneyPolicy.nextAction(
    snapshot.withdrawal.eligible, snapshot.checkinSignedToday, snapshot.welcome.available,
    snapshot.starterQuest.claimable, snapshot.ring.claimable,
    snapshot.luckyWheel.enabled && snapshot.luckyWheel.spinsAvailable > 0,
)

private fun DramaAppActivity.rewardJourneyActionLabel(action: RewardJourneyAction): String = t(when (action) {
    RewardJourneyAction.WALLET -> "wallet_open"
    RewardJourneyAction.CHECKIN -> "journey_checkin_action"
    RewardJourneyAction.WELCOME -> "watch_ad_claim"
    RewardJourneyAction.STARTER -> "claim_short"
    RewardJourneyAction.PIGGY -> "watch_ad_claim"
    RewardJourneyAction.WHEEL -> "wheel_watch_ad_spin"
    RewardJourneyAction.WATCH -> "task_go_watch"
})

private fun DramaAppActivity.performRewardJourneyAction() {
    val snapshot = rewardsSnapshot ?: return
    val action = nextRewardAction(snapshot)
    recordUiAction("REWARD_JOURNEY_NEXT_CLICKED", mapOf("step" to action.name))
    when (action) {
        RewardJourneyAction.WALLET -> openRocketRewardsWallet()
        RewardJourneyAction.CHECKIN -> completeDailyCheckin(suppressStartupPrompt = true)
        RewardJourneyAction.WELCOME -> claimWelcomeBonus(showRewardCenterGuide = false)
        RewardJourneyAction.STARTER -> claimStarterQuestReward()
        RewardJourneyAction.PIGGY -> showEpisodeRewardClaimDialog()
        RewardJourneyAction.WHEEL -> showLuckyWheelDialog()
        RewardJourneyAction.WATCH -> {
            activeTab = DramaAppActivity.MainTab.HOME
            renderActiveTab()
        }
    }
}

/**
 * Single-goal cash-out progress banner shown on Theater: displays exact progress toward the first
 * cash-out tier plus a direct next-action CTA pill.
 */
internal fun DramaAppActivity.createRewardJourneyEntry(snapshot: RewardsApiClient.Snapshot): View = LinearLayout(this).apply {
    orientation = LinearLayout.VERTICAL
    setPadding(dp(14), dp(12), dp(14), dp(12))
    background = rocketRewardCardDrawable(18)
    isClickable = true
    isFocusable = true
    setOnClickListener { openRewardJourney("theater_banner") }

    val targetProgress = MarketFormatting.withdrawalTargetProgress(snapshot)
    val topRow = LinearLayout(this@createRewardJourneyEntry).apply {
        gravity = Gravity.CENTER_VERTICAL
    }
    topRow.addView(ImageView(this@createRewardJourneyEntry).apply {
        setImageResource(R.drawable.reward_cash_stack_3d)
        scaleType = ImageView.ScaleType.CENTER_INSIDE
        imageTintList = null
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    }, LinearLayout.LayoutParams(dp(40), dp(40)))

    val textCol = LinearLayout(this@createRewardJourneyEntry).apply {
        orientation = LinearLayout.VERTICAL
        val headline = when {
            snapshot.ring.claimable -> t(
                "journey_pending",
                formatCurrencyAmount(snapshot.wallet, snapshot.ring.rewardCash, null, includeUsdReference = false),
            )
            targetProgress != null && targetProgress.enabled && !targetProgress.reached -> t(
                "goal_progress_remaining",
                formatCurrencyAmount(snapshot.wallet, targetProgress.remaining.toPlainString(), null, includeUsdReference = false),
                formatCurrencyAmount(snapshot.wallet, targetProgress.target.toPlainString(), null, includeUsdReference = false),
            )
            targetProgress != null && targetProgress.enabled && targetProgress.reached -> t(
                "goal_progress_reached",
                formatCurrencyAmount(snapshot.wallet, targetProgress.target.toPlainString(), null, includeUsdReference = false),
            )
            else -> t("journey_entry_title")
        }
        addView(TextView(this@createRewardJourneyEntry).apply {
            text = headline
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(COLOR_TEXT_PRIMARY)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }, matchParams())
        addView(TextView(this@createRewardJourneyEntry).apply {
            text = if (targetProgress != null) {
                "${formatWalletTotal(snapshot.wallet, includeUsdReference = false)} / ${formatCurrencyAmount(snapshot.wallet, targetProgress.target.toPlainString(), null, false)}"
            } else {
                t("journey_entry_desc")
            }
            textSize = 11f
            setTextColor(COLOR_EMERALD_BRIGHT)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setPadding(0, dp(2), 0, 0)
        }, matchParams())
    }
    topRow.addView(textCol, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
        marginStart = dp(10)
        marginEnd = dp(8)
    })
    topRow.addView(TextView(this@createRewardJourneyEntry).apply {
        text = "${t("rewards")} ›"
        textSize = 12f
        typeface = Typeface.DEFAULT_BOLD
        gravity = Gravity.CENTER
        setTextColor(COLOR_GOLD_DARK_INK)
        background = rewardActionDrawable(14)
        setPadding(dp(12), dp(7), dp(12), dp(7))
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    })
    addView(topRow, matchParams())

    if (targetProgress != null) {
        addView(createRewardVisualProgress(targetProgress.percent, 100, COLOR_EMERALD_BRIGHT, COLOR_GOLD, 5), matchParams(top = 8))
    }
}

/** Modal host for the 3-step reward roadmap so Rewards Center stays clean and action-focused. */
internal fun DramaAppActivity.showRewardJourneyDialog(snapshot: RewardsApiClient.Snapshot) {
    recordUiAction("REWARD_JOURNEY_DIALOG_OPENED")
    val dialog = AlertDialog.Builder(this).create()
    val card = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(18), dp(18), dp(18), dp(14))
        background = rewardVisualSurface(COLOR_CARD, COLOR_BACKGROUND, COLOR_CARD_STROKE, 24)
    }
    card.addView(createRewardJourneyCard(snapshot, onActionComplete = { dialog.dismiss() }), matchParams())
    card.addView(TextView(this).apply {
        text = t("close")
        textSize = 14f
        typeface = Typeface.DEFAULT_BOLD
        gravity = Gravity.CENTER
        setTextColor(COLOR_TEXT_MUTED)
        minimumHeight = dp(44)
        isClickable = true
        isFocusable = true
        setOnClickListener { dialog.dismiss() }
    }, matchParams(top = 6))
    val scroll = ScrollView(this).apply { addView(card) }
    dialog.setView(scroll)
    dialog.setCanceledOnTouchOutside(true)
    dialog.show()
    dialog.window?.apply {
        setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        setLayout((resources.displayMetrics.widthPixels * 0.92f).toInt(), ViewGroup.LayoutParams.WRAP_CONTENT)
    }
}

internal fun DramaAppActivity.createRewardJourneyCard(
    snapshot: RewardsApiClient.Snapshot,
    onActionComplete: (() -> Unit)? = null,
): View = LinearLayout(this).apply {
    orientation = LinearLayout.VERTICAL
    setPadding(dp(6), dp(4), dp(6), dp(4))
    addView(createRocketRewardsCardHeader(t("journey_title"), R.drawable.reward_cash_stack_3d, tintColor = null), matchParams(bottom = 6))
    addView(TextView(this@createRewardJourneyCard).apply {
        text = t("journey_intro")
        textSize = 12f
        setTextColor(COLOR_TEXT_MUTED)
    }, matchParams(bottom = 12))
    val starterAmount = formatCurrencyAmount(snapshot.wallet, snapshot.starterQuest.rewardCash, null, false)
    val firstDescription = if (snapshot.welcome.available) {
        t("journey_start_offer", formatWelcomeRewardCashValue(snapshot) ?: "—", starterAmount)
    } else t("journey_start_progress", snapshot.starterQuest.progressEpisodes, snapshot.starterQuest.requiredEpisodes)
    addView(createRewardJourneyStep(1, t("journey_step_start"), firstDescription,
        snapshot.welcome.claimed && snapshot.starterQuest.state == "CLAIMED"), matchParams(bottom = 10))
    addView(createRewardJourneyStep(2, t("journey_step_watch"), t("journey_watch_desc", snapshot.unlock.validWatchSeconds), false), matchParams(bottom = 10))
    val firstTier = snapshot.withdrawal.tiers.minByOrNull { it.sortOrder }
    val qualification = firstTier?.qualification ?: snapshot.withdrawal.qualification
    val withdrawalDescription = if (firstTier != null && qualification.isNotEmpty()) {
        t("journey_cashout_progress", formatCurrencyAmount(snapshot.wallet, firstTier.amount, null, false),
            qualification.count { it.met }, qualification.size)
    } else t("journey_cashout_desc")
    addView(createRewardJourneyStep(3, t("journey_step_cashout"), withdrawalDescription,
        snapshot.withdrawal.eligible), matchParams(bottom = 12))
    addView(createRocketRewardsAction(rewardJourneyActionLabel(nextRewardAction(snapshot))) {
        onActionComplete?.invoke()
        performRewardJourneyAction()
    }, matchParams())
    addView(TextView(this@createRewardJourneyCard).apply {
        text = t("journey_rules_action")
        textSize = 13f
        typeface = Typeface.DEFAULT_BOLD
        setTextColor(COLOR_EMERALD_BRIGHT)
        gravity = Gravity.CENTER
        minimumHeight = dp(44)
        setPadding(dp(6), dp(8), dp(6), dp(8))
        isClickable = true
        isFocusable = true
        setOnClickListener {
            onActionComplete?.invoke()
            recordUiAction("REWARD_JOURNEY_RULES_CLICKED")
            openRocketRewardsWallet()
        }
    }, matchParams())
    addView(TextView(this@createRewardJourneyCard).apply {
        text = t("journey_disclaimer")
        textSize = 11f
        setTextColor(COLOR_TEXT_MUTED)
        setLineSpacing(dp(2).toFloat(), 1f)
    }, matchParams())
}

private fun DramaAppActivity.createRewardJourneyStep(number: Int, title: String, description: String, complete: Boolean): View =
    LinearLayout(this).apply {
        gravity = Gravity.TOP
        addView(TextView(this@createRewardJourneyStep).apply {
            text = if (complete) "✓" else number.toString()
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            includeFontPadding = false
            setTextColor(if (complete) COLOR_INK else COLOR_GOLD)
            background = roundedDrawable(if (complete) COLOR_EMERALD_BRIGHT else COLOR_SURFACE, 15).apply {
                if (!complete) setStroke(dp(1), COLOR_GOLD_STROKE)
            }
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }, LinearLayout.LayoutParams(dp(28), dp(28)))
        addView(LinearLayout(this@createRewardJourneyStep).apply {
            orientation = LinearLayout.VERTICAL
            addView(TextView(this@createRewardJourneyStep).apply {
                text = title
                textSize = 14f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(COLOR_TEXT_PRIMARY)
            }, matchParams())
            addView(TextView(this@createRewardJourneyStep).apply {
                text = description
                textSize = 12f
                setTextColor(COLOR_TEXT_MUTED)
                setPadding(0, dp(3), 0, 0)
            }, matchParams())
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(10) })
    }
