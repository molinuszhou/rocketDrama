package com.dramaflow.app.presentation

import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import com.dramaflow.app.rewards.RewardsApiClient
import java.math.BigDecimal
import java.math.RoundingMode

/** Placeholder mailbox for cash-out support; confirm before the first production build. */
private const val WITHDRAWAL_SUPPORT_EMAIL = "support@xuanfeather.com"

/**
 * Renders the server-issued cash-out tiers. The client deliberately keeps no multiplier
 * ladder: amount, status and missing qualifications all come from the Rewards service.
 */
internal fun DramaAppActivity.createWithdrawalTierSection(
    wallet: RewardsApiClient.Wallet,
    withdrawal: RewardsApiClient.Withdrawal,
): View = LinearLayout(this).apply {
    orientation = LinearLayout.VERTICAL
    addView(withdrawalSectionTitle(t("withdrawal_tiers_title")), matchParams(bottom = 8))
    if (withdrawal.tiers.isEmpty()) {
        addView(TextView(this@createWithdrawalTierSection).apply {
            text = t("withdrawal_no_tiers")
            textSize = 13f
            setTextColor(COLOR_TEXT_MUTED)
        }, matchParams(bottom = 8))
        return@apply
    }
    withdrawal.tiers.forEach { tier ->
        addView(createWithdrawalTierCard(wallet, tier), matchParams(bottom = 8))
    }
}

private fun DramaAppActivity.createWithdrawalTierCard(
    wallet: RewardsApiClient.Wallet,
    tier: RewardsApiClient.WithdrawalTier,
): View = LinearLayout(this).apply {
    orientation = LinearLayout.VERTICAL
    setPadding(dp(14), dp(12), dp(14), dp(12))
    background = roundedDrawable(if (tier.eligible) 0x2ED7F75B else 0x16FFFFFF, 16)
    val header = LinearLayout(this@createWithdrawalTierCard).apply { gravity = Gravity.CENTER_VERTICAL }
    header.addView(TextView(this@createWithdrawalTierCard).apply {
        text = formatCurrencyAmount(wallet, tier.amount, tier.amountUsdReference, includeUsdReference = false)
        textSize = 21f
        typeface = Typeface.DEFAULT_BOLD
        setTextColor(if (tier.eligible) COLOR_SUNSET else Color.WHITE)
        maxLines = 1
        // IDR/BRL amounts are longer than the USD copy the mock used; shrink instead
        // of ellipsizing a real cash figure next to the status chip.
        setAutoSizeTextTypeUniformWithConfiguration(13, 21, 1, TypedValue.COMPLEX_UNIT_SP)
        ellipsize = android.text.TextUtils.TruncateAt.END
    }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
    header.addView(TextView(this@createWithdrawalTierCard).apply {
        text = withdrawalStatusText(tier.status)
        textSize = 11f
        typeface = Typeface.DEFAULT_BOLD
        gravity = Gravity.CENTER
        setTextColor(if (tier.eligible) COLOR_REWARD_ACTION_TEXT else COLOR_TEXT_MUTED)
        background = if (tier.eligible) primaryActionDrawable() else roundedDrawable(0x22FFFFFF, 10)
        setPadding(dp(8), dp(3), dp(8), dp(3))
    })
    addView(header)

    val amount = tier.amount.toBigDecimalOrNull() ?: BigDecimal.ZERO
    val balance = wallet.cashWallet.toBigDecimalOrNull() ?: BigDecimal.ZERO
    val percent = if (amount.signum() > 0) {
        balance.multiply(BigDecimal(100)).divide(amount, 0, RoundingMode.DOWN).toInt().coerceIn(0, 100)
    } else 0
    addView(ProgressBar(this@createWithdrawalTierCard, null, android.R.attr.progressBarStyleHorizontal).apply {
        max = 100
        progress = percent
        progressTintList = ColorStateList.valueOf(if (tier.eligible) COLOR_SUNSET else COLOR_ACCENT)
        backgroundTintList = ColorStateList.valueOf(0x33FFFFFF)
    }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(5)).apply { topMargin = dp(8) })

    val unmet = tier.missing.filter { it.key != "balance" }
    if (unmet.isNotEmpty()) {
        addView(TextView(this@createWithdrawalTierCard).apply {
            text = unmet.joinToString(" · ") { "${qualificationLabel(it.key)} ${it.current}/${it.target}" }
            textSize = 12f
            setTextColor(COLOR_TEXT_MUTED)
            setPadding(0, dp(6), 0, 0)
        })
    }

    val inFlight = tier.status == "PENDING_REVIEW" || tier.status == "PROCESSING"
    addView(TextView(this@createWithdrawalTierCard).apply {
        text = when {
            inFlight -> withdrawalStatusText(tier.status)
            tier.status == "PAID" -> t("withdrawal_status_paid")
            tier.eligible -> t("withdraw")
            else -> t("continue_earning")
        }
        textSize = 13f
        typeface = Typeface.DEFAULT_BOLD
        gravity = Gravity.CENTER
        includeFontPadding = false
        setTextColor(if (tier.eligible && !inFlight) COLOR_REWARD_ACTION_TEXT else Color.WHITE)
        background = if (tier.eligible && !inFlight) primaryActionDrawable() else roundedDrawable(0x26FFFFFF, 12)
        minimumHeight = dp(40)
        setPadding(dp(10), dp(8), dp(10), dp(8))
        isClickable = true
        setOnClickListener { showWithdrawalTierDialog(wallet, tier) }
    }, matchParams(top = 10))
}

internal fun DramaAppActivity.createWithdrawalQualificationSection(
    wallet: RewardsApiClient.Wallet,
    withdrawal: RewardsApiClient.Withdrawal,
): View = LinearLayout(this).apply {
    orientation = LinearLayout.VERTICAL
    addView(withdrawalSectionTitle(t("withdrawal_qualification_title")), matchParams(bottom = 8))
    if (withdrawal.qualification.isEmpty()) return@apply
    withdrawal.qualification.forEach { item ->
        val row = LinearLayout(this@createWithdrawalQualificationSection).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(9), dp(12), dp(9))
            background = roundedDrawable(0x14FFFFFF, 12)
            addView(TextView(this@createWithdrawalQualificationSection).apply {
                text = if (item.met) "✓" else "○"
                textSize = 15f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                setTextColor(if (item.met) COLOR_ACCENT else COLOR_TEXT_MUTED)
            }, LinearLayout.LayoutParams(dp(24), ViewGroup.LayoutParams.WRAP_CONTENT))
            addView(LinearLayout(this@createWithdrawalQualificationSection).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(8), 0, 0, 0)
                addView(TextView(this@createWithdrawalQualificationSection).apply {
                    text = qualificationLabel(item.key)
                    textSize = 13f
                    typeface = Typeface.DEFAULT_BOLD
                    setTextColor(COLOR_TEXT_PRIMARY)
                })
                addView(TextView(this@createWithdrawalQualificationSection).apply {
                    text = qualificationProgressText(wallet, item)
                    textSize = 11f
                    setTextColor(if (item.met) COLOR_ACCENT else COLOR_TEXT_MUTED)
                })
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        }
        addView(row, matchParams(bottom = 6))
    }
}

/** Shows the latest request as a five-stage timeline with failure reason and a support route. */
internal fun DramaAppActivity.createWithdrawalTimelineSection(
    wallet: RewardsApiClient.Wallet,
    withdrawal: RewardsApiClient.Withdrawal,
): View = LinearLayout(this).apply {
    orientation = LinearLayout.VERTICAL
    val request = withdrawal.activeRequest ?: withdrawal.history.firstOrNull() ?: return@apply
    addView(withdrawalSectionTitle(t("withdrawal_timeline_title")), matchParams(bottom = 8))
    addView(LinearLayout(this@createWithdrawalTimelineSection).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(14), dp(12), dp(14), dp(12))
        background = roundedDrawable(0x16FFFFFF, 16)
        addView(TextView(this@createWithdrawalTimelineSection).apply {
            text = formatCurrencyAmount(wallet, request.amount, null, includeUsdReference = false)
            textSize = 20f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
        }, matchParams(bottom = 8))
        request.timeline.forEach { step ->
            val row = LinearLayout(this@createWithdrawalTimelineSection).apply {
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, dp(4), 0, dp(4))
                addView(TextView(this@createWithdrawalTimelineSection).apply {
                    text = when (step.state) {
                        "DONE" -> "✓"
                        "CURRENT" -> "•"
                        "FAILED" -> "!"
                        else -> "○"
                    }
                    textSize = 14f
                    typeface = Typeface.DEFAULT_BOLD
                    gravity = Gravity.CENTER
                    setTextColor(
                        when (step.state) {
                            "DONE" -> COLOR_ACCENT
                            "CURRENT" -> COLOR_SUNSET
                            "FAILED" -> COLOR_SUNSET
                            else -> COLOR_TEXT_MUTED
                        }
                    )
                }, LinearLayout.LayoutParams(dp(22), ViewGroup.LayoutParams.WRAP_CONTENT))
                addView(TextView(this@createWithdrawalTimelineSection).apply {
                    text = withdrawalStepLabel(step.key, step.label)
                    textSize = 13f
                    typeface = if (step.state == "CURRENT" || step.state == "FAILED") Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                    setTextColor(
                        when (step.state) {
                            "DONE", "CURRENT" -> COLOR_TEXT_PRIMARY
                            "FAILED" -> COLOR_SUNSET
                            else -> COLOR_TEXT_MUTED
                        }
                    )
                    setPadding(dp(8), 0, 0, 0)
                }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            }
            addView(row)
        }
        if (request.status == "REJECTED") {
            if (request.failureReason.isNotBlank()) {
                addView(TextView(this@createWithdrawalTimelineSection).apply {
                    text = "${t("withdrawal_failure_reason")}: ${request.failureReason}"
                    textSize = 12f
                    setTextColor(COLOR_SUNSET)
                    setPadding(0, dp(8), 0, 0)
                })
            }
            addView(TextView(this@createWithdrawalTimelineSection).apply {
                text = t("withdrawal_support")
                textSize = 13f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                setTextColor(COLOR_REWARD_ACTION_TEXT)
                background = primaryActionDrawable()
                isClickable = true
                minimumHeight = dp(40)
                setPadding(dp(12), dp(9), dp(12), dp(9))
                setOnClickListener { showWithdrawalSupportDialog(request) }
            }, matchParams(top = 10))
        }
    })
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
    textSize = 16f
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
