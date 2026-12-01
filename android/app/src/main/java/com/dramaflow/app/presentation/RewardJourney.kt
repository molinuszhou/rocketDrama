package com.dramaflow.app.presentation

import android.content.res.ColorStateList
import android.graphics.Typeface
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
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

internal fun DramaAppActivity.createRewardJourneyEntry(snapshot: RewardsApiClient.Snapshot): View = LinearLayout(this).apply {
    gravity = Gravity.CENTER_VERTICAL
    setPadding(dp(14), dp(12), dp(14), dp(12))
    background = roundedDrawable(COLOR_CARD, 18)
    isClickable = true
    isFocusable = true
    minimumHeight = dp(64)
    setOnClickListener { openRewardJourney("theater_banner") }
    addView(ImageView(this@createRewardJourneyEntry).apply {
        setImageResource(R.drawable.ic_rocket_wallet)
        imageTintList = ColorStateList.valueOf(COLOR_ACCENT)
        scaleType = ImageView.ScaleType.CENTER_INSIDE
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    }, LinearLayout.LayoutParams(dp(32), dp(32)))
    addView(LinearLayout(this@createRewardJourneyEntry).apply {
        orientation = LinearLayout.VERTICAL
        addView(TextView(this@createRewardJourneyEntry).apply {
            text = t("journey_entry_title")
            textSize = 15f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(COLOR_TEXT_PRIMARY)
        }, matchParams())
        addView(TextView(this@createRewardJourneyEntry).apply {
            text = if (snapshot.ring.claimable) t("journey_pending", formatCurrencyAmount(snapshot.wallet,
                snapshot.ring.rewardCash, null, includeUsdReference = false)) else t("journey_entry_desc")
            textSize = 12f
            setTextColor(COLOR_TEXT_MUTED)
            setPadding(0, dp(3), 0, 0)
        }, matchParams())
    }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(10); marginEnd = dp(8) })
    addView(TextView(this@createRewardJourneyEntry).apply {
        text = "›"
        textSize = 24f
        gravity = Gravity.CENTER
        setTextColor(COLOR_ACCENT)
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    }, LinearLayout.LayoutParams(dp(20), dp(44)))
}

internal fun DramaAppActivity.createRewardJourneyCard(snapshot: RewardsApiClient.Snapshot): View = LinearLayout(this).apply {
    orientation = LinearLayout.VERTICAL
    setPadding(dp(16), dp(16), dp(16), dp(16))
    background = rocketRewardCardDrawable(20)
    addView(createRocketRewardsCardHeader(t("journey_title"), R.drawable.ic_rocket_wallet), matchParams(bottom = 6))
    addView(TextView(this@createRewardJourneyCard).apply {
        text = t("journey_intro")
        textSize = 12f
        setTextColor(COLOR_REWARD_MUTED)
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
        performRewardJourneyAction()
    }, matchParams())
    addView(TextView(this@createRewardJourneyCard).apply {
        text = t("journey_rules_action")
        textSize = 13f
        setTextColor(COLOR_REWARD_ICON)
        gravity = Gravity.CENTER
        minimumHeight = dp(44)
        setPadding(dp(6), dp(8), dp(6), dp(8))
        isClickable = true
        isFocusable = true
        setOnClickListener { recordUiAction("REWARD_JOURNEY_RULES_CLICKED"); openRocketRewardsWallet() }
    }, matchParams())
    addView(TextView(this@createRewardJourneyCard).apply {
        text = t("journey_disclaimer")
        textSize = 11f
        setTextColor(COLOR_REWARD_MUTED)
        setLineSpacing(dp(2).toFloat(), 1f)
    }, matchParams())
}

private fun DramaAppActivity.createRewardJourneyStep(number: Int, title: String, description: String, complete: Boolean): View =
    LinearLayout(this).apply {
        gravity = Gravity.TOP
        addView(TextView(this@createRewardJourneyStep).apply {
            text = if (complete) "✓" else number.toString()
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            includeFontPadding = false
            setTextColor(COLOR_INK)
            background = roundedDrawable(if (complete) COLOR_ACCENT else COLOR_REWARD_SURFACE, 16)
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }, LinearLayout.LayoutParams(dp(30), dp(30)))
        addView(LinearLayout(this@createRewardJourneyStep).apply {
            orientation = LinearLayout.VERTICAL
            addView(TextView(this@createRewardJourneyStep).apply {
                text = title
                textSize = 14f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(COLOR_INK)
            }, matchParams())
            addView(TextView(this@createRewardJourneyStep).apply {
                text = description
                textSize = 12f
                setTextColor(COLOR_REWARD_MUTED)
                setPadding(0, dp(3), 0, 0)
            }, matchParams())
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(10) })
    }
