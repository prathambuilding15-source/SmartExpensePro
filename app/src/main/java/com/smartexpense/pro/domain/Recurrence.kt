package com.smartexpense.pro.domain

import java.time.LocalDate
import java.time.temporal.ChronoUnit

object RecurrenceMath {
    /** The nth occurrence counted from [start] (n = 0 is start). Months/years are computed from start to avoid day drift. */
    fun occurrence(start: LocalDate, f: Frequency, interval: Int, n: Long): LocalDate = when (f) {
        Frequency.DAILY -> start.plusDays(n * interval)
        Frequency.WEEKLY -> start.plusWeeks(n * interval)
        Frequency.MONTHLY -> start.plusMonths(n * interval)
        Frequency.YEARLY -> start.plusYears(n * interval)
    }

    /** First occurrence strictly after [after]. */
    fun nextAfter(start: LocalDate, f: Frequency, interval: Int, after: LocalDate): LocalDate {
        require(interval >= 1)
        if (after.isBefore(start)) return start
        val unit = when (f) {
            Frequency.DAILY -> ChronoUnit.DAYS
            Frequency.WEEKLY -> ChronoUnit.WEEKS
            Frequency.MONTHLY -> ChronoUnit.MONTHS
            Frequency.YEARLY -> ChronoUnit.YEARS
        }
        var n = (unit.between(start, after) / interval).coerceAtLeast(0)
        var d = occurrence(start, f, interval, n)
        while (!d.isAfter(after)) {
            n++
            d = occurrence(start, f, interval, n)
        }
        return d
    }

    /** All occurrences in [from]..[to] inclusive, starting at [firstDue]. Bounded to [limit]. */
    fun dueBetween(start: LocalDate, f: Frequency, interval: Int, firstDue: LocalDate, to: LocalDate, end: LocalDate?, limit: Int = 400): List<LocalDate> {
        val out = mutableListOf<LocalDate>()
        var d = firstDue
        while (!d.isAfter(to) && (end == null || !d.isAfter(end)) && out.size < limit) {
            out += d
            d = nextAfter(start, f, interval, d)
        }
        return out
    }
}
