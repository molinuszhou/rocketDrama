package com.dramaflow.app.presentation

import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.animation.AccelerateDecelerateInterpolator
import android.view.animation.LinearInterpolator
import android.view.WindowManager
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.fragment.app.FragmentActivity
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.datasource.HttpDataSource
import androidx.media3.ui.PlayerView
import coil.load
import coil.imageLoader
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.dramaflow.app.BuildConfig
import com.dramaflow.app.R
import com.dramaflow.app.presentation.DramaAppActivity.MainTab
import com.dramaflow.app.i18n.AppLanguage
import com.dramaflow.app.ads.AdConsent
import com.dramaflow.app.ads.AdConsentStore
import com.dramaflow.app.ads.TopOnAdsManager
import com.dramaflow.app.ads.TopOnSettings
import com.dramaflow.app.content.ShortDramaSdkManager
import com.dramaflow.app.local.LocalDrama
import com.dramaflow.app.local.LocalEpisode
import com.dramaflow.app.rewards.RewardsApiClient
import java.text.NumberFormat
import java.util.Locale
import java.util.UUID
import kotlin.random.Random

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

internal fun DramaAppActivity.createWithdrawalPage(wallet: RewardsApiClient.Wallet): View = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(18), dp(56), dp(18), dp(34))
        addView(LinearLayout(this@createWithdrawalPage).apply {
            gravity = Gravity.CENTER_VERTICAL
            addView(ImageView(this@createWithdrawalPage).apply {
                setImageResource(R.drawable.ic_arrow_back); imageTintList = ColorStateList.valueOf(COLOR_TEXT_PRIMARY); scaleType = ImageView.ScaleType.CENTER_INSIDE
                setPadding(0, 0, dp(14), 0); isClickable = true; contentDescription = t("back")
                setOnClickListener { onBackPressedDispatcher.onBackPressed() }
            }, LinearLayout.LayoutParams(dp(40), dp(40)))
            addView(TextView(this@createWithdrawalPage).apply {
                text = t("wallet"); textSize = 25f; typeface = Typeface.DEFAULT_BOLD; setTextColor(COLOR_TEXT_PRIMARY)
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            addView(TextView(this@createWithdrawalPage).apply {
                text = if (isWithdrawalAccountLinked()) t("linked") else t("link_account")
                textSize = 12f; typeface = Typeface.DEFAULT_BOLD; gravity = Gravity.CENTER
                maxLines = 1
                minimumHeight = dp(40)
                setTextColor(COLOR_SUNSET); setPadding(dp(8), dp(8), dp(8), dp(8)); isClickable = true
                setOnClickListener { showWithdrawalAccountDialog(this) }
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }, matchParams(bottom = 16))
        addView(LinearLayout(this@createWithdrawalPage).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(22), dp(20), dp(22), dp(20))
            background = gradientDrawable(intArrayOf(COLOR_BACKGROUND, COLOR_CARD, COLOR_BACKGROUND), 24)
            val balanceRow = LinearLayout(this@createWithdrawalPage).apply { gravity = Gravity.CENTER_VERTICAL }
            balanceRow.addView(LinearLayout(this@createWithdrawalPage).apply {
                orientation = LinearLayout.VERTICAL
                addView(TextView(this@createWithdrawalPage).apply { text = t("wallet_balance"); textSize = 14f; setTextColor(0xCCFFFFFF.toInt()) })
                // Keep the same one-line, auto-sizing balance treatment used by Reward Center.
                // This is essential for 0-decimal currencies such as IDR: wrapping a value like
                // Rp1.230.000 makes the wallet header look like two separate balances.
                addView(TextView(this@createWithdrawalPage).apply {
                    text = formatWalletTotal(wallet, includeUsdReference = false)
                    textSize = 38f
                    typeface = Typeface.DEFAULT_BOLD
                    setTextColor(Color.WHITE)
                    setPadding(0, dp(5), 0, 0)
                    maxLines = 1
                    minimumHeight = dp(52)
                    ellipsize = android.text.TextUtils.TruncateAt.END
                    includeFontPadding = false
                    letterSpacing = -0.02f
                    setAutoSizeTextTypeUniformWithConfiguration(22, 38, 1, android.util.TypedValue.COMPLEX_UNIT_SP)
                }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            balanceRow.addView(ImageView(this@createWithdrawalPage).apply {
                setImageResource(R.drawable.ic_rocket_wallet); scaleType = ImageView.ScaleType.CENTER_INSIDE; contentDescription = t("wallet")
            }, LinearLayout.LayoutParams(dp(76), dp(76)))
            addView(balanceRow, matchParams(bottom = 16))
            val extraCashButton = TextView(this@createWithdrawalPage).apply {
                textSize = 14f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                setTextColor(COLOR_REWARD_ACTION_TEXT)
                background = primaryActionDrawable()
                contentDescription = t("earn_extra_cash")
                minimumHeight = dp(46)
                setPadding(dp(12), dp(10), dp(12), dp(10))
            }
            walletChargeButtons.add(extraCashButton)
            updateWalletChargeButton(extraCashButton)
            addView(extraCashButton, matchParams(bottom = 18))
            val withdrawal = rewardsSnapshot?.withdrawal
            // Amounts and eligibility are server-issued tiers; this page never derives a
            // 1×/2.5×/4×/5× ladder from the threshold any more.
            if (withdrawal == null) {
                addView(TextView(this@createWithdrawalPage).apply {
                    text = t("withdrawal_no_tiers")
                    textSize = 13f
                    setTextColor(COLOR_TEXT_MUTED)
                }, matchParams(bottom = 12))
            } else {
                addView(createWithdrawalTierSection(wallet, withdrawal), matchParams(bottom = 14))
                addView(createWithdrawalQualificationSection(wallet, withdrawal), matchParams(bottom = 14))
                if (withdrawal.activeRequest != null || withdrawal.history.isNotEmpty()) {
                    addView(createWithdrawalTimelineSection(wallet, withdrawal), matchParams(bottom = 14))
                }
            }
            addView(TextView(this@createWithdrawalPage).apply {
                text = t("cashout_watch_action")
                textSize = 14f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                setTextColor(COLOR_REWARD_ACTION_TEXT)
                background = primaryActionDrawable()
                isClickable = true
                minimumHeight = dp(44)
                setPadding(dp(12), dp(10), dp(12), dp(10))
                setOnClickListener {
                    withdrawalPageShown = false
                    walletPlayerReturnState = null
                    activeTab = MainTab.HOME
                    renderActiveTab()
                }
            }, matchParams(top = 14))
        }, matchParams(bottom = 14))
    }

internal fun DramaAppActivity.showWithdrawalAccountDialog(linkButton: TextView) {
    val providers = listOf(
        Triple("PAYPAL", R.drawable.ic_withdraw_paypal, 0xFF2276D2.toInt()),
        Triple("STRIPE", R.drawable.ic_withdraw_stripe, 0xFF6755D6.toInt()),
        Triple("LINK", R.drawable.ic_withdraw_link, COLOR_ACCENT),
    )
    val selected = getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE).getString("withdrawal_provider", "PAYPAL") ?: "PAYPAL"
    val dialog = AlertDialog.Builder(this).create()
    val card = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(22), dp(22), dp(22), dp(18))
        background = gradientDrawable(intArrayOf(COLOR_CARD, COLOR_SURFACE), 26)
        addView(TextView(this@showWithdrawalAccountDialog).apply {
            text = t("withdrawal_provider_select")
            textSize = 21f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(COLOR_TEXT_PRIMARY)
        })
        addView(TextView(this@showWithdrawalAccountDialog).apply {
            text = t("withdrawal_provider_hint")
            textSize = 13f
            setTextColor(COLOR_TEXT_MUTED)
            setPadding(0, dp(7), 0, dp(14))
        })
    }
    providers.forEachIndexed { index, (provider, iconRes, color) ->
        card.addView(LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(9), dp(12), dp(9))
            background = roundedDrawable(if (provider == selected) 0x22FF6D4A else COLOR_SURFACE, 16)
            isClickable = true
            addView(ImageView(this@showWithdrawalAccountDialog).apply {
                setImageResource(iconRes)
                scaleType = ImageView.ScaleType.CENTER_INSIDE
                setPadding(dp(7), dp(7), dp(7), dp(7))
                contentDescription = provider.replaceFirstChar(Char::titlecase)
                background = roundedDrawable(color, 15)
            }, LinearLayout.LayoutParams(dp(38), dp(38)))
            addView(LinearLayout(this@showWithdrawalAccountDialog).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(12), 0, 0, 0)
                addView(TextView(this@showWithdrawalAccountDialog).apply { text = provider.replaceFirstChar(Char::titlecase); textSize = 15f; typeface = Typeface.DEFAULT_BOLD; setTextColor(COLOR_TEXT_PRIMARY) })
                addView(TextView(this@showWithdrawalAccountDialog).apply { text = t("withdrawal_account"); textSize = 11f; setTextColor(COLOR_TEXT_MUTED) })
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            addView(TextView(this@showWithdrawalAccountDialog).apply { text = if (provider == selected) "✓" else ""; textSize = 18f; typeface = Typeface.DEFAULT_BOLD; setTextColor(COLOR_ACCENT) })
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
        message = t("withdrawal_account_for", provider.replaceFirstChar(Char::titlecase)),
        input = input,
        primaryLabel = t("save"),
        onPrimary = { account ->
            rewardsApi.saveWithdrawalAccount(anonymousInstallationId(), provider, account, onSuccess = {
                getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE).edit().putBoolean("withdrawal_account_linked", true).putString("withdrawal_provider", provider).apply()
                runOnUiThread {
                    dialog?.dismiss()
                    linkButton.text = t("linked")
                    toast(t("withdrawal_account_saved"))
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
        val numeric = amount.toBigDecimalOrNull() ?: java.math.BigDecimal.ZERO
        val local = "${wallet.currency.symbol}${formatter.format(numeric)}"
        // The server assigns a fixed market policy: USD by default, local currency only
        // for explicitly configured markets. Do not show approximate public-FX references.
        return local
    }

internal fun DramaAppActivity.formatWalletTotal(wallet: RewardsApiClient.Wallet, includeUsdReference: Boolean = false): String {
        if (wallet.cashMode) {
            return formatCurrencyAmount(wallet, wallet.cashWallet, wallet.cashWalletUsdReference, includeUsdReference)
        }
        val total = (wallet.cashWallet.toBigDecimalOrNull() ?: java.math.BigDecimal.ZERO) +
            (wallet.availableBalance.toBigDecimalOrNull() ?: java.math.BigDecimal.ZERO)
        val usdTotal = (wallet.cashWalletUsdReference.toBigDecimalOrNull() ?: java.math.BigDecimal.ZERO) +
            (wallet.availableBalanceUsdReference.toBigDecimalOrNull() ?: java.math.BigDecimal.ZERO)
        return formatCurrencyAmount(wallet, total.toPlainString(), usdTotal.toPlainString(), includeUsdReference)
    }

internal fun DramaAppActivity.showCashoutEligibilityNotice() {
        val wallet = rewardsSnapshot?.wallet
        val withdrawal = rewardsSnapshot?.withdrawal
        val threshold = withdrawal?.threshold?.toBigDecimalOrNull() ?: java.math.BigDecimal.ZERO
        val balance = wallet?.cashWallet?.toBigDecimalOrNull() ?: java.math.BigDecimal.ZERO
        val dynamicReason = if (wallet != null && threshold > java.math.BigDecimal.ZERO && balance < threshold) {
            t("cashout_threshold_notice", formatCurrencyAmount(wallet, threshold.toPlainString(), null, false))
        } else {
            withdrawal?.reason?.takeIf { it.isNotBlank() } ?: t("cashout_minimum_notice")
        }
        showBrandedChoiceDialog(t("request_cashout"), dynamicReason, t("done"))
    }
