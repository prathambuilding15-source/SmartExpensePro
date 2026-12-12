package com.smartexpense.pro

import com.smartexpense.pro.domain.FieldError
import com.smartexpense.pro.domain.Frequency
import com.smartexpense.pro.domain.RecurrenceMath
import com.smartexpense.pro.domain.SplitInput
import com.smartexpense.pro.domain.TransactionDraft
import com.smartexpense.pro.domain.TransactionValidator
import com.smartexpense.pro.domain.TxField
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class ValidationAndRecurrenceTest {
    private val now = 1_800_000_000_000L
    private val ok = TransactionDraft(title = "Rent", amount = 100_000, categoryId = 1, date = now - 1000, paidNow = 100_000)

    @Test fun validDraftHasNoErrors() {
        assertTrue(TransactionValidator.validate(ok, now).isEmpty())
    }

    @Test fun requiredAndRangeErrors() {
        val e = TransactionValidator.validate(TransactionDraft(title = " ", amount = 0, categoryId = null, date = now + 86_400_000), now)
        assertEquals(FieldError.REQUIRED, e[TxField.TITLE])
        assertEquals(FieldError.AMOUNT_INVALID, e[TxField.AMOUNT])
        assertEquals(FieldError.REQUIRED, e[TxField.CATEGORY])
        assertEquals(FieldError.DATE_IN_FUTURE, e[TxField.DATE])
        assertEquals(FieldError.AMOUNT_TOO_LARGE, TransactionValidator.validate(ok.copy(amount = TransactionValidator.MAX_AMOUNT + 1), now)[TxField.AMOUNT])
        assertEquals(FieldError.TOO_LONG, TransactionValidator.validate(ok.copy(title = "x".repeat(81)), now)[TxField.TITLE])
    }

    @Test fun partialPaymentRules() {
        assertTrue(TransactionValidator.validate(ok.copy(paidNow = 40_000), now).isEmpty())
        assertTrue(TransactionValidator.validate(ok.copy(paidNow = 0), now).isEmpty())
        assertEquals(FieldError.PAID_EXCEEDS_TOTAL, TransactionValidator.validate(ok.copy(paidNow = 100_001), now)[TxField.PAID])
        assertEquals(FieldError.PAID_NEGATIVE, TransactionValidator.validate(ok.copy(paidNow = -1), now)[TxField.PAID])
        // GST exclusive: total is 105,000 so paying 105,000 is valid
        assertTrue(TransactionValidator.validate(ok.copy(gstRateBp = 500, gstInclusive = false, paidNow = 105_000), now).isEmpty())
        // Editing: new total below already-paid is rejected
        assertEquals(FieldError.AMOUNT_BELOW_PAID, TransactionValidator.validate(ok.copy(id = 9, amount = 50_000), now, alreadyPaid = 60_000)[TxField.AMOUNT])
    }

    @Test fun subcategoryMustBelongToCategory() {
        assertEquals(FieldError.SUBCATEGORY_MISMATCH, TransactionValidator.validate(ok.copy(subcategoryId = 5), now, subcategoryParentId = 2)[TxField.SUBCATEGORY])
        assertTrue(TransactionValidator.validate(ok.copy(subcategoryId = 5), now, subcategoryParentId = 1).isEmpty())
    }

    @Test fun splitRules() {
        val good = ok.copy(splits = listOf(SplitInput("Me", null, 60_000, true), SplitInput("Asha", null, 40_000, false)))
        assertTrue(TransactionValidator.validate(good, now).isEmpty())
        assertEquals(FieldError.SPLIT_SUM_MISMATCH, TransactionValidator.validate(good.copy(splits = good.splits.dropLast(1)), now)[TxField.SPLITS])
        assertEquals(FieldError.SPLIT_NAME_REQUIRED, TransactionValidator.validate(good.copy(splits = listOf(SplitInput("", null, 100_000, false))), now)[TxField.SPLITS])
        assertEquals(FieldError.SPLIT_SHARE_INVALID, TransactionValidator.validate(good.copy(splits = listOf(SplitInput("A", null, 100_000, false), SplitInput("B", null, 0, false))), now)[TxField.SPLITS])
    }

    @Test fun equalSharesDistributeRemainder() {
        assertEquals(listOf(3_334L, 3_333L, 3_333L), TransactionValidator.equalShares(10_000, 3))
        assertEquals(10_000L, TransactionValidator.equalShares(10_000, 7).sum())
        assertEquals(listOf(1L, 0L), TransactionValidator.equalShares(1, 2))
    }

    @Test fun monthlyRecurrenceDoesNotDrift() {
        val start = LocalDate.of(2026, 1, 31)
        val feb = RecurrenceMath.nextAfter(start, Frequency.MONTHLY, 1, start)
        assertEquals(LocalDate.of(2026, 2, 28), feb)
        val mar = RecurrenceMath.nextAfter(start, Frequency.MONTHLY, 1, feb)
        assertEquals(LocalDate.of(2026, 3, 31), mar) // back to the 31st, not the 28th
    }

    @Test fun dueBetweenRespectsEndAndInterval() {
        val start = LocalDate.of(2026, 1, 1)
        val due = RecurrenceMath.dueBetween(start, Frequency.WEEKLY, 2, start, LocalDate.of(2026, 3, 1), end = null)
        assertEquals(LocalDate.of(2026, 1, 15), due[1])
        assertEquals(5, due.size) // Jan 1, 15, 29, Feb 12, 26
        val capped = RecurrenceMath.dueBetween(start, Frequency.DAILY, 1, start, LocalDate.of(2026, 12, 31), end = LocalDate.of(2026, 1, 10))
        assertEquals(10, capped.size)
        val yearly = RecurrenceMath.nextAfter(LocalDate.of(2024, 2, 29), Frequency.YEARLY, 1, LocalDate.of(2024, 2, 29))
        assertEquals(LocalDate.of(2025, 2, 28), yearly)
        assertEquals(start, RecurrenceMath.nextAfter(start, Frequency.MONTHLY, 1, start.minusDays(5)))
    }
}
