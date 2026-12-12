package com.smartexpense.pro

import com.smartexpense.pro.core.Gst
import com.smartexpense.pro.core.Money
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MoneyAndGstTest {
    @Test fun formatsIndianGrouping() {
        assertEquals("₹1,23,456.78", Money.format(12_345_678))
        assertEquals("₹0.05", Money.format(5))
        assertEquals("-₹1,000.00", Money.format(-100_000))
        assertEquals("₹12,34,56,789.00", Money.format(123_456_789_00))
        assertEquals("₹999.99", Money.format(99_999))
        assertEquals("1,000.00", Money.format(100_000, withSymbol = false))
    }

    @Test fun parsesUserInput() {
        assertEquals(125_050L, Money.parse("1,250.50"))
        assertEquals(100L, Money.parse("1"))
        assertEquals(10L, Money.parse("0.1"))
        assertNull(Money.parse("1.234"))   // more than 2 decimals rejected
        assertNull(Money.parse("abc"))
        assertNull(Money.parse(""))
    }

    @Test fun compactUsesIndianUnits() {
        assertEquals("₹1.5K", Money.compact(150_000))
        assertEquals("₹2.5L", Money.compact(25_000_000))
        assertEquals("₹1Cr", Money.compact(1_000_000_000))
        assertEquals("₹999", Money.compact(99_900))
    }

    @Test fun inputRoundTrip() {
        assertEquals("1250.5", Money.toInput(125_050))
        assertEquals(125_050L, Money.parse(Money.toInput(125_050)))
    }

    @Test fun gstInclusive18() {
        // ₹1,180 incl. 18% -> taxable 1,000, GST 180
        val s = Gst.compute(118_000, 1800, inclusive = true)
        assertEquals(100_000L, s.taxable); assertEquals(18_000L, s.gst); assertEquals(118_000L, s.total)
    }

    @Test fun gstExclusive5() {
        val s = Gst.compute(100_000, 500, inclusive = false)
        assertEquals(100_000L, s.taxable); assertEquals(5_000L, s.gst); assertEquals(105_000L, s.total)
    }

    @Test fun gstRoundingHalfUpAndAlwaysBalances() {
        for (amount in listOf(1L, 99L, 101L, 333L, 12_345L, 99_999L)) {
            for (rate in Gst.STANDARD_RATES_BP) {
                val inc = Gst.compute(amount, rate, true)
                assertEquals("inclusive total must equal input", amount, inc.taxable + inc.gst)
                val exc = Gst.compute(amount, rate, false)
                assertEquals(exc.taxable + exc.gst, exc.total)
            }
        }
        // 12% inclusive on ₹10.00: taxable = 1000*10000/11200 = 892.857 -> 893, gst 107
        val s = Gst.compute(1_000, 1200, true)
        assertEquals(893L, s.taxable); assertEquals(107L, s.gst)
    }

    @Test fun gstLabel() {
        assertEquals("18%", Gst.label(1800)); assertEquals("0.25%", Gst.label(25))
    }
}
