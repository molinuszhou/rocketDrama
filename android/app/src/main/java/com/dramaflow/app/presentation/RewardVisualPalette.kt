package com.dramaflow.app.presentation

/** Visual-only palette. Sector order must never be used as odds or as a reward selector. */
internal object RewardVisualPalette {
    const val TEAL = 0xFF34D399.toInt()
    const val MINT = 0xFF6EE7B7.toInt()
    const val GOLD = 0xFFF7DC88.toInt()
    const val CORAL = 0xFFFF927A.toInt()
    const val LAVENDER = 0xFFFFDF73.toInt()
    const val SKY = 0xFF7DD3FC.toInt()
    const val INK = 0xFF0D0F14.toInt()
    const val DEEP_TEAL = 0xFF0B3B2E.toInt()
    const val CREAM = 0xFFFFF8E1.toInt()

    private val sectors = intArrayOf(TEAL, GOLD, MINT, CORAL, LAVENDER, SKY)
    fun wheelSectorColor(index: Int): Int = sectors[Math.floorMod(index, sectors.size)]

    /** Keep small-screen spacing a geometric decision, never a source of hidden text clipping. */
    fun wheelDiameterDp(availableWidthDp: Float, preview: Boolean): Int =
        (availableWidthDp - if (preview) 28f else 36f).toInt().coerceIn(80, if (preview) 180 else 288)
}
