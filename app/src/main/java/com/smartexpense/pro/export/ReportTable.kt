package com.smartexpense.pro.export

import com.smartexpense.pro.core.Money
import java.util.Locale

sealed interface Cell {
    data class Text(val value: String) : Cell
    data class Amount(val paise: Long) : Cell
    data class Count(val value: Long) : Cell
    data class Percent(val value: Double?) : Cell

    fun display(): String = when (this) {
        is Text -> value
        is Amount -> Money.format(paise)
        is Count -> value.toString()
        is Percent -> value?.let { String.format(Locale.US, "%.1f%%", it) } ?: "—"
    }

    /** Value written to CSV: machine-readable (no currency symbol or grouping). */
    fun raw(): String = when (this) {
        is Text -> value
        is Amount -> Money.toInput(paise).let { if (it.contains('.')) it.padEnd(it.indexOf('.') + 3, '0') else "$it.00" }
        is Count -> value.toString()
        is Percent -> value?.let { String.format(Locale.US, "%.2f", it) } ?: ""
    }

    val isNumeric: Boolean get() = this !is Text
}

/** Chart data shown on screen (exporters print the same numbers as tables). */
sealed interface ReportChart {
    data class Bars(val labels: List<String>, val a: List<Long>, val b: List<Long>, val aLabel: String, val bLabel: String) : ReportChart
    data class Shares(val items: List<Pair<String, Long>>) : ReportChart
}

/**
 * A rendered report, independent of output format. Structure (same order on screen, PDF, Excel, CSV):
 * header [title], [meta] lines (business, period, scope, prepared by, generated), [points] (key
 * findings in plain words), [summary] key figures, the main table, then [sections] (breakdowns and
 * the transaction details).
 */
data class ReportTable(
    val title: String,
    val subtitle: String,
    val columns: List<String>,
    val rows: List<List<Cell>>,
    val totals: List<Cell>? = null,
    val summary: List<Pair<String, String>> = emptyList(),
    val sections: List<ReportTable> = emptyList(),
    val meta: List<Pair<String, String>> = emptyList(),
    val points: List<String> = emptyList(),
    val chart: ReportChart? = null,
    /** Labels used by exporters for the structure headings (localised by the caller). */
    val headings: ReportHeadings = ReportHeadings(),
) {
    fun allTables(): List<ReportTable> = listOf(this) + sections.flatMap { it.allTables() }
}

data class ReportHeadings(
    val keyPoints: String = "Key points",
    val summary: String = "Summary",
    val reportDetails: String = "Report details",
    val page: String = "Page",
)
