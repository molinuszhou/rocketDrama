package com.dramaflow.app.presentation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.pow

class RewardVisualPaletteTest {
    @Test fun `six prize sectors use distinct colours with teal as primary`() {
        val colours = (0 until 6).map(RewardVisualPalette::wheelSectorColor)
        assertEquals(6, colours.toSet().size)
        assertEquals(RewardVisualPalette.TEAL, colours.first())
        assertTrue(colours.containsAll(listOf(RewardVisualPalette.GOLD, RewardVisualPalette.CORAL,
            RewardVisualPalette.LAVENDER, RewardVisualPalette.SKY)))
    }

    @Test fun `all prize label backgrounds keep dark ink legible`() {
        (0 until 6).forEach { index ->
            val ratio = contrast(RewardVisualPalette.INK, RewardVisualPalette.wheelSectorColor(index))
            assertTrue("Sector $index contrast $ratio", ratio >= 7.0)
        }
    }

    @Test fun `sector cycling remains stable and never maps to prize probabilities`() {
        (0 until 6).forEach { index ->
            assertEquals(RewardVisualPalette.wheelSectorColor(index), RewardVisualPalette.wheelSectorColor(index + 6))
        }
        assertEquals(RewardVisualPalette.wheelSectorColor(5), RewardVisualPalette.wheelSectorColor(-1))
    }

    @Test fun `preview and full wheel sizes stay within their width allowances`() {
        listOf(140f, 180f, 280f, 320f, 360f, 412f, 600f, 840f).forEach { width ->
            assertTrue(RewardVisualPalette.wheelDiameterDp(width, true) <= width - 28f)
            assertTrue(RewardVisualPalette.wheelDiameterDp(width, false) <= width - 36f)
        }
        assertEquals(180, RewardVisualPalette.wheelDiameterDp(840f, true))
        assertEquals(288, RewardVisualPalette.wheelDiameterDp(840f, false))
    }

    private fun contrast(a: Int, b: Int): Double {
        val left = luminance(a)
        val right = luminance(b)
        return (maxOf(left, right) + .05) / (minOf(left, right) + .05)
    }
    private fun luminance(colour: Int): Double {
        fun channel(shift: Int): Double {
            val value = ((colour ushr shift) and 255) / 255.0
            return if (value <= .04045) value / 12.92 else ((value + .055) / 1.055).pow(2.4)
        }
        return .2126 * channel(16) + .7152 * channel(8) + .0722 * channel(0)
    }
}
