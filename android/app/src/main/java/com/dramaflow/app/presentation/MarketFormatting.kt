package com.dramaflow.app.presentation

import com.dramaflow.app.rewards.RewardsApiClient
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.NumberFormat
import java.util.Locale

/** Pure presentation snapshot of the user's progress toward the next cash-out target. */
internal data class WithdrawalTargetProgress(
    val balance: BigDecimal,
    val target: BigDecimal,
    val remaining: BigDecimal,
    val percent: Int,
    val enabled: Boolean,
    val reached: Boolean,
)

internal object MarketFormatting {
    /**
     * Compact currency formatter for tight slots (7-day check-in tiles, compact badges).
     * Main wallet headers and withdrawal screens always retain exact full amounts.
     */
    fun formatCompactCurrency(
        currencyCode: String,
        symbol: String,
        fractionDigits: Int,
        amount: BigDecimal,
    ): String {
        val safe = amount.max(BigDecimal.ZERO)
        return when (currencyCode.uppercase(Locale.ROOT)) {
            "IDR" -> {
                val value = safe.setScale(0, RoundingMode.DOWN).toLong()
                when {
                    value >= 1_000_000L -> "${symbol}${trimDecimal(value / 1_000_000.0, ',')}jt"
                    value >= 1_000L -> "${symbol}${trimDecimal(value / 1_000.0, ',')}rb"
                    else -> "${symbol}$value"
                }
            }
            "BRL" -> {
                val value = safe.setScale(2, RoundingMode.HALF_UP)
                val stripped = value.stripTrailingZeros()
                if (stripped.scale() <= 0) {
                    "${symbol}${NumberFormat.getIntegerInstance(Locale.forLanguageTag("pt-BR")).format(value.toLong())}"
                } else {
                    val nf = NumberFormat.getNumberInstance(Locale.forLanguageTag("pt-BR")).apply {
                        minimumFractionDigits = 2
                        maximumFractionDigits = 2
                    }
                    "${symbol}${nf.format(value)}"
                }
            }
            else -> {
                val digits = fractionDigits.coerceIn(0, 2)
                val scaled = safe.setScale(digits, RoundingMode.HALF_UP)
                val asDouble = scaled.toDouble()
                when {
                    asDouble >= 1_000_000.0 -> "${symbol}${trimDecimal(asDouble / 1_000_000.0, '.')}M"
                    asDouble >= 10_000.0 -> "${symbol}${trimDecimal(asDouble / 1_000.0, '.')}K"
                    scaled.stripTrailingZeros().scale() <= 0 ->
                        "${symbol}${NumberFormat.getIntegerInstance(Locale.US).format(scaled.toLong())}"
                    else -> {
                        val nf = NumberFormat.getNumberInstance(Locale.US).apply {
                            minimumFractionDigits = digits
                            maximumFractionDigits = digits
                        }
                        "${symbol}${nf.format(scaled)}"
                    }
                }
            }
        }
    }

    private fun trimDecimal(value: Double, decimalSep: Char): String {
        val formatted = String.format(Locale.US, "%.1f", value)
        val clean = if (formatted.endsWith(".0")) formatted.dropLast(2) else formatted
        return if (decimalSep == '.') clean else clean.replace('.', decimalSep)
    }

    /** Computes progress toward the first unpaid tier (or threshold fallback). */
    fun withdrawalTargetProgress(snapshot: RewardsApiClient.Snapshot?): WithdrawalTargetProgress? {
        if (snapshot == null) return null
        val balance = snapshot.wallet.cashWallet.toBigDecimalOrNull()?.max(BigDecimal.ZERO) ?: BigDecimal.ZERO
        val firstTier = snapshot.withdrawal.tiers
            .sortedBy { it.sortOrder }
            .firstOrNull { it.status != "PAID" }
            ?: snapshot.withdrawal.tiers.minByOrNull { it.sortOrder }
        val target = (firstTier?.amount ?: snapshot.withdrawal.threshold)
            .toBigDecimalOrNull()
            ?.takeIf { it.signum() > 0 }
            ?: return null
        val remaining = (target - balance).max(BigDecimal.ZERO)
        val percent = balance.multiply(BigDecimal(100))
            .divide(target, 0, RoundingMode.DOWN)
            .toInt()
            .coerceIn(0, 100)
        return WithdrawalTargetProgress(
            balance = balance,
            target = target,
            remaining = remaining,
            percent = percent,
            enabled = snapshot.withdrawal.enabled,
            reached = remaining.signum() == 0,
        )
    }

    /** Returns count of immediately actionable reward items for the Rewards tab badge. */
    fun actionableRewardCount(snapshot: RewardsApiClient.Snapshot?): Int {
        if (snapshot == null) return 0
        var count = 0
        if (snapshot.welcome.available) count += 1
        if (!snapshot.checkinSignedToday) count += 1
        if (snapshot.starterQuest.available && snapshot.starterQuest.claimable) count += 1
        if (snapshot.ring.claimable) count += 1
        if (snapshot.luckyWheel.enabled && snapshot.luckyWheel.spinsAvailable > 0) count += 1
        count += snapshot.tasks.count { it.status == "CLAIMABLE" }
        return count
    }
}
