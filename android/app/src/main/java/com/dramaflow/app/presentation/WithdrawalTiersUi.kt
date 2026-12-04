package com.dramaflow.app.presentation

import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import com.dramaflow.app.rewards.RewardsApiClient
import java.math.BigDecimal
import java.math.RoundingMode

/** Placeholder mailbox for cash-out support; confirm before the first production build. */
private const val WITHDRAWAL_SUPPORT_EMAIL = "support@xuanfeather.com"

/**
 * Renders the server-issued cash-out tiers as a clean 2-column financial card grid.
 * Amounts, status, and missing qualifications come strictly from the Rewards service.
 */
internal fun DramaAppActivity.createWithdrawalTierSection(
    wallet: RewardsApiClient.Wallet,
    withdrawal: RewardsApiClient.Withdrawal,
): View = LinearLayout(this).apply {
    orientation = LinearLayout.VERTICAL
    setPadding(dp(16), dp(14), dp(16), dp(14))
    background = rocketRewardCardDrawable(20)
    addView(withdrawalSectionTitle(t("withdrawal_tiers_title")), matchParams(bottom = 10))
    if (withdrawal.tiers.isEmpty()) {
        addView(TextView(this@createWithdrawalTierSection).apply {
            text = t("withdrawal_no_tiers")
            textSize = 13f
            setTextColor(COLOR_TEXT_MUTED)
        }, matchParams(bottom = 6))
        return@apply
    }
    val singleColumn = resources.configuration.fontScale > 1.3f || resources.configuration.screenWidthDp < 330
    if (singleColumn) {
        withdrawal.tiers.forEachIndexed { idx, tier ->
            addView(createWithdrawalTierCard(wallet, tier), matchParams(bottom = if (idx < withdrawal.tiers.lastIndex) 8 else 0))
        }
    } else {
        withdrawal.tiers.chunked(2).forEachIndexed { rowIdx, pair ->
            val row = LinearLayout(this@createWithdrawalTierSection).apply { orientation = LinearLayout.HORIZONTAL }
            pair.forEachIndexed { idx, tier ->
                row.addView(createWithdrawalTierCard(wallet, tier), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f).apply {
                    if (idx == 0 && pair.size > 1) marginEnd = dp(8)
                })
            }
            if (pair.size == 1) {
                row.addView(View(this@createWithdrawalTierSection), LinearLayout.LayoutParams(0, 1, 1f).apply { marginStart = dp(8) })
            }
            addView(row, matchParams(bottom = if (rowIdx < (withdrawal.tiers.size - 1) / 2) 8 else 0))
        }
    }
}

private fun DramaAppActivity.createWithdrawalTierCard(
    wallet: RewardsApiClient.Wallet,
    tier: RewardsApiClient.WithdrawalTier,
): View = LinearLayout(this).apply {
    orientation = LinearLayout.VERTICAL
    setPadding(dp(12), dp(12), dp(12), dp(12))
    val inFlight = tier.status == "PENDING_REVIEW" || tier.status == "PROCESSING"
    val paid = tier.status == "PAID"
    background = when {
        tier.eligible && !inFlight -> rewardVisualSurface(0xFF33240B.toInt(), 0xFF1F1A12.toInt(), COLOR_GOLD, 16)
        paid -> rewardVisualSurface(COLOR_EMERALD_SURFACE, COLOR_SURFACE, COLOR_EMERALD_STROKE, 16)
        else -> roundedDrawable(COLOR_SURFACE, 16).apply { setStroke(dp(1), COLOR_CARD_STROKE) }
    }
    isClickable = true
    isFocusable = true
    setOnClickListener { showWithdrawalTierDialog(wallet, tier) }

    // Status pill
    addView(TextView(this@createWithdrawalTierCard).apply {
        text = withdrawalStatusText(tier.status)
        textSize = 10f
        typeface = Typeface.DEFAULT_BOLD
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
        setTextColor(
            when {
                tier.eligible && !inFlight -> COLOR_GOLD_DARK_INK
                paid -> COLOR_EMERALD_BRIGHT
                inFlight -> COLOR_GOLD
                else -> COLOR_TEXT_MUTED
            }
        )
        background = when {
            tier.eligible && !inFlight -> rewardActionDrawable(8)
            paid -> roundedDrawable(0x2610B981, 8)
            inFlight -> roundedDrawable(0x26FFC42E, 8)
            else -> roundedDrawable(0x18FFFFFF, 8)
        }
        setPadding(dp(7), dp(3), dp(7), dp(3))
    }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))

    // Cash amount
    addView(TextView(this@createWithdrawalTierCard).apply {
        text = formatCurrencyAmount(wallet, tier.amount, tier.amountUsdReference, includeUsdReference = false)
        typeface = Typeface.DEFAULT_BOLD
        setTextColor(if (tier.eligible && !inFlight) COLOR_GOLD else COLOR_TEXT_PRIMARY)
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
        includeFontPadding = false
        setAutoSizeTextTypeUniformWithConfiguration(13, 22, 1, TypedValue.COMPLEX_UNIT_SP)
    }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(30)).apply { topMargin = dp(8) })

    val amount = tier.amount.toBigDecimalOrNull() ?: BigDecimal.ZERO
    val balance = wallet.cashWallet.toBigDecimalOrNull() ?: BigDecimal.ZERO
    val percent = if (amount.signum() > 0) {
        balance.multiply(BigDecimal(100)).divide(amount, 0, RoundingMode.DOWN).toInt().coerceIn(0, 100)
    } else 0
    addView(
        createRewardVisualProgress(
            percent,
            100,
            if (tier.eligible) COLOR_GOLD else COLOR_ACCENT,
            if (tier.eligible) COLOR_GOLD_END else COLOR_EMERALD_BRIGHT,
            5,
        ),
        matchParams(top = 6),
    )

    val unmet = tier.missing.filter { it.key != "balance" }
    addView(TextView(this@createWithdrawalTierCard).apply {
        text = if (unmet.isNotEmpty()) {
            unmet.first().let { "${qualificationLabel(it.key)} ${it.current}/${it.target}" }
        } else {
            "$percent%"
        }
        textSize = 11f
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
        setTextColor(if (tier.eligible) COLOR_GOLD else COLOR_TEXT_MUTED)
        setPadding(0, dp(5), 0, 0)
    }, matchParams())

    addView(TextView(this@createWithdrawalTierCard).apply {
        text = when {
            inFlight -> withdrawalStatusText(tier.status)
            paid -> t("withdrawal_status_paid")
            tier.eligible -> t("withdraw")
            else -> t("continue_earning")
        }
        textSize = 12f
        typeface = Typeface.DEFAULT_BOLD
        gravity = Gravity.CENTER
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
        includeFontPadding = false
        setTextColor(if (tier.eligible && !inFlight) COLOR_GOLD_DARK_INK else COLOR_TEXT_PRIMARY)
        background = if (tier.eligible && !inFlight) primaryActionDrawable(10) else roundedDrawable(0x1FFFFFFF, 10)
        minimumHeight = dp(34)
        setPadding(dp(8), dp(6), dp(8), dp(6))
    }, matchParams(top = 8))
}

internal fun DramaAppActivity.createWithdrawalQualificationSection(
    wallet: RewardsApiClient.Wallet,
    withdrawal: RewardsApiClient.Withdrawal,
): View = LinearLayout(this).apply {
    orientation = LinearLayout.VERTICAL
    setPadding(dp(16), dp(14), dp(16), dp(14))
    background = rocketRewardCardDrawable(20)
    addView(withdrawalSectionTitle(t("withdrawal_qualification_title")), matchParams(bottom = 10))
    if (withdrawal.qualification.isEmpty()) return@apply
    withdrawal.qualification.forEachIndexed { index, item ->
        val row = LinearLayout(this@createWithdrawalQualificationSection).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(10), dp(12), dp(10))
            background = roundedDrawable(if (item.met) COLOR_EMERALD_SURFACE else COLOR_SURFACE, 14).apply {
                setStroke(dp(1), if (item.met) COLOR_EMERALD_STROKE else COLOR_CARD_STROKE)
            }
            addView(TextView(this@createWithdrawalQualificationSection).apply {
                text = if (item.met) "✓" else "○"
                textSize = 13f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                setTextColor(if (item.met) COLOR_INK else COLOR_TEXT_MUTED)
                background = roundedDrawable(if (item.met) COLOR_EMERALD_BRIGHT else 0x22FFFFFF, 12)
            }, LinearLayout.LayoutParams(dp(24), dp(24)))
            addView(LinearLayout(this@createWithdrawalQualificationSection).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(10), 0, dp(8), 0)
                addView(TextView(this@createWithdrawalQualificationSection).apply {
                    text = qualificationLabel(item.key)
                    textSize = 13f
                    typeface = Typeface.DEFAULT_BOLD
                    setTextColor(COLOR_TEXT_PRIMARY)
                })
                addView(TextView(this@createWithdrawalQualificationSection).apply {
                    text = qualificationProgressText(wallet, item)
                    textSize = 11f
                    setTextColor(if (item.met) COLOR_EMERALD_BRIGHT else COLOR_TEXT_MUTED)
                    setPadding(0, dp(2), 0, 0)
                })
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        }
        addView(row, matchParams(bottom = if (index < withdrawal.qualification.lastIndex) 7 else 0))
    }
}

/** Shows the latest request as a five-stage timeline with failure reason and a support route. */
internal fun DramaAppActivity.createWithdrawalTimelineSection(
    wallet: RewardsApiClient.Wallet,
    withdrawal: RewardsApiClient.Withdrawal,
): View = LinearLayout(this).apply {
    orientation = LinearLayout.VERTICAL
    val request = withdrawal.activeRequest ?: withdrawal.history.firstOrNull() ?: return@apply
    setPadding(dp(16), dp(14), dp(16), dp(14))
    background = rocketRewardCardDrawable(20)
    addView(withdrawalSectionTitle(t("withdrawal_timeline_title")), matchParams(bottom = 8))
    addView(TextView(this@createWithdrawalTimelineSection).apply {
        text = formatCurrencyAmount(wallet, request.amount, null, includeUsdReference = false)
        textSize = 22f
        typeface = Typeface.DEFAULT_BOLD
        setTextColor(COLOR_GOLD)
    }, matchParams(bottom = 8))
    request.timeline.forEach { step ->
        val row = LinearLayout(this@createWithdrawalTimelineSection).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(5), 0, dp(5))
            addView(TextView(this@createWithdrawalTimelineSection).apply {
                text = when (step.state) {
                    "DONE" -> "✓"
                    "CURRENT" -> "•"
                    "FAILED" -> "!"
                    else -> "○"
                }
                textSize = 12f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                setTextColor(
                    when (step.state) {
                        "DONE" -> COLOR_INK
                        "CURRENT" -> COLOR_GOLD_DARK_INK
                        "FAILED" -> Color.WHITE
                        else -> COLOR_TEXT_MUTED
                    }
                )
                background = roundedDrawable(
                    when (step.state) {
                        "DONE" -> COLOR_EMERALD_BRIGHT
                        "CURRENT" -> COLOR_GOLD
                        "FAILED" -> COLOR_CORAL
                        else -> COLOR_SURFACE
                    },
                    11,
                )
            }, LinearLayout.LayoutParams(dp(22), dp(22)))
            addView(TextView(this@createWithdrawalTimelineSection).apply {
                text = withdrawalStepLabel(step.key, step.label)
                textSize = 13f
                typeface = if (step.state == "CURRENT" || step.state == "FAILED") Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                setTextColor(
                    when (step.state) {
                        "DONE", "CURRENT" -> COLOR_TEXT_PRIMARY
                        "FAILED" -> COLOR_CORAL
                        else -> COLOR_TEXT_MUTED
                    }
                )
                setPadding(dp(10), 0, 0, 0)
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        }
        addView(row)
    }
    if (request.status == "REJECTED") {
        if (request.failureReason.isNotBlank()) {
            addView(TextView(this@createWithdrawalTimelineSection).apply {
                text = "${t("withdrawal_failure_reason")}: ${request.failureReason}"
                textSize = 12f
                setTextColor(COLOR_CORAL)
                setPadding(0, dp(8), 0, 0)
            })
        }
        addView(TextView(this@createWithdrawalTimelineSection).apply {
            text = t("withdrawal_support")
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(COLOR_REWARD_ACTION_TEXT)
            background = primaryActionDrawable(14)
            isClickable = true
            minimumHeight = dp(42)
            setPadding(dp(12), dp(9), dp(12), dp(9))
            setOnClickListener { showWithdrawalSupportDialog(request) }
        }, matchParams(top = 10))
    }
}

internal fun DramaAppActivity.showWithdrawalTierDialog(
    wallet: RewardsApiClient.Wallet,
    tier: RewardsApiClient.WithdrawalTier,
) {
    if (tier.status == "PENDING_REVIEW" || tier.status == "PROCESSING" || tier.status == "PAID") {
        toast(withdrawalStatusText(tier.status))
        return
    }
    if (tier.eligible) {
        showBrandedChoiceDialog(
            title = t("withdraw"),
            message = formatCurrencyAmount(wallet, tier.amount, tier.amountUsdReference, includeUsdReference = false),
            primaryLabel = t("request_cashout"),
            onPrimary = { requestWithdrawalForTier(wallet, tier) },
            secondaryLabel = t("cancel"),
        )
        return
    }
    val detail = tier.missing.joinToString("\n") { item ->
        val progress = if (item.unit == "money") {
            formatCurrencyAmount(wallet, item.remainingMoney.ifBlank { item.remaining.toString() }, null, includeUsdReference = false)
        } else {
            "${item.current}/${item.target}"
        }
        "• ${qualificationLabel(item.key)}  $progress"
    }.ifBlank { t("withdrawal_no_tiers") }
    showBrandedChoiceDialog(
        title = t("withdrawal_qualification_title"),
        message = detail,
        primaryLabel = t("continue_earning"),
        onPrimary = {
            withdrawalPageShown = false
            walletPlayerReturnState = null
            activeTab = DramaAppActivity.MainTab.HOME
            renderActiveTab()
        },
        secondaryLabel = t("cancel"),
    )
}

internal fun DramaAppActivity.requestWithdrawalForTier(
    wallet: RewardsApiClient.Wallet,
    tier: RewardsApiClient.WithdrawalTier,
) {
    if (!isWithdrawalAccountLinked()) {
        toast(t("link_account_first"))
        return
    }
    recordUiAction("cashout_request", mapOf("tier_id" to tier.tierId, "amount" to tier.amount))
    rewardsApi.requestWithdrawal(
        userId = anonymousInstallationId(),
        threshold = tier.amount,
        tierId = tier.tierId,
        onSuccess = { result ->
            runOnUiThread {
                toast(t("withdrawal_submitted"))
                recordUiAction(
                    "cashout_request_confirmed",
                    mapOf("tier_id" to tier.tierId, "request_id" to result.optString("request_id")),
                )
                refreshRewardsSnapshot()
            }
        },
        onFailure = { message -> runOnUiThread { toast(message) } },
    )
}

private fun DramaAppActivity.showWithdrawalSupportDialog(request: RewardsApiClient.WithdrawalRequestState) {
    showBrandedChoiceDialog(
        title = t("withdrawal_support"),
        message = "${t("withdrawal_support_hint")}\n\n${request.requestId}",
        primaryLabel = t("withdrawal_support"),
        onPrimary = {
            runCatching {
                val intent = Intent(Intent.ACTION_SENDTO).apply {
                    data = Uri.parse("mailto:$WITHDRAWAL_SUPPORT_EMAIL")
                    putExtra(Intent.EXTRA_SUBJECT, "Cash-out ${request.requestId}")
                    putExtra(Intent.EXTRA_TEXT, "Request ID: ${request.requestId}\nStatus: ${request.status}")
                }
                startActivity(intent)
            }.onFailure { toast(t("withdrawal_support")) }
        },
        secondaryLabel = t("cancel"),
    )
}

/** Emits the funnel events the operations dashboard needs, once per page view or status change. */
internal fun DramaAppActivity.recordCashoutView(withdrawal: RewardsApiClient.Withdrawal) {
    recordUiAction(
        "cashout_view",
        mapOf(
            "tier_count" to withdrawal.tiers.size,
            "first_tier" to (withdrawal.tiers.firstOrNull()?.tierId ?: ""),
            "balance" to (rewardsSnapshot?.wallet?.cashWallet ?: ""),
            "missing" to withdrawal.qualification.count { !it.met },
        ),
    )
    val snapshot = rewardsSnapshot ?: return
    recordUiAction(
        "qualification_snapshot",
        mapOf(
            "account_age_hours" to (snapshot.withdrawal.qualification.firstOrNull { it.key == "account_age" }?.current ?: 0),
            "watched_episodes" to (snapshot.withdrawal.qualification.firstOrNull { it.key == "watched_episodes" }?.current ?: 0),
            "rewarded_ads" to (snapshot.withdrawal.qualification.firstOrNull { it.key == "rewarded_ads" }?.current ?: 0),
            "checkin_days" to (snapshot.withdrawal.qualification.firstOrNull { it.key == "checkin_days" }?.current ?: 0),
            "payment_account" to (snapshot.withdrawal.qualification.firstOrNull { it.key == "payment_account" }?.met ?: false),
        ),
    )
    withdrawal.activeRequest?.let { recordCashoutStatusOnce(it) }
    withdrawal.history.firstOrNull()?.let { recordCashoutStatusOnce(it) }
}

private fun DramaAppActivity.recordCashoutStatusOnce(request: RewardsApiClient.WithdrawalRequestState) {
    val terminal = when (request.status) {
        "PAID" -> "cashout_paid"
        "REJECTED" -> "cashout_failed"
        else -> return
    }
    val preferences = getSharedPreferences("rocket_cashout_events", android.content.Context.MODE_PRIVATE)
    val key = "cashout_event_${request.requestId}"
    if (preferences.getString(key, null) == terminal) return
    preferences.edit().putString(key, terminal).apply()
    recordUiAction(terminal, mapOf("request_id" to request.requestId, "tier_id" to request.tierId))
}

private fun DramaAppActivity.withdrawalSectionTitle(text: String): TextView = TextView(this).apply {
    this.text = text
    textSize = 15f
    typeface = Typeface.DEFAULT_BOLD
    setTextColor(COLOR_TEXT_PRIMARY)
}

private fun DramaAppActivity.withdrawalStatusText(status: String): String = when (status) {
    "AVAILABLE" -> t("withdrawal_status_available")
    "PENDING_REVIEW" -> t("withdrawal_status_pending")
    "PROCESSING" -> t("withdrawal_status_processing")
    "PAID" -> t("withdrawal_status_paid")
    "REJECTED" -> t("withdrawal_status_rejected")
    else -> t("withdrawal_status_locked")
}

private fun DramaAppActivity.withdrawalStepLabel(key: String, fallback: String): String = when (key) {
    "submitted" -> t("withdrawal_progress_submitted")
    "reviewing" -> t("withdrawal_progress_review")
    "paying" -> t("withdrawal_status_processing")
    "paid" -> t("withdrawal_status_paid")
    "failed" -> t("withdrawal_status_rejected")
    else -> fallback
}

private fun DramaAppActivity.qualificationLabel(key: String): String = when (key) {
    "account_age" -> t("withdrawal_qual_account_age")
    "watched_episodes" -> t("withdrawal_qual_watched")
    "rewarded_ads" -> t("withdrawal_qual_ads")
    "checkin_days" -> t("withdrawal_qual_checkins")
    "payment_account" -> t("withdrawal_qual_account")
    "balance" -> t("withdrawal_qual_balance")
    else -> key
}

private fun DramaAppActivity.qualificationProgressText(
    wallet: RewardsApiClient.Wallet,
    item: RewardsApiClient.WithdrawalQualificationItem,
): String {
    if (item.met) return "${item.current}/${item.target}"
    if (item.unit == "money") {
        val remaining = item.remainingMoney.ifBlank { item.remaining.toString() }
        return formatCurrencyAmount(wallet, remaining, null, includeUsdReference = false)
    }
    if (item.unit == "account") return t("link_account")
    return "${item.current}/${item.target} · ${t("withdrawal_remaining", item.remaining)}"
}
