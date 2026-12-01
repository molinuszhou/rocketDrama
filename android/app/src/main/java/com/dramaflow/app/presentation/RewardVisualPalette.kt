package com.dramaflow.app.presentation

/** Visual-only palette. Sector order must never be used as odds or as a reward selector. */
internal object RewardVisualPalette {
    const val TEAL = 0xFF5DE0BE.toInt()
    const val MINT = 0xFFBAF4D8.toInt()
    const val GOLD = 0xFFFFD278.toInt()
    const val CORAL = 0xFFFFAA91.toInt()
    const val LAVENDER = 0xFFC9B7F5.toInt()
    const val SKY = 0xFFA6DEEF.toInt()
    const val INK = 0xFF15171C.toInt()
    const val DEEP_TEAL = 0xFF176B56.toInt()
    const val CREAM = 0xFFFFFAEF.toInt()

    private val sectors = intArrayOf(TEAL, GOLD, MINT, CORAL, LAVENDER, SKY)
    fun wheelSectorColor(index: Int): Int = sectors[Math.floorMod(index, sectors.size)]

    /** Keep small-screen spacing a geometric decision, never a source of hidden text clipping. */
    fun wheelDiameterDp(availableWidthDp: Float, preview: Boolean): Int =
        (availableWidthDp - if (preview) 28f else 36f).toInt().coerceIn(80, if (preview) 180 else 288)
}
