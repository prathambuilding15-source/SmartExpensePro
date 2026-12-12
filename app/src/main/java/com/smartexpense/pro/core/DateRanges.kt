package com.smartexpense.pro.core

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.util.Locale

/** Inclusive [start, end] millisecond range. */
data class DateRange(val start: Long, val end: Long) {
    val days: Long get() = ((end - start) / 86_400_000L) + 1
    operator fun contains(t: Long) = t in start..end
}

enum class PeriodPreset { TODAY, YESTERDAY, THIS_WEEK, LAST_7_DAYS, THIS_MONTH, LAST_MONTH, THIS_QUARTER, THIS_YEAR, FINANCIAL_YEAR, CUSTOM }

enum class Granularity { DAY, WEEK, MONTH, YEAR }

object DateRanges {
    var zone: ZoneId = ZoneId.systemDefault()

    fun startOfDay(d: LocalDate): Long = d.atStartOfDay(zone).toInstant().toEpochMilli()
    fun endOfDay(d: LocalDate): Long = d.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli() - 1
    fun toLocalDate(millis: Long): LocalDate = Instant.ofEpochMilli(millis).atZone(zone).toLocalDate()
    fun of(from: LocalDate, to: LocalDate) = DateRange(startOfDay(from), endOfDay(to))

    fun forPreset(preset: PeriodPreset, today: LocalDate = LocalDate.now(zone), custom: DateRange? = null): DateRange =
        when (preset) {
            PeriodPreset.TODAY -> of(today, today)
            PeriodPreset.YESTERDAY -> today.minusDays(1).let { of(it, it) }
            PeriodPreset.THIS_WEEK -> of(today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)), today)
            PeriodPreset.LAST_7_DAYS -> of(today.minusDays(6), today)
            PeriodPreset.THIS_MONTH -> of(today.withDayOfMonth(1), today)
            PeriodPreset.LAST_MONTH -> {
                val first = today.minusMonths(1).withDayOfMonth(1)
                of(first, first.with(TemporalAdjusters.lastDayOfMonth()))
            }
            PeriodPreset.THIS_QUARTER -> {
                val qStartMonth = ((today.monthValue - 1) / 3) * 3 + 1
                of(LocalDate.of(today.year, qStartMonth, 1), today)
            }
            PeriodPreset.THIS_YEAR -> of(today.withDayOfYear(1), today)
            PeriodPreset.FINANCIAL_YEAR -> of(financialYearStart(today), today)
            PeriodPreset.CUSTOM -> custom ?: of(today.withDayOfMonth(1), today)
        }

    /** Indian financial year starts on 1 April. */
    fun financialYearStart(d: LocalDate): LocalDate =
        if (d.monthValue >= 4) LocalDate.of(d.year, 4, 1) else LocalDate.of(d.year - 1, 4, 1)

    /** The range of equal length immediately before [r], used for comparisons. */
    fun previous(r: DateRange): DateRange {
        val from = toLocalDate(r.start)
        val to = toLocalDate(r.end)
        val len = java.time.temporal.ChronoUnit.DAYS.between(from, to) + 1
        return of(from.minusDays(len), from.minusDays(1))
    }

    fun bucketStart(d: LocalDate, g: Granularity): LocalDate = when (g) {
        Granularity.DAY -> d
        Granularity.WEEK -> d.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        Granularity.MONTH -> d.withDayOfMonth(1)
        Granularity.YEAR -> d.withDayOfYear(1)
    }

    fun nextBucket(d: LocalDate, g: Granularity): LocalDate = when (g) {
        Granularity.DAY -> d.plusDays(1)
        Granularity.WEEK -> d.plusWeeks(1)
        Granularity.MONTH -> d.plusMonths(1)
        Granularity.YEAR -> d.plusYears(1)
    }

    fun bucketLabel(d: LocalDate, g: Granularity, locale: Locale = Locale.getDefault()): String = when (g) {
        Granularity.DAY -> d.format(DateTimeFormatter.ofPattern("dd MMM", locale))
        Granularity.WEEK -> "W" + d.format(DateTimeFormatter.ofPattern("dd MMM", locale))
        Granularity.MONTH -> d.format(DateTimeFormatter.ofPattern("MMM yy", locale))
        Granularity.YEAR -> d.year.toString()
    }

    fun formatDate(millis: Long, locale: Locale = Locale.getDefault()): String =
        toLocalDate(millis).format(DateTimeFormatter.ofPattern("dd MMM yyyy", locale))

    fun formatDateTime(millis: Long, locale: Locale = Locale.getDefault()): String =
        Instant.ofEpochMilli(millis).atZone(zone).format(DateTimeFormatter.ofPattern("dd MMM yyyy, HH:mm", locale))

    fun autoGranularity(r: DateRange): Granularity = when {
        r.days <= 31 -> Granularity.DAY
        r.days <= 120 -> Granularity.WEEK
        r.days <= 800 -> Granularity.MONTH
        else -> Granularity.YEAR
    }
}
