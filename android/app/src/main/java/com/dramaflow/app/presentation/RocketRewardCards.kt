package com.dramaflow.app.presentation

import android.graphics.Typeface
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import com.dramaflow.app.R
import com.dramaflow.app.rewards.RewardsApiClient

/** Full-width savings visualization for the existing ring balance; decoration never claims. */
internal fun DramaAppActivity.createRocketPiggyRewardCard(snapshot: RewardsApiClient.Snapshot): View = LinearLayout(this).apply {
    orientation = LinearLayout.VERTICAL
    setPadding(dp(18), dp(18), dp(18), dp(16))
    background = rewardVisualSurface(0xFFE5F8F0.toInt(), 0xFFF2FBF6.toInt(), 0xFFC4EBDD.toInt())
    addView(createRocketRewardsCardHeader(t("reward_piggy_title"), R.drawable.ic_rocket_banknote), matchParams())
    val amountRow = LinearLayout(this@createRocketPiggyRewardCard).apply {
        orientation = if (rocketRewardsUseSingleColumn()) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        val amountColumn = LinearLayout(this@createRocketPiggyRewardCard).apply {
            orientation = LinearLayout.VERTICAL
            addView(TextView(this@createRocketPiggyRewardCard).apply {
                text = if (snapshot.ring.claimable) t("pending_rewards") else t("watch_to_earn")
                textSize = 12f
                setTextColor(0xFF15594D.toInt())
                setPadding(0, dp(12), 0, dp(4))
            }, matchParams())
            addView(TextView(this@createRocketPiggyRewardCard).apply {
                text = formatCurrencyAmount(snapshot.wallet, snapshot.ring.rewardCash, snapshot.ring.rewardCashUsdReference, includeUsdReference = false)
                textSize = 36f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(COLOR_INK)
                // The amount can grow vertically; it is neither truncated nor auto-shrunk.
                setPadding(0, dp(2), 0, dp(10))
                isClickable = false
            }, matchParams())
        }
        addView(amountColumn, if (orientation == LinearLayout.HORIZONTAL) {
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        } else matchParams())
        addView(createRewardVisualBanknote(80), LinearLayout.LayoutParams(dp(80), dp(80)).apply {
            if (orientation == LinearLayout.HORIZONTAL) marginStart = dp(10)
        })
    }
    addView(amountRow, matchParams())
    // This is the ring's existing advertised-claim dialog, not a claim from the illustration.
    if (snapshot.ring.claimable) {
        addView(createRocketRewardsAction(t("watch_ad_claim")) {
            val latest = rewardsSnapshot
            when {
                latest == null -> toast(t("wallet_syncing"))
                latest.ring.claimable -> showEpisodeRewardClaimDialog()
                else -> renderActiveTab()
            }
        }, matchParams(top = 10))
    } else {
        addView(createRewardVisualLink(t("keep_watching")) {
            if (rewardsSnapshot == null) {
                toast(t("wallet_syncing"))
            } else {
                // A previously non-claimable "keep watching" link must never turn into a claim.
                activeTab = DramaAppActivity.MainTab.HOME
                renderActiveTab()
            }
        }, matchParams(top = 8))
    }
}
