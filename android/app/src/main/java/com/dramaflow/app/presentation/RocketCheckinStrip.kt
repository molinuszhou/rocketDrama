package com.dramaflow.app.presentation

import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.dramaflow.app.R
import com.dramaflow.app.rewards.RewardsApiClient

/**
 * 4 + 3 two-row check-in grid with Day 7 wide treasure chest highlight.
 * Displays real compact cash amounts directly on every tile without squeezing 7 narrow columns.
 */
internal fun DramaAppActivity.createRocketLightCheckinStrip(snapshot: RewardsApiClient.Snapshot?): View {
    val today = ((snapshot?.checkinTodayIndex ?: 1).coerceAtLeast(1) - 1).coerceIn(0, 6)
    val completedDays = (snapshot?.checkinStreak ?: 0).coerceIn(0, 7)
    val signedToday = snapshot?.checkinSignedToday == true
    val serverTiers = snapshot?.checkinRewardTiers?.take(7).orEmpty()
    val tiers = if (serverTiers.isEmpty()) List(7) { 0 } else serverTiers + List(7 - serverTiers.size) { serverTiers.last() }

    fun createTile(index: Int, isGrandDay: Boolean): View {
        val isToday = snapshot != null && index == today
        val isDone = snapshot != null && (index < completedDays || (isToday && signedToday))
        val tierUnits = tiers[index].toLong()
        val exactReward = if (snapshot == null) t("syncing") else formatRewardUnitsAsCash(snapshot, tierUnits)
        val compactReward = if (snapshot == null) "…" else formatCompactRewardUnitsAsCash(snapshot, tierUnits)

        val tileBg = when {
            isToday && !isDone -> GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(0xFF232919.toInt(), COLOR_SURFACE),
            ).apply {
                cornerRadius = dp(14).toFloat()
                setStroke(dp(2), COLOR_CORAL_START)
            }
            isDone -> GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(0xFF1A2422.toInt(), COLOR_SURFACE),
            ).apply {
                cornerRadius = dp(14).toFloat()
                setStroke(dp(1), 0xFF2B5B4A.toInt())
            }
            isGrandDay -> GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(0xFF26211A.toInt(), COLOR_SURFACE),
            ).apply {
                cornerRadius = dp(14).toFloat()
                setStroke(dp(1), COLOR_GOLD_STROKE)
            }
            else -> roundedDrawable(COLOR_SURFACE, 14).apply {
                setStroke(dp(1), COLOR_CARD_STROKE)
            }
        }

        val tile = LinearLayout(this).apply {
            orientation = if (isGrandDay) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(6), dp(8), dp(6), dp(8))
            background = tileBg
            contentDescription = "D${index + 1}: $exactReward"
        }

        val iconSlot = FrameLayout(this).apply {
            addView(ImageView(this@createRocketLightCheckinStrip).apply {
                setImageResource(if (isGrandDay) R.drawable.ic_extra_reward_chest_3d else R.drawable.ic_checkin_cash_coin_3d)
                scaleType = ImageView.ScaleType.CENTER_INSIDE
                imageTintList = null
                alpha = if (isDone) 0.55f else 1f
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            }, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            if (isDone) {
                addView(TextView(this@createRocketLightCheckinStrip).apply {
                    text = "✓"
                    textSize = 12f
                    typeface = Typeface.DEFAULT_BOLD
                    gravity = Gravity.CENTER
                    setTextColor(COLOR_INK)
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.OVAL
                        setColor(COLOR_EMERALD_BRIGHT)
                    }
                    importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                }, FrameLayout.LayoutParams(dp(20), dp(20), Gravity.CENTER))
            }
        }

        val dayLabel = TextView(this).apply {
            text = when {
                isToday && !isDone -> t("today")
                else -> "D${index + 1}"
            }
            textSize = 10f
            typeface = Typeface.DEFAULT_BOLD
            gravity = if (isGrandDay) Gravity.START else Gravity.CENTER
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            includeFontPadding = false
            setTextColor(
                when {
                    isToday && !isDone -> COLOR_CORAL_START
                    isDone -> COLOR_EMERALD_BRIGHT
                    isGrandDay -> COLOR_GOLD
                    else -> COLOR_TEXT_MUTED
                }
            )
        }

        val rewardLabel = TextView(this).apply {
            text = compactReward
            typeface = Typeface.DEFAULT_BOLD
            gravity = if (isGrandDay) Gravity.START else Gravity.CENTER
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            includeFontPadding = false
            setTextColor(
                when {
                    isToday && !isDone -> Color.WHITE
                    isDone -> COLOR_EMERALD_BRIGHT
                    isGrandDay -> COLOR_GOLD
                    else -> COLOR_TEXT_PRIMARY
                }
            )
            setAutoSizeTextTypeUniformWithConfiguration(
                if (isGrandDay) 12 else 10,
                if (isGrandDay) 16 else 13,
                1,
                TypedValue.COMPLEX_UNIT_SP,
            )
        }

        if (isGrandDay) {
            val textCol = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_VERTICAL
                addView(dayLabel, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
                addView(rewardLabel, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(22)).apply { topMargin = dp(3) })
            }
            tile.addView(iconSlot, LinearLayout.LayoutParams(dp(42), dp(42)).apply { marginEnd = dp(8) })
            tile.addView(textCol, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        } else {
            tile.addView(dayLabel, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            tile.addView(iconSlot, LinearLayout.LayoutParams(dp(30), dp(30)).apply { topMargin = dp(5); bottomMargin = dp(5) })
            tile.addView(rewardLabel, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(18)))
        }
        return tile
    }

    return LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        val row1 = LinearLayout(this@createRocketLightCheckinStrip).apply {
            orientation = LinearLayout.HORIZONTAL
            for (i in 0..3) {
                addView(createTile(i, isGrandDay = false), LinearLayout.LayoutParams(0, dp(88), 1f).apply {
                    if (i > 0) marginStart = dp(6)
                })
            }
        }
        val row2 = LinearLayout(this@createRocketLightCheckinStrip).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(createTile(4, isGrandDay = false), LinearLayout.LayoutParams(0, dp(88), 1f))
            addView(createTile(5, isGrandDay = false), LinearLayout.LayoutParams(0, dp(88), 1f).apply { marginStart = dp(6) })
            addView(createTile(6, isGrandDay = true), LinearLayout.LayoutParams(0, dp(88), 2f).apply { marginStart = dp(6) })
        }
        addView(row1, matchParams(bottom = 6))
        addView(row2, matchParams())
    }
}
