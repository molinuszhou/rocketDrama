package com.dramaflow.app.presentation

import android.app.AlertDialog
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.view.WindowInsetsControllerCompat
import com.dramaflow.app.R
import com.dramaflow.app.local.LocalDrama
import com.dramaflow.app.presentation.DramaAppActivity.MainTab
import com.dramaflow.app.rewards.RewardsApiClient
import java.math.BigDecimal
import java.text.NumberFormat
import java.util.Locale

/** A short-lived in-app navigation target; durable process-death recovery remains separate. */
internal data class WalletPlayerReturnState(
    val drama: LocalDrama,
    val episodeIndex: Int,
    val positionSeconds: Int,
)

internal fun DramaAppActivity.showWithdrawalPage(wallet: RewardsApiClient.Wallet) {
    if (!withdrawalPageShown) {
        walletPlayerReturnState = captureWalletPlayerReturnState()
    }
    withdrawalPageShown = true
    rewardsSnapshot?.withdrawal?.let { recordCashoutView(it) }
    if (playerShown) releasePlayer()
    if (sdkPlayerShown) dismissSdkDramaPlayerIfShown()
    playerShown = false
    window.statusBarColor = COLOR_BACKGROUND
    WindowInsetsControllerCompat(window, root).apply {
        isAppearanceLightStatusBars = false
        isAppearanceLightNavigationBars = false
    }
    gemBalanceAnchor = null
    gemBalanceLabel = null
    cashBalanceLabel = null
    exitImmersivePlayerMode()
    val page = ScrollView(this).apply {
        background = pageCanvasDrawable()
        isFillViewport = true
        addView(createWithdrawalPage(wallet))
    }
    root.removeAllViews()
    root.addView(page, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
}

private fun DramaAppActivity.captureWalletPlayerReturnState(): WalletPlayerReturnState? {
    if ((!playerShown && !sdkPlayerShown) || sdkDiscoverPreviewActive) return null
    val drama = selectedDrama ?: return null
    val livePositionSeconds = (exoPlayer?.currentPosition?.div(1_000L)?.toInt() ?: 0).coerceAtLeast(0)
    return WalletPlayerReturnState(
        drama = drama,
        episodeIndex = currentEpisodeIndex.coerceIn(0, drama.episodes.lastIndex.coerceAtLeast(0)),
        positionSeconds = maxOf(playerProgressSeconds, livePositionSeconds).coerceAtLeast(0),
    )
}

/** Restores the exact player source only for a wallet page opened from an active player. */
internal fun DramaAppActivity.returnFromWithdrawalPage() {
    withdrawalPageShown = false
    val returnState = walletPlayerReturnState
    walletPlayerReturnState = null
    if (returnState == null) {
        renderActiveTab()
        return
    }
    logStatus("钱包返回：恢复播放器 ${returnState.drama.id} #${returnState.episodeIndex + 1}")
    showPlayer(returnState.drama, returnState.episodeIndex, returnState.positionSeconds)
}

internal fun DramaAppActivity.isWithdrawalAccountLinked(): Boolean =
    rewardsSnapshot?.withdrawal?.accountLinked
        ?: getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE).getBoolean("withdrawal_account_linked", false)

internal fun DramaAppActivity.selectedWithdrawalProvider(): String =
    rewardsSnapshot?.withdrawal?.accountProvider?.takeIf { it.isNotBlank() }?.uppercase(Locale.ROOT)
        ?: getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE).getString("withdrawal_provider", "PAYPAL")
        ?: "PAYPAL"

internal fun DramaAppActivity.createWithdrawalPage(wallet: RewardsApiClient.Wallet): View = LinearLayout(this).apply {
    orientation = LinearLayout.VERTICAL
    setPadding(dp(16), dp(20), dp(16), dp(36))

    // Top bar
    val headerLinkButton = TextView(this@createWithdrawalPage).apply {
        text = if (isWithdrawalAccountLinked()) t("linked") else t("link_account")
        textSize = 12f
        typeface = Typeface.DEFAULT_BOLD
        gravity = Gravity.CENTER
        maxLines = 1
        minimumHeight = dp(38)
        setTextColor(if (isWithdrawalAccountLinked()) COLOR_EMERALD_BRIGHT else COLOR_TEXT_PRIMARY)
        background = roundedDrawable(if (isWithdrawalAccountLinked()) COLOR_EMERALD_SURFACE else COLOR_SURFACE, 12).apply {
            setStroke(dp(1), if (isWithdrawalAccountLinked()) COLOR_EMERALD_STROKE else COLOR_CARD_STROKE)
        }
        setPadding(dp(12), dp(6), dp(12), dp(6))
        isClickable = true
        setOnClickListener { showWithdrawalAccountDialog(this) }
    }
    addView(LinearLayout(this@createWithdrawalPage).apply {
        gravity = Gravity.CENTER_VERTICAL
        addView(ImageView(this@createWithdrawalPage).apply {
            setImageResource(R.drawable.ic_arrow_back)
            imageTintList = ColorStateList.valueOf(COLOR_TEXT_PRIMARY)
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            setPadding(dp(6), dp(6), dp(6), dp(6))
            background = roundedDrawable(COLOR_CARD, 14).apply { setStroke(dp(1), COLOR_CARD_STROKE) }
            isClickable = true
            contentDescription = t("back")
            setOnClickListener { onBackPressedDispatcher.onBackPressed() }
        }, LinearLayout.LayoutParams(dp(40), dp(40)))
        addView(TextView(this@createWithdrawalPage).apply {
            text = t("wallet")
            textSize = 22f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(COLOR_TEXT_PRIMARY)
            setPadding(dp(12), 0, dp(8), 0)
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        addView(headerLinkButton, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    }, matchParams(bottom = 14))

    val snapshot = rewardsSnapshot
    val targetProgress = MarketFormatting.withdrawalTargetProgress(snapshot)

    // Module 1: Financial Wallet Balance Card (Carbon-Graphite luxury card, emerald balance accent)
    addView(LinearLayout(this@createWithdrawalPage).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(18), dp(18), dp(18), dp(16))
        background = rewardVisualSurface(0xFF202430.toInt(), 0xFF151820.toInt(), 0xFF323848.toInt(), 22)
        val balanceRow = LinearLayout(this@createWithdrawalPage).apply { gravity = Gravity.CENTER_VERTICAL }
        balanceRow.addView(LinearLayout(this@createWithdrawalPage).apply {
            orientation = LinearLayout.VERTICAL
            addView(TextView(this@createWithdrawalPage).apply {
                text = t("wallet_balance")
                textSize = 13f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(COLOR_TEXT_MUTED)
            })
            // Single-line auto-sizing keeps long IDR balances like Rp1.230.000 crisp and intact.
            addView(TextView(this@createWithdrawalPage).apply {
                text = formatWalletTotal(wallet, includeUsdReference = false)
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(COLOR_EMERALD_BRIGHT)
                setPadding(0, dp(4), 0, 0)
                maxLines = 1
                minimumHeight = dp(48)
                ellipsize = TextUtils.TruncateAt.END
                includeFontPadding = false
                letterSpacing = -0.02f
                setAutoSizeTextTypeUniformWithConfiguration(20, 38, 1, TypedValue.COMPLEX_UNIT_SP)
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(48)))
            addView(TextView(this@createWithdrawalPage).apply {
                text = t("wallet_available_inline", formatCurrencyAmount(wallet, wallet.availableBalance, wallet.availableBalanceUsdReference, includeUsdReference = false))
                textSize = 12f
                setTextColor(COLOR_TEXT_MUTED)
                setPadding(0, dp(2), 0, 0)
            })
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        balanceRow.addView(ImageView(this@createWithdrawalPage).apply {
            setImageResource(R.drawable.wallet_money)
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            imageTintList = null
            contentDescription = t("wallet")
        }, LinearLayout.LayoutParams(dp(74), dp(74)).apply { marginStart = dp(8) })
        addView(balanceRow, matchParams(bottom = 12))

        if (targetProgress != null) {
            addView(createRewardVisualProgress(targetProgress.percent, 100, COLOR_ACCENT, COLOR_EMERALD_BRIGHT, 6), matchParams(bottom = 6))
            val targetStr = formatCurrencyAmount(wallet, targetProgress.target.toPlainString(), null, includeUsdReference = false)
            val remainStr = formatCurrencyAmount(wallet, targetProgress.remaining.toPlainString(), null, includeUsdReference = false)
            addView(TextView(this@createWithdrawalPage).apply {
                text = when {
                    !targetProgress.enabled -> t("goal_progress_preview", targetProgress.percent, targetStr)
                    targetProgress.reached -> t("goal_progress_reached", targetStr)
                    else -> t("goal_progress_remaining", remainStr, targetStr)
                }
                textSize = 12f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(if (targetProgress.reached && targetProgress.enabled) COLOR_GOLD else COLOR_TEXT_MUTED)
            }, matchParams(bottom = 12))
        }

        val extraCashButton = TextView(this@createWithdrawalPage).apply {
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(COLOR_REWARD_ACTION_TEXT)
            background = primaryActionDrawable(14)
            contentDescription = t("earn_extra_cash")
            minimumHeight = dp(46)
            setPadding(dp(12), dp(10), dp(12), dp(10))
        }
        walletChargeButtons.add(extraCashButton)
        updateWalletChargeButton(extraCashButton)
        addView(extraCashButton, matchParams())
    }, matchParams(bottom = 14))

    // Module 2: Payout Method Trust Card (front-and-center payment channels)
    addView(createPayoutMethodsTrustCard(headerLinkButton), matchParams(bottom = 14))

    // Module 3 & 4: Withdrawal Tiers Grid, Qualification Checklist & Timeline
    val withdrawal = snapshot?.withdrawal
    if (withdrawal == null) {
        addView(createInlineNotice(t("withdrawal_no_tiers")), matchParams(bottom = 14))
    } else {
        addView(createWithdrawalTierSection(wallet, withdrawal), matchParams(bottom = 14))
        addView(createWithdrawalQualificationSection(wallet, withdrawal), matchParams(bottom = 14))
        if (withdrawal.activeRequest != null || withdrawal.history.isNotEmpty()) {
            addView(createWithdrawalTimelineSection(wallet, withdrawal), matchParams(bottom = 14))
        }
    }

    // Secondary navigation CTA back to dramas
    addView(createRewardVisualLink(t("cashout_watch_action")) {
        withdrawalPageShown = false
        walletPlayerReturnState = null
        activeTab = MainTab.HOME
        renderActiveTab()
    }, matchParams(top = 4))
}

/** Surfacing supported payout providers directly builds withdrawal trust before requesting cash-out. */
private fun DramaAppActivity.createPayoutMethodsTrustCard(linkButton: TextView): View = LinearLayout(this).apply {
    orientation = LinearLayout.VERTICAL
    setPadding(dp(16), dp(14), dp(16), dp(14))
    background = rocketRewardCardDrawable(20)

    val linked = isWithdrawalAccountLinked()
    val currentProvider = selectedWithdrawalProvider()

    addView(LinearLayout(this@createPayoutMethodsTrustCard).apply {
        gravity = Gravity.CENTER_VERTICAL
        addView(TextView(this@createPayoutMethodsTrustCard).apply {
            text = t("withdrawal_provider_select")
            textSize = 15f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(COLOR_TEXT_PRIMARY)
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        addView(TextView(this@createPayoutMethodsTrustCard).apply {
            text = if (linked) "✓ ${t("linked")}" else t("link_account")
            textSize = 11f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(if (linked) COLOR_EMERALD_BRIGHT else COLOR_TEXT_MUTED)
        })
    }, matchParams(bottom = 10))

    val providers = listOf(
        Triple("PAYPAL", R.drawable.ic_withdraw_paypal, 0xFF2276D2.toInt()),
        Triple("STRIPE", R.drawable.ic_withdraw_stripe, 0xFF6755D6.toInt()),
        Triple("LINK", R.drawable.ic_withdraw_link, COLOR_ACCENT),
    )
    val row = LinearLayout(this@createPayoutMethodsTrustCard).apply {
        orientation = LinearLayout.HORIZONTAL
    }
    providers.forEachIndexed { index, (provider, iconRes, badgeColor) ->
        val selected = linked && provider == currentProvider
        val tile = LinearLayout(this@createPayoutMethodsTrustCard).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(8), dp(10), dp(8), dp(10))
            background = roundedDrawable(if (selected) COLOR_EMERALD_SURFACE else COLOR_SURFACE, 14).apply {
                setStroke(dp(if (selected) 2 else 1), if (selected) COLOR_EMERALD_BRIGHT else COLOR_CARD_STROKE)
            }
            isClickable = true
            isFocusable = true
            setOnClickListener { showWithdrawalAccountInput(provider, linkButton) }
            addView(ImageView(this@createPayoutMethodsTrustCard).apply {
                setImageResource(iconRes)
                scaleType = ImageView.ScaleType.CENTER_INSIDE
                setPadding(dp(7), dp(7), dp(7), dp(7))
                background = roundedDrawable(badgeColor, 12)
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            }, LinearLayout.LayoutParams(dp(34), dp(34)))
            addView(TextView(this@createPayoutMethodsTrustCard).apply {
                text = provider.lowercase(Locale.ROOT).replaceFirstChar(Char::titlecase)
                textSize = 12f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                setTextColor(if (selected) COLOR_EMERALD_BRIGHT else COLOR_TEXT_PRIMARY)
                setPadding(0, dp(6), 0, 0)
            }, matchParams())
        }
        row.addView(tile, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
            if (index > 0) marginStart = dp(8)
        })
    }
    addView(row, matchParams())
}

internal fun DramaAppActivity.showWithdrawalAccountDialog(linkButton: TextView) {
    val providers = listOf(
        Triple("PAYPAL", R.drawable.ic_withdraw_paypal, 0xFF2276D2.toInt()),
        Triple("STRIPE", R.drawable.ic_withdraw_stripe, 0xFF6755D6.toInt()),
        Triple("LINK", R.drawable.ic_withdraw_link, COLOR_ACCENT),
    )
    val selected = selectedWithdrawalProvider()
    val dialog = AlertDialog.Builder(this).create()
    val card = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(22), dp(22), dp(22), dp(18))
        background = rewardVisualSurface(COLOR_CARD, COLOR_BACKGROUND, COLOR_CARD_STROKE, 24)
        addView(TextView(this@showWithdrawalAccountDialog).apply {
            text = t("withdrawal_provider_select")
            textSize = 20f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(COLOR_TEXT_PRIMARY)
        })
        addView(TextView(this@showWithdrawalAccountDialog).apply {
            text = t("withdrawal_provider_hint")
            textSize = 13f
            setTextColor(COLOR_TEXT_MUTED)
            setPadding(0, dp(6), 0, dp(14))
        })
    }
    providers.forEachIndexed { index, (provider, iconRes, color) ->
        card.addView(LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(10), dp(12), dp(10))
            background = roundedDrawable(if (provider == selected) COLOR_EMERALD_SURFACE else COLOR_SURFACE, 16).apply {
                setStroke(dp(1), if (provider == selected) COLOR_EMERALD_BRIGHT else COLOR_CARD_STROKE)
            }
            isClickable = true
            addView(ImageView(this@showWithdrawalAccountDialog).apply {
                setImageResource(iconRes)
                scaleType = ImageView.ScaleType.CENTER_INSIDE
                setPadding(dp(7), dp(7), dp(7), dp(7))
                contentDescription = provider.lowercase(Locale.ROOT).replaceFirstChar(Char::titlecase)
                background = roundedDrawable(color, 13)
            }, LinearLayout.LayoutParams(dp(38), dp(38)))
            addView(LinearLayout(this@showWithdrawalAccountDialog).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(12), 0, 0, 0)
                addView(TextView(this@showWithdrawalAccountDialog).apply { text = provider.lowercase(Locale.ROOT).replaceFirstChar(Char::titlecase); textSize = 15f; typeface = Typeface.DEFAULT_BOLD; setTextColor(COLOR_TEXT_PRIMARY) })
                addView(TextView(this@showWithdrawalAccountDialog).apply { text = t("withdrawal_account"); textSize = 11f; setTextColor(COLOR_TEXT_MUTED) })
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            addView(TextView(this@showWithdrawalAccountDialog).apply { text = if (provider == selected) "✓" else "›"; textSize = 18f; typeface = Typeface.DEFAULT_BOLD; setTextColor(if (provider == selected) COLOR_EMERALD_BRIGHT else COLOR_TEXT_MUTED) })
            setOnClickListener {
                dialog.dismiss()
                showWithdrawalAccountInput(provider, linkButton)
            }
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { if (index > 0) topMargin = dp(8) })
    }
    card.addView(TextView(this).apply {
        text = t("cancel")
        textSize = 14f
        typeface = Typeface.DEFAULT_BOLD
        gravity = Gravity.CENTER
        setTextColor(COLOR_TEXT_PRIMARY)
        background = roundedDrawable(COLOR_SURFACE, 16)
        isClickable = true
        minimumHeight = dp(44)
        setPadding(dp(12), dp(10), dp(12), dp(10))
        setOnClickListener { dialog.dismiss() }
    }, matchParams(top = 14))
    dialog.setView(card)
    dialog.show()
    dialog.window?.apply {
        setBackgroundDrawable(android.graphics.drawable.ColorDrawable(Color.TRANSPARENT))
        setLayout((resources.displayMetrics.widthPixels * 0.90f).toInt(), ViewGroup.LayoutParams.WRAP_CONTENT)
    }
}

private fun DramaAppActivity.showWithdrawalAccountInput(provider: String, linkButton: TextView) {
    val input = EditText(this).apply {
        hint = t("withdrawal_account_hint")
        setSingleLine(true)
        setTextColor(COLOR_TEXT_PRIMARY)
    }
    var dialog: AlertDialog? = null
    dialog = showBrandedInputDialog(
        title = t("withdrawal_account"),
        message = t("withdrawal_account_for", provider.lowercase(Locale.ROOT).replaceFirstChar(Char::titlecase)),
        input = input,
        primaryLabel = t("save"),
        onPrimary = { account ->
            rewardsApi.saveWithdrawalAccount(anonymousInstallationId(), provider, account, onSuccess = {
                getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE).edit().putBoolean("withdrawal_account_linked", true).putString("withdrawal_provider", provider).apply()
                runOnUiThread {
                    dialog?.dismiss()
                    linkButton.text = t("linked")
                    toast(t("withdrawal_account_saved"))
                    rewardsSnapshot?.wallet?.let(::showWithdrawalPage)
                }
            }, onFailure = { message -> runOnUiThread { toast(message) } })
        },
    )
}

internal fun DramaAppActivity.formatCurrencyAmount(wallet: RewardsApiClient.Wallet, amount: String, usdReference: String? = null, includeUsdReference: Boolean = false): String {
    val fractionDigits = wallet.currency.fractionDigits.coerceIn(0, 6)
    val locale = when (wallet.currency.code) {
        "BRL" -> Locale("pt", "BR")
        "IDR" -> Locale("id", "ID")
        else -> Locale.US
    }
    val formatter = NumberFormat.getNumberInstance(locale).apply {
        minimumFractionDigits = fractionDigits
        maximumFractionDigits = fractionDigits
    }
    val numeric = amount.toBigDecimalOrNull() ?: BigDecimal.ZERO
    return "${wallet.currency.symbol}${formatter.format(numeric)}"
}

internal fun DramaAppActivity.formatWalletTotal(wallet: RewardsApiClient.Wallet, includeUsdReference: Boolean = false): String {
    if (wallet.cashMode) {
        return formatCurrencyAmount(wallet, wallet.cashWallet, wallet.cashWalletUsdReference, includeUsdReference)
    }
    val total = (wallet.cashWallet.toBigDecimalOrNull() ?: BigDecimal.ZERO) +
        (wallet.availableBalance.toBigDecimalOrNull() ?: BigDecimal.ZERO)
    val usdTotal = (wallet.cashWalletUsdReference.toBigDecimalOrNull() ?: BigDecimal.ZERO) +
        (wallet.availableBalanceUsdReference.toBigDecimalOrNull() ?: BigDecimal.ZERO)
    return formatCurrencyAmount(wallet, total.toPlainString(), usdTotal.toPlainString(), includeUsdReference)
}

internal fun DramaAppActivity.showCashoutEligibilityNotice() {
    val wallet = rewardsSnapshot?.wallet
    val withdrawal = rewardsSnapshot?.withdrawal
    val threshold = withdrawal?.threshold?.toBigDecimalOrNull() ?: BigDecimal.ZERO
    val balance = wallet?.cashWallet?.toBigDecimalOrNull() ?: BigDecimal.ZERO
    val dynamicReason = if (wallet != null && threshold > BigDecimal.ZERO && balance < threshold) {
        t("cashout_threshold_notice", formatCurrencyAmount(wallet, threshold.toPlainString(), null, false))
    } else {
        withdrawal?.reason?.takeIf { it.isNotBlank() } ?: t("cashout_minimum_notice")
    }
    showBrandedChoiceDialog(t("request_cashout"), dynamicReason, t("done"))
}
