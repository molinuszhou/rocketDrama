package com.dramaflow.app.presentation

import android.content.res.ColorStateList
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
    gravity = Gravity.BOTTOM
    listOf(false to "rocket_rewards_today", true to "rocket_rewards_progress").forEach { (progress, key) ->
        val selected = rocketRewardsShowProgress == progress
        addView(LinearLayout(this@createRocketRewardsTabs).apply {
            orientation = LinearLayout.VERTICAL
            addView(TextView(this@createRocketRewardsTabs).apply {
                text = t(key); textSize = 16f
                typeface = if (selected) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                setTextColor(if (selected) COLOR_INK else COLOR_REWARD_MUTED)
                gravity = Gravity.CENTER
                minimumHeight = dp(48)
                setPadding(dp(8), dp(8), dp(8), dp(10))
                isSelected = selected; isClickable = true; isFocusable = true
                setOnClickListener { selectRocketRewardsTab(progress) }
            }, matchParams())
            addView(LinearLayout(this@createRocketRewardsTabs).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                addView(View(this@createRocketRewardsTabs).apply {
                    background = roundedDrawable(if (selected) COLOR_ACCENT else 0x00000000, 3)
                }, LinearLayout.LayoutParams(dp(44), dp(3)))
            }, matchParams())
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
    }
}

internal fun DramaAppActivity.createRocketRewardsCrownContent(snapshot: RewardsApiClient.Snapshot?): View =
    if (rocketRewardsShowProgress) createCrownRoadPanel(snapshot) else createRocketRewardsAccelerator(snapshot)

/** The current progress is visible without opening a dialog; the existing ad gate is unchanged. */
private fun DramaAppActivity.createRocketRewardsAccelerator(snapshot: RewardsApiClient.Snapshot?): View = LinearLayout(this).apply {
    orientation = if (rocketRewardsUseSingleColumn()) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
    gravity = Gravity.CENTER_VERTICAL
    setPadding(dp(14), dp(12), dp(14), dp(12))
    background = rocketRewardCardDrawable(18)
    val next = snapshot?.crownProgress?.sortedBy { it.levelRank }?.firstOrNull { !it.earned }
    val summary = LinearLayout(this@createRocketRewardsAccelerator).apply {
        orientation = LinearLayout.VERTICAL
        addView(createRocketRewardsCardHeader(t("crown_accelerate"), R.drawable.ic_rocket_play), matchParams())
        addView(TextView(this@createRocketRewardsAccelerator).apply {
            text = when {
                snapshot == null -> t("ledger_note")
                next == null -> t("crown_complete_title")
                else -> t("crown_progress_rule", next.episodeProgressPoints, next.rewardedAdProgressPoints)
            }
            textSize = 11f; setTextColor(COLOR_REWARD_MUTED)
            setPadding(0, dp(4), dp(8), 0)
        }, matchParams())
        if (next != null) {
            addView(createRewardVisualProgress((next.progress * 100).toInt(), 100), matchParams(top = 10))
            addView(TextView(this@createRocketRewardsAccelerator).apply {
                text = t("crown_progress_short", next.rounds.current, next.rounds.target)
                textSize = 12f; setTextColor(COLOR_REWARD_ICON)
                setPadding(0, dp(4), 0, 0)
            }, matchParams())
        }
        addView(TextView(this@createRocketRewardsAccelerator).apply {
            text = "${t("rocket_rewards_progress")} ›"
            textSize = 12f; setTextColor(COLOR_REWARD_ICON)
            minimumHeight = dp(44); gravity = Gravity.CENTER_VERTICAL
            isClickable = true; isFocusable = true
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
        minimumHeight = dp(48)
        addView(action, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER))
        addView(ring, FrameLayout.LayoutParams(dp(48), dp(48), Gravity.CENTER))
    }
    addView(slot, if (orientation == LinearLayout.HORIZONTAL) {
        LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, .65f).apply { marginStart = dp(10) }
    } else matchParams(top = 6))
}

internal fun DramaAppActivity.createRocketRewardsCardHeader(title: String, iconRes: Int): View = LinearLayout(this).apply {
    gravity = Gravity.CENTER_VERTICAL
    addView(ImageView(this@createRocketRewardsCardHeader).apply {
        setImageResource(iconRes)
        imageTintList = if (iconRes == R.drawable.ic_rocket_banknote) null else ColorStateList.valueOf(COLOR_REWARD_ICON)
        scaleType = ImageView.ScaleType.CENTER_INSIDE
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    }, LinearLayout.LayoutParams(dp(30), dp(30)))
    addView(TextView(this@createRocketRewardsCardHeader).apply {
        text = title; textSize = 16f; typeface = Typeface.DEFAULT_BOLD
        setTextColor(COLOR_INK)
    }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(8) })
}

internal fun DramaAppActivity.createRocketRewardsAction(label: String, action: () -> Unit): TextView = TextView(this).apply {
    text = label; textSize = 14f; typeface = Typeface.DEFAULT_BOLD
    gravity = Gravity.CENTER
    setTextColor(COLOR_REWARD_ACTION_TEXT); background = rewardActionDrawable()
    minimumHeight = dp(46)
    setPadding(dp(10), dp(10), dp(10), dp(10))
    isClickable = true; isFocusable = true
    setOnClickListener { action() }
}

/** Today exposes the real milestone ladder and a full-width savings amount, not twin modal cards. */
internal fun DramaAppActivity.createRocketRewardsTaskPair(snapshot: RewardsApiClient.Snapshot): View = LinearLayout(this).apply {
    orientation = LinearLayout.VERTICAL
    addView(createEpisodeTaskLine(snapshot), matchParams(bottom = 12))
    addView(createRocketPiggyRewardCard(snapshot), matchParams())
}

/** The whole welcome coupon is one explicit, accessible ad action; the cash is not auto-claimed. */
internal fun DramaAppActivity.createRocketRewardsWelcomeCard(snapshot: RewardsApiClient.Snapshot): View = LinearLayout(this).apply {
    orientation = LinearLayout.VERTICAL
    setPadding(dp(18), dp(18), dp(18), dp(16))
    minimumHeight = dp(44)
    background = RippleDrawable(
        ColorStateList.valueOf(0x2215594D),
        rewardVisualSurface(0xFFFFF2D8.toInt(), 0xFFFFFAED.toInt(), 0xFFF0DBAD.toInt()),
        roundedDrawable(0xFFFFFFFF.toInt(), 22),
    )
    val amount = formatWelcomeRewardCashValue(snapshot) ?: "—"
    addView(createRocketRewardsCardHeader(t("newcomer_reward"), R.drawable.ic_rocket_gift).apply {
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
    }, matchParams())
    addView(TextView(this@createRocketRewardsWelcomeCard).apply {
        text = amount
        textSize = 34f; typeface = Typeface.DEFAULT_BOLD; setTextColor(COLOR_INK)
        setPadding(0, dp(12), 0, dp(14))
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    }, matchParams())
    addView(createRewardCouponRule(), matchParams(bottom = 6))
    addView(TextView(this@createRocketRewardsWelcomeCard).apply {
        text = "${t("watch_ad_claim")} ›"
        textSize = 14f; typeface = Typeface.DEFAULT_BOLD
        setTextColor(0xFF15594D.toInt())
        minimumHeight = dp(44)
        gravity = Gravity.CENTER_VERTICAL
        setPadding(0, dp(10), 0, dp(8))
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    }, matchParams())
    contentDescription = "${t("newcomer_reward")}. $amount. ${t("watch_ad_claim")}"
    importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
    isClickable = true; isFocusable = true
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
    setPadding(dp(18), dp(18), dp(18), dp(16))
    background = rewardVisualSurface(0xFFF1ECFC.toInt(), 0xFFFAF8FF.toInt(), 0xFFE4DDF6.toInt())
    addView(createRocketRewardsCardHeader(t("starter_quest_title"), R.drawable.ic_rocket_gift), matchParams())
    addView(TextView(this@createRocketRewardsStarterQuestCard).apply {
        text = formatCurrencyAmount(snapshot.wallet, snapshot.starterQuest.rewardCash, null, includeUsdReference = false)
        textSize = 30f; typeface = Typeface.DEFAULT_BOLD; setTextColor(COLOR_INK)
        setPadding(0, dp(10), 0, dp(4))
    }, matchParams())
    addView(TextView(this@createRocketRewardsStarterQuestCard).apply {
        text = t("starter_quest_desc", snapshot.starterQuest.requiredEpisodes,
            formatCurrencyAmount(snapshot.wallet, snapshot.starterQuest.rewardCash, null, includeUsdReference = false))
        textSize = 13f
        setTextColor(COLOR_REWARD_MUTED)
        setPadding(0, dp(4), 0, dp(12))
    }, matchParams())
    addView(createRewardVisualProgress(snapshot.starterQuest.progressEpisodes, snapshot.starterQuest.requiredEpisodes), matchParams())
    addView(TextView(this@createRocketRewardsStarterQuestCard).apply {
        text = "${snapshot.starterQuest.progressEpisodes} / ${snapshot.starterQuest.requiredEpisodes}"
        textSize = 20f; typeface = Typeface.DEFAULT_BOLD
        setTextColor(COLOR_INK)
        setPadding(0, dp(8), 0, dp(4))
    }, matchParams())
    if (snapshot.starterQuest.claimable) addView(TextView(this@createRocketRewardsStarterQuestCard).apply {
        text = t("pending_rewards")
        textSize = 13f; typeface = Typeface.DEFAULT_BOLD; setTextColor(0xFF15594D.toInt())
    }, matchParams(bottom = 6))
    val claimAtRender = snapshot.starterQuest.claimable
    addView(createRewardVisualLink(if (claimAtRender) t("claim_short") else t("keep_watching")) {
        val latest = rewardsSnapshot
        when {
            latest == null -> toast(t("wallet_syncing"))
            !claimAtRender -> {
                // A watch-labelled action cannot silently become a cash claim after a refresh.
                recordUiAction("STARTER_QUEST_GO_WATCH_CLICKED")
                activeTab = DramaAppActivity.MainTab.HOME
                renderActiveTab()
            }
            latest.starterQuest.available && latest.starterQuest.claimable -> claimStarterQuestReward()
            else -> renderActiveTab()
        }
    }, matchParams(top = 8))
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

/** The same calendar geometry is used by the daily card and other light reward surfaces. */
internal fun DramaAppActivity.createRocketRewardsCheckinStrip(snapshot: RewardsApiClient.Snapshot?): View =
    createRocketLightCheckinStrip(snapshot)
