package com.smartexpense.pro

import com.smartexpense.pro.core.DateRanges
import com.smartexpense.pro.core.Granularity
import com.smartexpense.pro.core.PeriodPreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class DateRangesTest {
    init { TestData }
    private val today = LocalDate.of(2026, 12, 12) // Saturday

    @Test fun presets() {
        val week = DateRanges.forPreset(PeriodPreset.THIS_WEEK, today)
        assertEquals(LocalDate.of(2026, 12, 7), DateRanges.toLocalDate(week.start)) // Monday
        val month = DateRanges.forPreset(PeriodPreset.THIS_MONTH, today)
        assertEquals(LocalDate.of(2026, 12, 1), DateRanges.toLocalDate(month.start))
        assertEquals(today, DateRanges.toLocalDate(month.end))
        val last = DateRanges.forPreset(PeriodPreset.LAST_MONTH, today)
        assertEquals(LocalDate.of(2026, 11, 30), DateRanges.toLocalDate(last.end))
        val q = DateRanges.forPreset(PeriodPreset.THIS_QUARTER, today)
        assertEquals(LocalDate.of(2026, 10, 1), DateRanges.toLocalDate(q.start))
    }

    @Test fun financialYearStartsInApril() {
        assertEquals(LocalDate.of(2026, 4, 1), DateRanges.financialYearStart(today))
        assertEquals(LocalDate.of(2025, 4, 1), DateRanges.financialYearStart(LocalDate.of(2026, 3, 31)))
    }

    @Test fun previousRangeHasEqualLength() {
        val r = DateRanges.of(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 10))
        val p = DateRanges.previous(r)
        assertEquals(LocalDate.of(2026, 11, 21), DateRanges.toLocalDate(p.start))
        assertEquals(LocalDate.of(2026, 11, 30), DateRanges.toLocalDate(p.end))
        assertEquals(r.days, p.days)
    }

    @Test fun rangeIsInclusiveOfWholeEndDay() {
        val r = DateRanges.of(today, today)
        assertTrue(TestData.at(2026, 12, 12) in r)
        assertTrue(DateRanges.endOfDay(today) in r)
        assertEquals(1L, r.days)
    }

    @Test fun buckets() {
        assertEquals(LocalDate.of(2026, 12, 7), DateRanges.bucketStart(today, Granularity.WEEK))
        assertEquals(LocalDate.of(2026, 12, 1), DateRanges.bucketStart(today, Granularity.MONTH))
        assertEquals(Granularity.DAY, DateRanges.autoGranularity(DateRanges.forPreset(PeriodPreset.THIS_MONTH, today)))
        assertEquals(Granularity.MONTH, DateRanges.autoGranularity(DateRanges.forPreset(PeriodPreset.THIS_YEAR, today)))
    }
}
