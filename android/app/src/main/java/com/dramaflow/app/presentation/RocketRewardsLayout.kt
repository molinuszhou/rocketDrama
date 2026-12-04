package com.dramaflow.app.presentation

import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.RippleDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.dramaflow.app.R
import com.dramaflow.app.rewards.RewardsApiClient

/** Configuration fallback for standalone rows; all money cards can grow vertically. */
internal fun DramaAppActivity.rocketRewardsUseSingleColumn(): Boolean =
    rewardVisualUseSingleColumn(resources.configuration.screenWidthDp, resources.configuration.fontScale)

internal fun DramaAppActivity.openRocketRewardsWallet() {
    val wallet = rewardsSnapshot?.wallet
    if (wallet == null) toast(t("wallet_syncing")) else {
        recordUiAction("WALLET_WITHDRAWAL_OPENED")
        showWithdrawalPage(wallet)
    }
}

private fun DramaAppActivity.selectRocketRewardsTab(progress: Boolean) {
    if (rocketRewardsShowProgress == progress) return
    rocketRewardsShowProgress = progress
    rewardsTasksScrollY = 0
    renderActiveTab()
}

internal fun DramaAppActivity.createRocketRewardsTabs(): View = LinearLayout(this).apply {
    gravity = Gravity.CENTER_VERTICAL
    setPadding(dp(4), dp(4), dp(4), dp(4))
    background = roundedDrawable(COLOR_CARD, 16).apply {
        setStroke(dp(1), COLOR_CARD_STROKE)
    }
    listOf(false to "rocket_rewards_today", true to "rocket_rewards_progress").forEach { (progress, key) ->
        val selected = rocketRewardsShowProgress == progress
        addView(TextView(this@createRocketRewardsTabs).apply {
            text = t(key)
            textSize = 14f
            typeface = if (selected) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            setTextColor(if (selected) COLOR_TEXT_PRIMARY else COLOR_TEXT_MUTED)
            gravity = Gravity.CENTER
            minimumHeight = dp(42)
            setPadding(dp(10), dp(8), dp(10), dp(8))
            background = if (selected) roundedDrawable(COLOR_SURFACE, 12).apply {
                setStroke(dp(1), COLOR_CARD_STROKE)
            } else null
            isSelected = selected
            isClickable = true
            isFocusable = true
            setOnClickListener { selectRocketRewardsTab(progress) }
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
    }
}

internal fun DramaAppActivity.createRocketRewardsCrownContent(snapshot: RewardsApiClient.Snapshot?): View =
    if (rocketRewardsShowProgress) createCrownRoadPanel(snapshot) else createRocketRewardsAccelerator(snapshot)

/** The current progress is visible without opening a dialog; the existing ad gate is unchanged. */
private fun DramaAppActivity.createRocketRewardsAccelerator(snapshot: RewardsApiClient.Snapshot?): View = LinearLayout(this).apply {
    orientation = if (rocketRewardsUseSingleColumn()) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
    gravity = Gravity.CENTER_VERTICAL
    setPadding(dp(16), dp(14), dp(16), dp(14))
    background = rocketRewardCardDrawable(20)
    val next = snapshot?.crownProgress?.sortedBy { it.levelRank }?.firstOrNull { !it.earned }
    val summary = LinearLayout(this@createRocketRewardsAccelerator).apply {
        orientation = LinearLayout.VERTICAL
        addView(createRocketRewardsCardHeader(t("crown_accelerate"), R.drawable.ic_crown_royal_3d, tintColor = null), matchParams())
        addView(TextView(this@createRocketRewardsAccelerator).apply {
            text = when {
                snapshot == null -> t("ledger_note")
                next == null -> t("crown_complete_title")
                else -> t("crown_progress_rule", next.episodeProgressPoints, next.rewardedAdProgressPoints)
            }
            textSize = 11f
            setTextColor(COLOR_TEXT_MUTED)
            setPadding(0, dp(5), dp(8), 0)
        }, matchParams())
        if (next != null) {
            addView(createRewardVisualProgress((next.progress * 100).toInt(), 100, COLOR_GOLD, COLOR_GOLD_END, 6), matchParams(top = 8))
            addView(TextView(this@createRocketRewardsAccelerator).apply {
                text = t("crown_progress_short", next.rounds.current, next.rounds.target)
                textSize = 12f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(COLOR_GOLD)
                setPadding(0, dp(4), 0, 0)
            }, matchParams())
        }
        addView(TextView(this@createRocketRewardsAccelerator).apply {
            text = "${t("rocket_rewards_progress")} ›"
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(COLOR_EMERALD_BRIGHT)
            minimumHeight = dp(38)
            gravity = Gravity.CENTER_VERTICAL
            isClickable = true
            isFocusable = true
            setOnClickListener { selectRocketRewardsTab(true) }
        }, matchParams())
    }
    addView(summary, if (orientation == LinearLayout.HORIZONTAL) {
        LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
    } else matchParams())
    val action = createRocketRewardsAction(t("watch_ad_short")) { }
    crownSummaryChargeButtons.add(action)
    updateCrownSummaryChargeButton(action)
    val ring = ChargeCooldownRingView(this@createRocketRewardsAccelerator).apply { visibility = View.GONE }
    crownChargeCooldownRings.add(ring)
    updateCrownChargeCooldownRing(ring)
    val slot = FrameLayout(this@createRocketRewardsAccelerator).apply {
        minimumHeight = dp(46)
        addView(action, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER))
        addView(ring, FrameLayout.LayoutParams(dp(44), dp(44), Gravity.CENTER))
    }
    addView(slot, if (orientation == LinearLayout.HORIZONTAL) {
        LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, .62f).apply { marginStart = dp(10) }
    } else matchParams(top = 8))
}

internal fun DramaAppActivity.createRocketRewardsCardHeader(
    title: String,
    iconRes: Int,
    tintColor: Int? = COLOR_GOLD,
): View = LinearLayout(this).apply {
    gravity = Gravity.CENTER_VERTICAL
    addView(ImageView(this@createRocketRewardsCardHeader).apply {
        setImageResource(iconRes)
        imageTintList = tintColor?.let(ColorStateList::valueOf)
        scaleType = ImageView.ScaleType.CENTER_INSIDE
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    }, LinearLayout.LayoutParams(dp(30), dp(30)))
    addView(TextView(this@createRocketRewardsCardHeader).apply {
        text = title
        textSize = 16f
        typeface = Typeface.DEFAULT_BOLD
        setTextColor(COLOR_TEXT_PRIMARY)
    }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(8) })
}

internal fun DramaAppActivity.createRocketRewardsAction(label: String, action: () -> Unit): TextView = TextView(this).apply {
    text = label
    textSize = 14f
    typeface = Typeface.DEFAULT_BOLD
    gravity = Gravity.CENTER
    setTextColor(COLOR_REWARD_ACTION_TEXT)
    background = rewardActionDrawable()
    minimumHeight = dp(46)
    setPadding(dp(12), dp(10), dp(12), dp(10))
    isClickable = true
    isFocusable = true
    setOnClickListener { action() }
}

/** Today exposes compact milestone focus and full-width emerald savings card. */
internal fun DramaAppActivity.createRocketRewardsTaskPair(snapshot: RewardsApiClient.Snapshot): View = LinearLayout(this).apply {
    orientation = LinearLayout.VERTICAL
    addView(createRocketPiggyRewardCard(snapshot), matchParams(bottom = 12))
    addView(createEpisodeTaskLine(snapshot), matchParams())
}

/** Dark-gold royal welcome coupon: one explicit, accessible ad action; never auto-claimed. */
internal fun DramaAppActivity.createRocketRewardsWelcomeCard(snapshot: RewardsApiClient.Snapshot): View = LinearLayout(this).apply {
    orientation = LinearLayout.VERTICAL
    setPadding(dp(18), dp(16), dp(18), dp(16))
    minimumHeight = dp(44)
    background = RippleDrawable(
        ColorStateList.valueOf(0x33D7F75B),
        rewardVisualSurface(0xFF20241A.toInt(), COLOR_CARD, 0xFF3E4A24.toInt()),
        roundedDrawable(0xFFFFFFFF.toInt(), 20),
    )
    val amount = formatWelcomeRewardCashValue(snapshot) ?: "—"
    addView(createRocketRewardsCardHeader(t("newcomer_reward"), R.drawable.ic_extra_reward_chest_3d, tintColor = null).apply {
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
    }, matchParams())
    addView(TextView(this@createRocketRewardsWelcomeCard).apply {
        text = amount
        textSize = 36f
        typeface = Typeface.DEFAULT_BOLD
        setTextColor(COLOR_TEXT_PRIMARY)
        setPadding(0, dp(10), 0, dp(12))
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    }, matchParams())
    addView(createRewardCouponRule(), matchParams(bottom = 12))
    addView(TextView(this@createRocketRewardsWelcomeCard).apply {
        text = "${t("watch_ad_claim")} ›"
        textSize = 14f
        typeface = Typeface.DEFAULT_BOLD
        setTextColor(COLOR_GOLD_DARK_INK)
        background = rewardActionDrawable()
        minimumHeight = dp(46)
        gravity = Gravity.CENTER
        setPadding(dp(12), dp(10), dp(12), dp(10))
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    }, matchParams())
    contentDescription = "${t("newcomer_reward")}. $amount. ${t("watch_ad_claim")}"
    importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
    isClickable = true
    isFocusable = true
    setOnClickListener {
        val latest = rewardsSnapshot
        when {
            latest == null -> toast(t("wallet_syncing"))
            !latest.welcome.available -> renderActiveTab()
            else -> {
                recordUiAction("ONBOARDING_WELCOME_REWARD_AD_CLICKED")
                claimWelcomeBonus(showRewardCenterGuide = false)
            }
        }
    }
}

/** One-time Starter Quest: visible valid-episode progress, server amount, and explicit claim state. */
internal fun DramaAppActivity.createRocketRewardsStarterQuestCard(snapshot: RewardsApiClient.Snapshot): View = LinearLayout(this).apply {
    orientation = LinearLayout.VERTICAL
    setPadding(dp(16), dp(16), dp(16), dp(16))
    background = rocketRewardCardDrawable(20)
    addView(createRocketRewardsCardHeader(t("starter_quest_title"), R.drawable.ic_checkin_cash_coin_3d, tintColor = null), matchParams())
    val headerRow = LinearLayout(this@createRocketRewardsStarterQuestCard).apply {
        gravity = Gravity.CENTER_VERTICAL
        setPadding(0, dp(8), 0, dp(4))
        addView(TextView(this@createRocketRewardsStarterQuestCard).apply {
            text = formatCurrencyAmount(snapshot.wallet, snapshot.starterQuest.rewardCash, null, includeUsdReference = false)
            textSize = 30f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(COLOR_EMERALD_BRIGHT)
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        addView(TextView(this@createRocketRewardsStarterQuestCard).apply {
            text = "${snapshot.starterQuest.progressEpisodes} / ${snapshot.starterQuest.requiredEpisodes}"
            textSize = 15f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(COLOR_GOLD)
            setPadding(dp(10), dp(4), dp(10), dp(4))
            background = roundedDrawable(COLOR_GOLD_SURFACE, 12).apply {
                setStroke(dp(1), COLOR_GOLD_STROKE)
            }
        })
    }
    addView(headerRow, matchParams())
    addView(TextView(this@createRocketRewardsStarterQuestCard).apply {
        text = t("starter_quest_desc", snapshot.starterQuest.requiredEpisodes,
            formatCurrencyAmount(snapshot.wallet, snapshot.starterQuest.rewardCash, null, includeUsdReference = false))
        textSize = 12f
        setTextColor(COLOR_TEXT_MUTED)
        setPadding(0, dp(2), 0, dp(10))
    }, matchParams())
    addView(createRewardVisualProgress(snapshot.starterQuest.progressEpisodes, snapshot.starterQuest.requiredEpisodes), matchParams())
    val claimAtRender = snapshot.starterQuest.claimable
    val actionView = if (claimAtRender) {
        createRocketRewardsAction(t("claim_short")) {
            val latest = rewardsSnapshot
            when {
                latest == null -> toast(t("wallet_syncing"))
                latest.starterQuest.available && latest.starterQuest.claimable -> claimStarterQuestReward()
                else -> renderActiveTab()
            }
        }.apply {
            background = emeraldActionDrawable()
            setTextColor(Color.WHITE)
        }
    } else {
        createRewardVisualLink(t("keep_watching")) {
            if (rewardsSnapshot == null) toast(t("wallet_syncing")) else {
                recordUiAction("STARTER_QUEST_GO_WATCH_CLICKED")
                activeTab = DramaAppActivity.MainTab.HOME
                renderActiveTab()
            }
        }
    }
    addView(actionView, matchParams(top = 12))
}

internal fun DramaAppActivity.claimStarterQuestReward() {
    recordUiAction("STARTER_QUEST_CLAIM_CLICKED")
    rewardsApi.claimStarterQuest(anonymousInstallationId(), onSuccess = { action ->
        runOnUiThread {
            applyRewardsSnapshot(action.snapshot)
            renderActiveTab()
            toast(t("starter_quest_claimed"))
        }
    }, onFailure = { message -> runOnUiThread { toast(message) } })
}

/** Shared 4+3 cash-labeled check-in strip used across dark reward surfaces. */
internal fun DramaAppActivity.createRocketRewardsCheckinStrip(snapshot: RewardsApiClient.Snapshot?): View =
    createRocketLightCheckinStrip(snapshot)
