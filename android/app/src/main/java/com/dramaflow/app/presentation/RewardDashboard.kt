package com.dramaflow.app.presentation

import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import com.dramaflow.app.BuildConfig
import com.dramaflow.app.R
import com.dramaflow.app.presentation.DramaAppActivity.MainTab
import com.dramaflow.app.rewards.RewardsApiClient
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Locale

internal fun DramaAppActivity.createTasksPage(): View {
    var hero: View? = null
    val scroll = scrollPage { content ->
        content.setPadding(dp(16), 0, dp(16), dp(BOTTOM_NAV_HEIGHT_DP + 24))
        val snapshot = rewardsSnapshot
        hero = createRewardsHeroHeader(snapshot)
        content.addView(hero, matchParams())
        content.addView(createRocketRewardsTabs(), matchParams(bottom = 14))
        if (snapshot == null) {
            content.addView(createInlineNotice(t("ledger_note")), matchParams(bottom = 12))
        } else if (!rocketRewardsShowProgress) {
            if (snapshot.welcome.available) {
                content.addView(createRocketRewardsWelcomeCard(snapshot), matchParams(bottom = 12))
            }
            if (snapshot.starterQuest.available) {
                content.addView(createRocketRewardsStarterQuestCard(snapshot), matchParams(bottom = 12))
            }
            content.addView(createDailyBenefitsPanel(snapshot), matchParams(bottom = 12))
            content.addView(createRocketPiggyRewardCard(snapshot), matchParams(bottom = 12))
            if (snapshot.luckyWheel.enabled) {
                content.addView(createLuckyWheelCard(snapshot), matchParams(bottom = 12))
            }
            content.addView(createEpisodeTaskLine(snapshot), matchParams(bottom = 12))
        } else {
            // Complete milestone ladder & Crown Road without crowding Today.
            content.addView(createEpisodeTaskLine(snapshot), matchParams(bottom = 12))
        }
        FrameLayout(this@createTasksPage).also { host ->
            rewardCrownRoadHost = host
            crownSummaryChargeButtons.clear()
            crownChargeCooldownBars.clear()
            crownChargeCooldownRings.clear()
            host.addView(createRocketRewardsCrownContent(snapshot), FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            content.addView(host, matchParams(bottom = 12))
        }
        val showAmountDisclaimer = BuildConfig.DEBUG ||
            (snapshot?.wallet?.rewardProgressUnits ?: 0L) >= FIRST_DAMPING_TIER_NOTICE_THRESHOLD_UNITS
        if (showAmountDisclaimer) {
            content.addView(TextView(this@createTasksPage).apply {
                text = t("reward_amount_disclaimer")
                textSize = 10f
                gravity = Gravity.CENTER
                setTextColor(COLOR_REWARD_MUTED)
                setPadding(dp(14), dp(4), dp(14), dp(10))
            }, matchParams(bottom = 8))
        }
    }
    scroll.background = ColorDrawable(COLOR_REWARD_PAGE)
    scroll.setOnScrollChangeListener { _, _, scrollY, _, _ ->
        rewardsTasksScrollY = scrollY
        updateRewardsStickyAssetHeader(scrollY >= (hero?.bottom ?: dp(180)))
    }
    if (rewardsTasksScrollY > 0) {
        scroll.post { scroll.scrollTo(0, rewardsTasksScrollY) }
    }
    return scroll
}

/** Refresh only the Crown Road card after an ad, claim, or cooldown transition. */
internal fun DramaAppActivity.refreshCrownRoadPanelInPlace(): Boolean {
    val host = rewardCrownRoadHost ?: return false
    if (activeTab != MainTab.TASKS || !host.isAttachedToWindow) return false
    crownSummaryChargeButtons.clear()
    crownChargeCooldownBars.clear()
    crownChargeCooldownRings.clear()
    host.removeAllViews()
    host.addView(
        createRocketRewardsCrownContent(rewardsSnapshot),
        FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT),
    )
    return true
}

/** Financial-grade emerald & gold balance hero with a single cash-out goal bar and rules modal trigger. */
internal fun DramaAppActivity.createRewardsHeroHeader(snapshot: RewardsApiClient.Snapshot?): View = LinearLayout(this).apply {
    orientation = LinearLayout.VERTICAL
    setPadding(0, dp(14), 0, dp(14))
    addView(LinearLayout(this@createRewardsHeroHeader).apply {
        gravity = Gravity.CENTER_VERTICAL
        addView(TextView(this@createRewardsHeroHeader).apply {
            text = t("reward_center")
            textSize = 23f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(COLOR_TEXT_PRIMARY)
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        if (snapshot != null) {
            addView(TextView(this@createRewardsHeroHeader).apply {
                text = "?"
                textSize = 15f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                setTextColor(COLOR_TEXT_MUTED)
                background = roundedDrawable(COLOR_CARD, 18).apply {
                    setStroke(dp(1), COLOR_CARD_STROKE)
                }
                contentDescription = t("journey_title")
                isClickable = true
                isFocusable = true
                setOnClickListener { showRewardJourneyDialog(snapshot) }
            }, LinearLayout.LayoutParams(dp(36), dp(36)).apply { marginEnd = dp(8) })
        }
        addView(ImageView(this@createRewardsHeroHeader).apply {
            setImageResource(R.drawable.ic_rocket_wallet)
            imageTintList = ColorStateList.valueOf(COLOR_EMERALD_BRIGHT)
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            setPadding(dp(8), dp(8), dp(8), dp(8))
            background = roundedDrawable(COLOR_CARD, 18).apply {
                setStroke(dp(1), COLOR_CARD_STROKE)
            }
            contentDescription = t("wallet")
            isClickable = true
            isFocusable = true
            setOnClickListener { openRocketRewardsWallet() }
            cashBalanceAnchor = this
        }, LinearLayout.LayoutParams(dp(40), dp(40)))
    }, matchParams(bottom = 12))

    val wallet = snapshot?.wallet
    val targetProgress = MarketFormatting.withdrawalTargetProgress(snapshot)
    addView(LinearLayout(this@createRewardsHeroHeader).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(18), dp(18), dp(18), dp(16))
        background = rewardVisualSurface(0xFF202430.toInt(), 0xFF151820.toInt(), 0xFF323848.toInt(), 22)

        // Eyebrow + target badge
        addView(LinearLayout(this@createRewardsHeroHeader).apply {
            gravity = Gravity.CENTER_VERTICAL
            addView(TextView(this@createRewardsHeroHeader).apply {
                text = t("wallet_total_label")
                textSize = 12f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(COLOR_TEXT_MUTED)
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            if (targetProgress != null) {
                addView(TextView(this@createRewardsHeroHeader).apply {
                    text = "${targetProgress.percent}%"
                    textSize = 11f
                    typeface = Typeface.DEFAULT_BOLD
                    setTextColor(COLOR_EMERALD_BRIGHT)
                    setPadding(dp(9), dp(3), dp(9), dp(3))
                    background = roundedDrawable(0x2234D399, 10).apply {
                        setStroke(dp(1), 0x4434D399)
                    }
                })
            }
        }, matchParams())

        // Balance + 3D cash stack
        val balanceRow = LinearLayout(this@createRewardsHeroHeader).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val amount = TextView(this@createRewardsHeroHeader).apply {
            text = wallet?.let { formatWalletTotal(it, includeUsdReference = false) } ?: "—"
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(COLOR_EMERALD_BRIGHT)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            includeFontPadding = false
            letterSpacing = -0.02f
            minimumHeight = dp(48)
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
            setAutoSizeTextTypeUniformWithConfiguration(20, 38, 1, TypedValue.COMPLEX_UNIT_SP)
            isClickable = true
            isFocusable = true
            setOnClickListener { openRocketRewardsWallet() }
        }
        cashBalanceLabel = amount
        rewardHeroCashBalanceLabel = amount
        balanceRow.addView(amount, LinearLayout.LayoutParams(0, dp(48), 1f))
        balanceRow.addView(createRewardVisualBanknote(64), LinearLayout.LayoutParams(dp(64), dp(64)).apply {
            marginStart = dp(8)
        })
        addView(balanceRow, matchParams(top = 4, bottom = 6))

        // Single-goal cash-out progress bar
        if (wallet != null && targetProgress != null) {
            addView(createRewardVisualProgress(targetProgress.percent, 100, COLOR_ACCENT, COLOR_EMERALD_BRIGHT, 7), matchParams(bottom = 6))
            val targetStr = formatCurrencyAmount(wallet, targetProgress.target.toPlainString(), null, includeUsdReference = false)
            val remainStr = formatCurrencyAmount(wallet, targetProgress.remaining.toPlainString(), null, includeUsdReference = false)
            val goalLabel = when {
                !targetProgress.enabled -> t("goal_progress_preview", targetProgress.percent, targetStr)
                targetProgress.reached -> t("goal_progress_reached", targetStr)
                else -> t("goal_progress_remaining", remainStr, targetStr)
            }
            addView(TextView(this@createRewardsHeroHeader).apply {
                text = goalLabel
                textSize = 12f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(if (targetProgress.reached && targetProgress.enabled) COLOR_GOLD else COLOR_TEXT_MUTED)
                maxLines = 2
                ellipsize = TextUtils.TruncateAt.END
            }, matchParams(bottom = 12))
        }

        // Bottom row: available balance + crisp white fintech Wallet CTA
        val footer = LinearLayout(this@createRewardsHeroHeader).apply {
            orientation = if (rocketRewardsUseSingleColumn()) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val available = TextView(this@createRewardsHeroHeader).apply {
            text = t("wallet_available_inline", wallet?.let { formatCurrencyAmount(it, it.availableBalance, it.availableBalanceUsdReference, includeUsdReference = false) } ?: "—")
            textSize = 12f
            setTextColor(COLOR_TEXT_MUTED)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        rewardHeroAvailableBalanceLabel = available
        footer.addView(
            available,
            if (footer.orientation == LinearLayout.HORIZONTAL) LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(10) }
            else matchParams(bottom = 8),
        )
        footer.addView(TextView(this@createRewardsHeroHeader).apply {
            text = if (snapshot?.withdrawal?.enabled == true) "${t("withdraw")} ›" else "${t("wallet")} ›"
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(COLOR_INK)
            gravity = Gravity.CENTER
            background = roundedDrawable(COLOR_TEXT_PRIMARY, 14)
            minimumHeight = dp(40)
            setPadding(dp(18), dp(8), dp(18), dp(8))
            isClickable = true
            isFocusable = true
            setOnClickListener { openRocketRewardsWallet() }
        }, if (footer.orientation == LinearLayout.HORIZONTAL) LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT) else matchParams())
        addView(footer, matchParams())
    }, matchParams())
}

internal fun DramaAppActivity.createRewardBalance(
    label: String,
    value: String,
    isGem: Boolean,
    isRewardsHeroBalance: Boolean = false,
    onClick: () -> Unit,
): View = LinearLayout(this).apply {
    gravity = Gravity.CENTER_VERTICAL
    setPadding(dp(16), dp(8), dp(16), dp(8))
    isClickable = true
    contentDescription = "$label $value"
    setOnClickListener { onClick() }
    val icon = ImageView(this@createRewardBalance).apply {
        setImageResource(if (isGem) R.drawable.reward_gem_crystal else R.drawable.reward_cash_stack_3d)
        scaleType = ImageView.ScaleType.CENTER_INSIDE
    }
    if (isGem) gemBalanceAnchor = icon else cashBalanceAnchor = icon
    addView(icon, LinearLayout.LayoutParams(dp(44), dp(44)))
    addView(LinearLayout(this@createRewardBalance).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(12), 0, dp(8), 0)
        addView(TextView(this@createRewardBalance).apply {
            text = label
            textSize = 12f
            setTextColor(COLOR_TEXT_MUTED)
            includeFontPadding = false
        })
        val valueView = TextView(this@createRewardBalance).apply {
            text = value
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(COLOR_TEXT_PRIMARY)
            maxLines = 1
            includeFontPadding = false
            ellipsize = TextUtils.TruncateAt.END
            letterSpacing = -0.02f
            minimumHeight = dp(42)
            setAutoSizeTextTypeUniformWithConfiguration(22, 40, 1, TypedValue.COMPLEX_UNIT_SP)
        }
        if (isGem) {
            gemBalanceLabel = valueView
        } else {
            cashBalanceLabel = valueView
            if (isRewardsHeroBalance) rewardHeroCashBalanceLabel = valueView
        }
        addView(valueView, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))
}

/** Scrollable watch-episode task line on dark cinema surface. */
internal fun DramaAppActivity.createEpisodeTaskLine(snapshot: RewardsApiClient.Snapshot): View = LinearLayout(this).apply {
    orientation = LinearLayout.VERTICAL
    setPadding(dp(16), dp(16), dp(16), dp(16))
    background = rocketRewardCardDrawable(20)
    addView(createRocketRewardsCardHeader(t("reward_tasks_title"), R.drawable.ic_video_reward, tintColor = null), matchParams())
    addView(TextView(this@createEpisodeTaskLine).apply {
        text = t("watch_task_subtitle")
        textSize = 12f
        setTextColor(COLOR_TEXT_MUTED)
        setPadding(0, dp(5), 0, dp(12))
    })
    val tasks = snapshot.tasks
    val claimableTasks = tasks.filter { it.status == "CLAIMABLE" }
    val nextLockedTask = tasks.firstOrNull { it.status == "LOCKED" }
    val completedEpisodes = maxOf(snapshot.wallet.watchedEpisodes, tasks.maxOfOrNull { it.progress } ?: 0)
    val focusedTask = claimableTasks.firstOrNull() ?: nextLockedTask ?: tasks.lastOrNull()
    val focusedTaskIndex = tasks.indexOf(focusedTask).coerceAtLeast(0)

    val track = LinearLayout(this@createEpisodeTaskLine).apply { gravity = Gravity.CENTER_VERTICAL; setPadding(dp(2), 0, dp(10), 0) }
    tasks.forEachIndexed { index, task ->
        val claimable = task.status == "CLAIMABLE"
        val claimed = task.status == "CLAIMED"
        val reached = claimable || claimed
        track.addView(TextView(this@createEpisodeTaskLine).apply {
            text = when (task.status) {
                "CLAIMABLE" -> "${task.target}\n${t("claim_short")}"
                "CLAIMED" -> "${task.target}\n✓"
                else -> task.target.toString()
            }
            textSize = 11f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(
                when {
                    claimable -> COLOR_GOLD_DARK_INK
                    claimed -> COLOR_EMERALD_BRIGHT
                    else -> COLOR_TEXT_MUTED
                }
            )
            minimumWidth = dp(42)
            minimumHeight = dp(40)
            setPadding(dp(8), dp(6), dp(8), dp(6))
            background = when {
                claimable -> rewardActionDrawable(12)
                claimed -> roundedDrawable(COLOR_EMERALD_SURFACE, 12).apply { setStroke(dp(1), COLOR_EMERALD_STROKE) }
                else -> roundedDrawable(COLOR_SURFACE, 12).apply { setStroke(dp(1), COLOR_CARD_STROKE) }
            }
            isClickable = false
            isFocusable = false
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        if (index < tasks.lastIndex) track.addView(View(this@createEpisodeTaskLine).apply {
            setBackgroundColor(if (reached) COLOR_EMERALD_BRIGHT else COLOR_CARD_STROKE)
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }, LinearLayout.LayoutParams(dp(18), dp(3)))
    }
    val scroller = HorizontalScrollView(this@createEpisodeTaskLine).apply {
        isHorizontalScrollBarEnabled = false
        overScrollMode = View.OVER_SCROLL_NEVER
        addView(track, ViewGroup.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    }
    addView(scroller, matchParams())
    scroller.post { scroller.scrollTo(((track.getChildAt(focusedTaskIndex * 2)?.left ?: 0) - dp(44)).coerceAtLeast(0), 0) }

    if (focusedTask != null) {
        val barTarget = nextLockedTask?.target ?: focusedTask.target
        addView(createRewardVisualProgress(completedEpisodes, barTarget, COLOR_CORAL_START, COLOR_CORAL_END, 7), matchParams(top = 12))
        val hasClaimableRewards = claimableTasks.isNotEmpty()
        val taskStatusText = when {
            hasClaimableRewards -> t("watch_task_claimable_summary", completedEpisodes, claimableTasks.size)
            nextLockedTask != null -> t("watch_task_progress_summary", (nextLockedTask.target - completedEpisodes).coerceAtLeast(0))
            else -> t("watch_task_all_claimed")
        }
        val actionRow = LinearLayout(this@createEpisodeTaskLine).apply {
            orientation = if (rocketRewardsUseSingleColumn()) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(12), 0, 0)
        }
        actionRow.addView(LinearLayout(this@createEpisodeTaskLine).apply {
            orientation = LinearLayout.VERTICAL
            val progressHeadline = when {
                !hasClaimableRewards && nextLockedTask != null -> "$completedEpisodes / ${nextLockedTask.target}"
                hasClaimableRewards && nextLockedTask != null -> "$completedEpisodes / ${nextLockedTask.target}"
                else -> null
            }
            if (progressHeadline != null) {
                addView(TextView(this@createEpisodeTaskLine).apply {
                    text = progressHeadline
                    textSize = 18f
                    typeface = Typeface.DEFAULT_BOLD
                    setTextColor(COLOR_TEXT_PRIMARY)
                })
            }
            addView(TextView(this@createEpisodeTaskLine).apply {
                text = taskStatusText
                textSize = if (progressHeadline == null) 14f else 12f
                typeface = if (hasClaimableRewards) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                setTextColor(if (hasClaimableRewards) COLOR_EMERALD_BRIGHT else COLOR_TEXT_MUTED)
                setPadding(0, dp(2), dp(8), dp(2))
            })
        }, if (actionRow.orientation == LinearLayout.HORIZONTAL) LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f) else matchParams(bottom = 10))

        actionRow.addView(TextView(this@createEpisodeTaskLine).apply {
            text = if (hasClaimableRewards) t("watch_ad_short") else t("task_go_watch")
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            minimumHeight = dp(44)
            setTextColor(if (hasClaimableRewards) COLOR_GOLD_DARK_INK else COLOR_TEXT_PRIMARY)
            background = if (hasClaimableRewards) rewardActionDrawable(14) else roundedDrawable(COLOR_SURFACE, 14).apply {
                setStroke(dp(1), COLOR_CARD_STROKE)
            }
            setPadding(dp(14), dp(10), dp(14), dp(10))
            isClickable = true
            isFocusable = true
            setOnClickListener {
                val latest = rewardsSnapshot
                val renderedTarget = claimableTasks.firstOrNull()?.target
                if (latest == null) {
                    toast(t("wallet_syncing"))
                } else if (hasClaimableRewards && renderedTarget != null) {
                    val stillClaimable = latest.tasks.any { it.target == renderedTarget && it.status == "CLAIMABLE" }
                    if (stillClaimable) {
                        recordUiAction("REWARDS_EPISODE_TASK_CLAIM_CLICKED", mapOf("milestone" to renderedTarget))
                        claimEpisodeTaskCash(renderedTarget)
                    } else renderActiveTab()
                } else {
                    recordUiAction("REWARDS_TASK_GO_WATCH_CLICKED")
                    activeTab = MainTab.HOME
                    renderActiveTab()
                }
            }
        }, if (actionRow.orientation == LinearLayout.HORIZONTAL) LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, .68f) else matchParams())
        addView(actionRow)
    }
}

internal fun DramaAppActivity.claimEpisodeTaskCash(milestone: Int) {
    requestRewardedAction(
        placementId = "rv_episode_task_claim",
        targetId = milestone.toString(),
        onSettled = { action ->
            if (action.idempotent) toast(t("task_already_claimed"))
        },
    )
}

internal fun DramaAppActivity.formatRewardUnitsAsCash(snapshot: RewardsApiClient.Snapshot, units: Long): String {
    val perTenThousand = snapshot.wallet.exchangeValuePer10000Gems.toBigDecimalOrNull() ?: BigDecimal.ZERO
    val amount = perTenThousand.multiply(BigDecimal(units)).divide(BigDecimal(10_000), 6, RoundingMode.HALF_UP)
    return formatCurrencyAmount(snapshot.wallet, amount.toPlainString(), null, includeUsdReference = false)
}

/** Compact currency text for tight slots such as 7-day check-in tiles (e.g., Rp5rb, R$2, $0.50). */
internal fun DramaAppActivity.formatCompactRewardUnitsAsCash(snapshot: RewardsApiClient.Snapshot, units: Long): String {
    val perTenThousand = snapshot.wallet.exchangeValuePer10000Gems.toBigDecimalOrNull() ?: BigDecimal.ZERO
    val amount = perTenThousand.multiply(BigDecimal(units)).divide(BigDecimal(10_000), 6, RoundingMode.HALF_UP)
    val c = snapshot.wallet.currency
    return MarketFormatting.formatCompactCurrency(c.code, c.symbol, c.fractionDigits, amount)
}

internal fun DramaAppActivity.createCrownRoadPanel(snapshot: RewardsApiClient.Snapshot?): View = LinearLayout(this).apply {
    orientation = LinearLayout.VERTICAL
    setPadding(dp(16), dp(16), dp(16), dp(14))
    background = rocketRewardCardDrawable(20)
    addView(createRewardPanelTitle(t("crown_road"), "", t("crown_accelerate"), R.drawable.ic_crown_royal_3d) {
        snapshot?.crownProgress?.firstOrNull { !it.earned }?.let(::showCrownRewardedUpgradeDialog)
    })
    val crowns = snapshot?.crownProgress?.sortedBy { it.levelRank }.orEmpty()
    if (crowns.isEmpty()) addView(createInlineNotice(t("ledger_note")), matchParams(top = 12))
    else {
        val currentCode = crowns.firstOrNull { !it.earned }?.code
        crowns.forEachIndexed { index, level ->
            addView(createCrownLevelRow(level, level.code == currentCode), matchParams(top = if (index == 0) 14 else 10))
        }
    }
}

internal fun DramaAppActivity.createCrownLevelRow(level: RewardsApiClient.CrownProgress, isCurrent: Boolean = false): View = LinearLayout(this).apply {
    val stacked = rocketRewardsUseSingleColumn()
    orientation = if (stacked) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
    gravity = Gravity.CENTER_VERTICAL
    setPadding(dp(12), dp(12), dp(12), dp(12))
    background = when {
        isCurrent -> rewardVisualSurface(0xFF24231F.toInt(), COLOR_SURFACE, COLOR_GOLD_STROKE, 16)
        level.earned -> roundedDrawable(COLOR_SURFACE, 16).apply { setStroke(dp(1), COLOR_CARD_STROKE) }
        else -> roundedDrawable(COLOR_SURFACE, 16).apply { setStroke(dp(1), COLOR_CARD_STROKE) }
    }
    val iconColumn = LinearLayout(this@createCrownLevelRow).apply {
        orientation = if (stacked) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL
        gravity = if (stacked) Gravity.CENTER_VERTICAL else Gravity.CENTER_HORIZONTAL
        // Never apply a monochrome tint to full-colour 3D rank medals.
        val iconFrame = FrameLayout(this@createCrownLevelRow).apply {
            background = null
            addView(ImageView(this@createCrownLevelRow).apply {
                setImageResource(crownIconRes(level.code))
                scaleType = ImageView.ScaleType.CENTER_INSIDE
                imageTintList = null
            }, FrameLayout.LayoutParams(dp(48), dp(48), Gravity.CENTER))
        }
        addView(iconFrame, LinearLayout.LayoutParams(dp(48), dp(48)))
        addView(TextView(this@createCrownLevelRow).apply {
            text = if (isCurrent) t("crown_current") else if (level.earned) t("crown_reached") else t("crown_locked")
            textSize = 11f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(if (isCurrent) COLOR_GOLD else if (level.earned) COLOR_EMERALD_BRIGHT else COLOR_TEXT_MUTED)
            setPadding(0, dp(4), 0, 0)
        }, if (stacked) LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f) else LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    }
    addView(iconColumn, LinearLayout.LayoutParams(if (stacked) ViewGroup.LayoutParams.MATCH_PARENT else dp(64), ViewGroup.LayoutParams.WRAP_CONTENT))
    val middle = LinearLayout(this@createCrownLevelRow).apply {
        orientation = LinearLayout.VERTICAL
        addView(TextView(this@createCrownLevelRow).apply {
            text = "${level.levelRank}. ${t(crownTitleKey(level.code))}"
            textSize = 15f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(COLOR_TEXT_PRIMARY)
        })
        addView(TextView(this@createCrownLevelRow).apply {
            val wallet = rewardsSnapshot?.wallet
            val amount = wallet?.let { formatCurrencyAmount(it, level.episodeRewardCash, null, includeUsdReference = false) } ?: level.episodeRewardCash
            text = t("crown_episode_cash", amount)
            textSize = 15f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(COLOR_CROWN_CASH)
            setPadding(0, dp(3), 0, dp(6))
        })
        addView(createRewardVisualProgress((level.progress * 100).toInt(), 100, COLOR_GOLD, COLOR_GOLD_END, 5), matchParams())
        addView(TextView(this@createCrownLevelRow).apply {
            text = t("crown_progress_short", level.rounds.current, level.rounds.target)
            textSize = 11f
            setTextColor(COLOR_TEXT_MUTED)
            setPadding(0, dp(4), 0, 0)
        })
        if (isCurrent) addView(TextView(this@createCrownLevelRow).apply {
            text = t("crown_progress_rule", level.episodeProgressPoints, level.rewardedAdProgressPoints)
            textSize = 11f
            setTextColor(COLOR_GOLD)
            setPadding(0, dp(2), 0, 0)
        })
    }
    addView(middle, if (stacked) matchParams(top = 6, bottom = 8) else LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(8) })
    val reward = LinearLayout(this@createCrownLevelRow).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        addView(ImageView(this@createCrownLevelRow).apply {
            setImageResource(R.drawable.ic_extra_reward_chest_3d)
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            imageTintList = null
        }, LinearLayout.LayoutParams(dp(30), dp(30)))
        addView(TextView(this@createCrownLevelRow).apply {
            text = t("crown_completion_reward_label")
            textSize = 10f
            gravity = Gravity.CENTER
            setTextColor(COLOR_TEXT_MUTED)
        })
        addView(TextView(this@createCrownLevelRow).apply {
            val wallet = rewardsSnapshot?.wallet
            text = wallet?.let { formatCurrencyAmount(it, level.cash, null, includeUsdReference = false) } ?: level.cash
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(COLOR_GOLD)
        }, matchParams())
        if (level.earned) addView(TextView(this@createCrownLevelRow).apply {
            text = "✓"
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(COLOR_EMERALD_BRIGHT)
        })
    }
    addView(reward, LinearLayout.LayoutParams(if (stacked) ViewGroup.LayoutParams.MATCH_PARENT else dp(78), ViewGroup.LayoutParams.WRAP_CONTENT).apply { if (!stacked) marginStart = dp(6) })
}

/** Uses the repository's 3D metallic rank medals directly (never tinted to a flat monochrome disc). */
internal fun DramaAppActivity.crownIconRes(code: String): Int = when (code) {
    "BRONZE" -> R.drawable.ic_rank_bronze_coin_3d
    "SILVER" -> R.drawable.ic_rank_silver_coin_3d
    "GOLD" -> R.drawable.ic_rank_gold_coin_3d
    "DIAMOND" -> R.drawable.ic_rank_diamond_3d
    else -> R.drawable.ic_crown_royal_3d
}

internal fun DramaAppActivity.formatCompactGems(value: Long): String = when {
    value >= 1_000_000L -> String.format(Locale.US, "%.1fM", value / 1_000_000.0).removeSuffix(".0M") + if (value % 1_000_000L == 0L) "M" else ""
    value >= 1_000L -> String.format(Locale.US, "%.0fK", value / 1_000.0)
    else -> value.toString()
}

internal fun DramaAppActivity.crownTitleKey(code: String): String = when (code) {
    "BRONZE" -> "crown_bronze"; "SILVER" -> "crown_silver"; "GOLD" -> "crown_gold"; "DIAMOND" -> "crown_diamond"; else -> "crown_crown"
}

internal fun DramaAppActivity.crownBenefitKey(code: String): String = when (code) {
    "BRONZE" -> "crown_bronze_benefit"; "SILVER" -> "crown_silver_benefit"; "GOLD" -> "crown_gold_benefit"; "DIAMOND" -> "crown_diamond_benefit"; else -> "crown_crown_benefit"
}

internal fun DramaAppActivity.createRewardPanelTitle(title: String, subtitle: String, action: String, iconRes: Int, onClick: () -> Unit): View = LinearLayout(this).apply {
    val stacked = rocketRewardsUseSingleColumn()
    orientation = if (stacked) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
    gravity = Gravity.CENTER_VERTICAL
    val heading = LinearLayout(this@createRewardPanelTitle).apply {
        gravity = Gravity.CENTER_VERTICAL
        addView(ImageView(this@createRewardPanelTitle).apply {
            setImageResource(iconRes)
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            imageTintList = null
        }, LinearLayout.LayoutParams(dp(36), dp(36)))
        addView(LinearLayout(this@createRewardPanelTitle).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(8), 0, dp(6), 0)
            addView(TextView(this@createRewardPanelTitle).apply { text = title; textSize = 18f; typeface = Typeface.DEFAULT_BOLD; setTextColor(COLOR_TEXT_PRIMARY) })
            if (subtitle.isNotBlank()) addView(TextView(this@createRewardPanelTitle).apply { text = subtitle; textSize = 12f; setTextColor(COLOR_TEXT_MUTED); setPadding(0, dp(3), 0, 0) })
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
    }
    addView(heading, if (stacked) matchParams(bottom = 8) else LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
    val actionSlot = FrameLayout(this@createRewardPanelTitle).apply { clipChildren = false; clipToPadding = false; minimumHeight = dp(48) }
    val actionView = TextView(this@createRewardPanelTitle).apply {
        text = "$action ›"
        textSize = 13f
        typeface = Typeface.DEFAULT_BOLD
        gravity = Gravity.CENTER
        minimumHeight = dp(44)
        setTextColor(COLOR_REWARD_ACTION_TEXT)
        background = rewardActionDrawable()
        setPadding(dp(10), dp(9), dp(10), dp(9))
        setOnClickListener { onClick() }
        isClickable = true
        isFocusable = true
    }
    val cooldownRing = ChargeCooldownRingView(this@createRewardPanelTitle).apply { visibility = View.GONE }
    crownSummaryChargeButtons.add(actionView); updateCrownSummaryChargeButton(actionView)
    crownChargeCooldownRings.add(cooldownRing); updateCrownChargeCooldownRing(cooldownRing)
    actionSlot.addView(actionView, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER))
    actionSlot.addView(cooldownRing, FrameLayout.LayoutParams(dp(44), dp(44), Gravity.CENTER))
    addView(actionSlot, if (stacked) matchParams() else LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, .68f).apply { marginStart = dp(8) })
}

internal fun DramaAppActivity.createPendingRewardAction(pending: Int): View = LinearLayout(this).apply {
    gravity = Gravity.CENTER_VERTICAL
    setPadding(dp(12), dp(10), dp(12), dp(10))
    background = roundedDrawable(COLOR_SURFACE, 18)
    addView(ImageView(this@createPendingRewardAction).apply {
        setImageResource(R.drawable.ic_extra_reward_chest_3d)
        scaleType = ImageView.ScaleType.CENTER_INSIDE
        imageTintList = null
    }, LinearLayout.LayoutParams(dp(44), dp(44)))
    addView(LinearLayout(this@createPendingRewardAction).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(8), 0, dp(8), 0)
        addView(TextView(this@createPendingRewardAction).apply { text = t("pending_rewards"); textSize = 16f; typeface = Typeface.DEFAULT_BOLD; setTextColor(COLOR_TEXT_PRIMARY) })
        addView(TextView(this@createPendingRewardAction).apply { text = t("claim_after_ad"); textSize = 11f; setTextColor(COLOR_TEXT_MUTED); setPadding(0, dp(2), 0, 0) })
    }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
    addView(TextView(this@createPendingRewardAction).apply {
        text = t("claim_all")
        textSize = 13f
        typeface = Typeface.DEFAULT_BOLD
        setTextColor(COLOR_GOLD)
        isClickable = pending > 0
        setOnClickListener { showEpisodeRewardClaimDialog() }
    })
}

internal fun DramaAppActivity.createCoinMilestone(value: String, label: String, reward: Int = 0): View = LinearLayout(this).apply {
    orientation = LinearLayout.VERTICAL
    gravity = Gravity.CENTER
    setPadding(dp(7), dp(7), dp(7), dp(7))
    background = roundedDrawable(COLOR_SURFACE, 16)
    addView(ImageView(this@createCoinMilestone).apply {
        setImageResource(R.drawable.ic_checkin_cash_coin_3d)
        scaleType = ImageView.ScaleType.CENTER_INSIDE
        imageTintList = null
    }, LinearLayout.LayoutParams(dp(44), dp(44)))
    addView(TextView(this@createCoinMilestone).apply { text = value; textSize = 17f; typeface = Typeface.DEFAULT_BOLD; gravity = Gravity.CENTER; setTextColor(COLOR_TEXT_PRIMARY) })
    addView(TextView(this@createCoinMilestone).apply { text = if (reward > 0) "$label · +$reward" else label; textSize = 10f; maxLines = 2; gravity = Gravity.CENTER; setTextColor(COLOR_TEXT_MUTED); setPadding(0, dp(2), 0, 0) })
}

internal fun DramaAppActivity.createChallengeItem(title: String, coins: String): View = LinearLayout(this).apply {
    orientation = LinearLayout.VERTICAL
    gravity = Gravity.CENTER_VERTICAL
    setPadding(dp(10), dp(9), dp(6), dp(7))
    background = roundedDrawable(COLOR_SURFACE, 16)
    addView(TextView(this@createChallengeItem).apply { text = title; textSize = 13f; typeface = Typeface.DEFAULT_BOLD; setTextColor(COLOR_TEXT_PRIMARY); maxLines = 2 })
    val row = LinearLayout(this@createChallengeItem).apply { gravity = Gravity.CENTER_VERTICAL }
    row.addView(ImageView(this@createChallengeItem).apply { setImageResource(R.drawable.ic_rocket_banknote); scaleType = ImageView.ScaleType.CENTER_INSIDE }, LinearLayout.LayoutParams(dp(24), dp(24)))
    row.addView(TextView(this@createChallengeItem).apply { text = coins; textSize = 16f; typeface = Typeface.DEFAULT_BOLD; setTextColor(COLOR_EMERALD_BRIGHT); setPadding(dp(4), 0, 0, 0) })
    addView(row)
}

internal fun DramaAppActivity.createDailyBenefitsPanel(snapshot: RewardsApiClient.Snapshot?): View = LinearLayout(this).apply {
    orientation = LinearLayout.VERTICAL
    setPadding(dp(16), dp(16), dp(16), dp(16))
    background = rocketRewardCardDrawable(20)
    val header = LinearLayout(this@createDailyBenefitsPanel).apply {
        gravity = Gravity.CENTER_VERTICAL
        addView(createRocketRewardsCardHeader(t("reward_daily_title"), R.drawable.ic_checkin_cash_coin_3d, tintColor = null), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        if (snapshot != null) {
            addView(TextView(this@createDailyBenefitsPanel).apply {
                text = formatSevenDayCheckinTotal(snapshot)
                textSize = 12f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(COLOR_GOLD)
                setPadding(dp(9), dp(4), dp(9), dp(4))
                background = roundedDrawable(COLOR_GOLD_SURFACE, 10).apply {
                    setStroke(dp(1), COLOR_GOLD_STROKE)
                }
            })
        }
    }
    addView(header, matchParams())
    addView(TextView(this@createDailyBenefitsPanel).apply {
        text = if (snapshot?.checkinSignedToday == true) t("checkin_done_message", snapshot.checkinStreak)
        else snapshot?.let { t("checkin_seven_day_total", formatSevenDayCheckinTotal(it)) } ?: t("checkin_syncing")
        textSize = 12f
        setTextColor(COLOR_TEXT_MUTED)
        setPadding(0, dp(6), 0, dp(10))
    }, matchParams())
    addView(createRocketRewardsCheckinStrip(snapshot), matchParams(bottom = 12))
    val signedToday = snapshot?.checkinSignedToday == true
    val cta = if (signedToday) {
        createRewardVisualLink(t("calendar_reminder_action")) {
            val latest = rewardsSnapshot
            when {
                latest == null -> toast(t("wallet_syncing"))
                latest.checkinSignedToday -> showCheckinCalendarReminderPrompt()
                else -> renderActiveTab()
            }
        }
    } else {
        createRocketRewardsAction(t("watch_ad_checkin")) {
            val latest = rewardsSnapshot
            when {
                latest == null -> toast(t("wallet_syncing"))
                !latest.checkinSignedToday -> completeDailyCheckin(suppressStartupPrompt = true)
                else -> renderActiveTab()
            }
        }
    }
    cta.isEnabled = snapshot != null
    cta.isClickable = snapshot != null
    addView(cta, matchParams())
}

internal fun DramaAppActivity.createBenefitRow(title: String, subtitle: String, action: String, iconRes: Int, onClick: () -> Unit): View = LinearLayout(this).apply {
    gravity = Gravity.CENTER_VERTICAL
    setPadding(dp(4), dp(6), 0, dp(6))
    addView(ImageView(this@createBenefitRow).apply { setImageResource(iconRes); scaleType = ImageView.ScaleType.CENTER_INSIDE; imageTintList = ColorStateList.valueOf(COLOR_GOLD) }, LinearLayout.LayoutParams(dp(44), dp(44)))
    addView(LinearLayout(this@createBenefitRow).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(9), 0, dp(5), 0)
        if (title.isNotBlank()) addView(TextView(this@createBenefitRow).apply { text = title; textSize = 15f; typeface = Typeface.DEFAULT_BOLD; setTextColor(COLOR_TEXT_PRIMARY) })
        addView(TextView(this@createBenefitRow).apply { text = subtitle; textSize = 11f; setTextColor(COLOR_TEXT_MUTED); setPadding(0, if (title.isNotBlank()) dp(3) else 0, 0, 0) })
    }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
    addView(TextView(this@createBenefitRow).apply {
        text = action
        textSize = 12f
        typeface = Typeface.DEFAULT_BOLD
        gravity = Gravity.CENTER
        setTextColor(COLOR_REWARD_ACTION_TEXT)
        background = rewardActionDrawable()
        setPadding(dp(11), dp(9), dp(11), dp(9))
        setOnClickListener { onClick() }
        isClickable = true
    })
}
