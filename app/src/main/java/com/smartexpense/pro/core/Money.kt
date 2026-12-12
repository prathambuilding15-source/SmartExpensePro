package com.smartexpense.pro.core

import java.math.BigDecimal
import java.math.RoundingMode

/**
 * All money is stored as Long paise (1 rupee = 100 paise) to avoid floating point errors.
 */
object Money {
    /**
     * Indian digit grouping (1,23,45,678.90) implemented by hand: java.text.DecimalFormat on the
     * JVM ignores the secondary grouping size, so results would differ between device and tests.
     */
    fun format(paise: Long, withSymbol: Boolean = true): String {
        val negative = paise < 0
        val abs = if (paise == Long.MIN_VALUE) Long.MAX_VALUE else kotlin.math.abs(paise)
        val rupees = (abs / 100).toString()
        val fraction = (abs % 100).toString().padStart(2, '0')
        val grouped = if (rupees.length <= 3) rupees else {
            val head = rupees.dropLast(3)
            head.reversed().chunked(2).joinToString(",").reversed() + "," + rupees.takeLast(3)
        }
        return (if (negative) "-" else "") + (if (withSymbol) "₹" else "") + grouped + "." + fraction
    }

    /** Compact form for chart labels: ₹1.2K, ₹3.4L, ₹1.1Cr (Indian units). */
    fun compact(paise: Long): String {
        val rupees = paise / 100.0
        val abs = kotlin.math.abs(rupees)
        val sign = if (rupees < 0) "-" else ""
        return when {
            abs >= 1_00_00_000 -> sign + "₹" + oneDecimal(abs / 1_00_00_000) + "Cr"
            abs >= 1_00_000 -> sign + "₹" + oneDecimal(abs / 1_00_000) + "L"
            abs >= 1_000 -> sign + "₹" + oneDecimal(abs / 1_000) + "K"
            else -> sign + "₹" + abs.toLong()
        }
    }

    private fun oneDecimal(v: Double): String =
        BigDecimal.valueOf(v).setScale(1, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()

    /** Parses user input like "1,250.50" into paise. Returns null for invalid input. */
    fun parse(input: String): Long? {
        val cleaned = input.trim().replace(",", "").replace("₹", "")
        if (cleaned.isEmpty()) return null
        return try {
            val bd = BigDecimal(cleaned)
            if (bd.scale() > 2) return null
            bd.movePointRight(2).longValueExact()
        } catch (e: NumberFormatException) {
            null
        } catch (e: ArithmeticException) {
            null
        }
    }

    /** Plain editable text (no grouping) for prefilling text fields. */
    fun toInput(paise: Long): String =
        BigDecimal.valueOf(paise).movePointLeft(2).stripTrailingZeros().toPlainString()

    fun toRupeesDouble(paise: Long): Double = paise / 100.0
}

/** GST helpers. Rates are stored in basis points (1800 = 18%). */
object Gst {
    val STANDARD_RATES_BP = listOf(0, 500, 1200, 1800, 2800)

    data class Split(val taxable: Long, val gst: Long, val total: Long)

    fun compute(amount: Long, rateBp: Int, inclusive: Boolean): Split {
        if (rateBp <= 0) return Split(amount, 0, amount)
        return if (inclusive) {
            // taxable = total * 10000 / (10000 + rate), rounded half-up
            val taxable = BigDecimal.valueOf(amount).multiply(BigDecimal(10000))
                .divide(BigDecimal(10000 + rateBp), 0, RoundingMode.HALF_UP).toLong()
            Split(taxable, amount - taxable, amount)
        } else {
            val gst = BigDecimal.valueOf(amount).multiply(BigDecimal(rateBp))
                .divide(BigDecimal(10000), 0, RoundingMode.HALF_UP).toLong()
            Split(amount, gst, amount + gst)
        }
    }

    fun label(rateBp: Int): String =
        BigDecimal(rateBp).movePointLeft(2).stripTrailingZeros().toPlainString() + "%"
}
