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

/** A rendered report, independent of output format. */
data class ReportTable(
    val title: String,
    val subtitle: String,
    val columns: List<String>,
    val rows: List<List<Cell>>,
    val totals: List<Cell>? = null,
    val summary: List<Pair<String, String>> = emptyList(),
    val sections: List<ReportTable> = emptyList(),
) {
    fun allTables(): List<ReportTable> = listOf(this) + sections.flatMap { it.allTables() }
}
