package com.dramaflow.app.presentation

import org.junit.Assert.assertEquals
import org.junit.Test
import java.math.BigDecimal

class MarketFormattingTest {
    @Test fun `indonesian rupiah formats compactly with local rb and jt units`() {
        assertEquals("Rp500", MarketFormatting.formatCompactCurrency("IDR", "Rp", 0, BigDecimal("500")))
        assertEquals("Rp5rb", MarketFormatting.formatCompactCurrency("IDR", "Rp", 0, BigDecimal("5000")))
        assertEquals("Rp12,5rb", MarketFormatting.formatCompactCurrency("IDR", "Rp", 0, BigDecimal("12500")))
        assertEquals("Rp1,5jt", MarketFormatting.formatCompactCurrency("IDR", "Rp", 0, BigDecimal("1500000")))
        assertEquals("Rp3jt", MarketFormatting.formatCompactCurrency("IDR", "Rp", 0, BigDecimal("3000000")))
    }

    @Test fun `brazilian real drops trailing zero cents and keeps fractional cents`() {
        assertEquals("R$10", MarketFormatting.formatCompactCurrency("BRL", "R$", 2, BigDecimal("10.00")))
        assertEquals("R$2,50", MarketFormatting.formatCompactCurrency("BRL", "R$", 2, BigDecimal("2.50")))
        assertEquals("R$500", MarketFormatting.formatCompactCurrency("BRL", "R$", 2, BigDecimal("500.00")))
    }

    @Test fun `usd drops whole zero cents and compacts large amounts`() {
        assertEquals("$5", MarketFormatting.formatCompactCurrency("USD", "$", 2, BigDecimal("5.00")))
        assertEquals("$1.50", MarketFormatting.formatCompactCurrency("USD", "$", 2, BigDecimal("1.50")))
        assertEquals("$15K", MarketFormatting.formatCompactCurrency("USD", "$", 2, BigDecimal("15000")))
    }

    @Test fun `negative values clamp safely to zero`() {
        assertEquals("Rp0", MarketFormatting.formatCompactCurrency("IDR", "Rp", 0, BigDecimal("-100")))
        assertEquals("$0", MarketFormatting.formatCompactCurrency("USD", "$", 2, BigDecimal("-5.25")))
    }
}
