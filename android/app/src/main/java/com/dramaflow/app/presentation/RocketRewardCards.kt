package com.dramaflow.app.presentation

import android.graphics.Typeface
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.dramaflow.app.R
import com.dramaflow.app.rewards.RewardsApiClient

/** Full-width emerald cinema savings card for the existing ring balance; decoration never claims. */
internal fun DramaAppActivity.createRocketPiggyRewardCard(snapshot: RewardsApiClient.Snapshot): View = LinearLayout(this).apply {
    orientation = LinearLayout.VERTICAL
    setPadding(dp(16), dp(16), dp(16), dp(16))
    background = rocketRewardCardDrawable(20)
    addView(createRocketRewardsCardHeader(t("reward_piggy_title"), R.drawable.ic_rocket_banknote, tintColor = null), matchParams())
    val stacked = resources.configuration.fontScale > 1.35f
    val amountRow = LinearLayout(this@createRocketPiggyRewardCard).apply {
        orientation = if (stacked) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        val amountColumn = LinearLayout(this@createRocketPiggyRewardCard).apply {
            orientation = LinearLayout.VERTICAL
            addView(TextView(this@createRocketPiggyRewardCard).apply {
                text = if (snapshot.ring.claimable) t("pending_rewards") else t("watch_to_earn")
                textSize = 12f
                typeface = if (snapshot.ring.claimable) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                setTextColor(COLOR_EMERALD_BRIGHT)
                setPadding(0, dp(8), 0, dp(3))
            }, matchParams())
            addView(TextView(this@createRocketPiggyRewardCard).apply {
                text = formatCurrencyAmount(snapshot.wallet, snapshot.ring.rewardCash, snapshot.ring.rewardCashUsdReference, includeUsdReference = false)
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(COLOR_TEXT_PRIMARY)
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                includeFontPadding = false
                setAutoSizeTextTypeUniformWithConfiguration(20, 34, 1, TypedValue.COMPLEX_UNIT_SP)
                isClickable = false
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(42)))
        }
        addView(amountColumn, if (!stacked) {
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        } else matchParams())
        addView(ImageView(this@createRocketPiggyRewardCard).apply {
            setImageResource(R.drawable.savings_jar)
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            imageTintList = null
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }, LinearLayout.LayoutParams(dp(68), dp(68)).apply {
            if (!stacked) marginStart = dp(10)
        })
    }
    addView(amountRow, matchParams(top = 4, bottom = 4))
    if (snapshot.ring.claimable) {
        addView(createRocketRewardsAction(t("watch_ad_claim")) {
            val latest = rewardsSnapshot
            when {
                latest == null -> toast(t("wallet_syncing"))
                latest.ring.claimable -> showEpisodeRewardClaimDialog()
                else -> renderActiveTab()
            }
        }.apply {
            background = emeraldActionDrawable()
            setTextColor(android.graphics.Color.WHITE)
        }, matchParams(top = 8))
    } else {
        addView(createRewardVisualLink(t("keep_watching")) {
            if (rewardsSnapshot == null) {
                toast(t("wallet_syncing"))
            } else {
                activeTab = DramaAppActivity.MainTab.HOME
                renderActiveTab()
            }
        }, matchParams(top = 8))
    }
}
