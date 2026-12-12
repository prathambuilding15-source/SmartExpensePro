package com.smartexpense.pro.export

import java.io.OutputStream

/**
 * Structured CSV: a header block, numbered key points, a summary block, then each table as its own
 * clearly titled block separated by blank lines. Opens cleanly in Excel / Google Sheets.
 */
object CsvExporter {
    fun escape(v: String): String {
        // Neutralise spreadsheet formula injection, then RFC 4180 quoting
        val safe = if (v.isNotEmpty() && v[0] in "=+-@\t\r" && v.toDoubleOrNull() == null) "'$v" else v
        return if (safe.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) "\"" + safe.replace("\"", "\"\"") + "\"" else safe
    }

    fun toCsv(report: ReportTable): String = buildString {
        val nl = "\r\n"
        append(escape(report.title.uppercase())).append(nl)
        if (report.subtitle.isNotEmpty()) append(escape(report.subtitle)).append(nl)
        report.meta.forEach { (k, v) -> append(escape(k)).append(',').append(escape(v)).append(nl) }
        if (report.points.isNotEmpty()) {
            append(nl).append(escape("## " + report.headings.keyPoints)).append(nl)
            report.points.forEachIndexed { i, p -> append(i + 1).append(',').append(escape(p)).append(nl) }
        }
        if (report.summary.isNotEmpty()) {
            append(nl).append(escape("## " + report.headings.summary)).append(nl)
            report.summary.forEach { (k, v) -> append(escape(k)).append(',').append(escape(v)).append(nl) }
        }
        report.allTables().forEach { t ->
            if (t.columns.isEmpty()) return@forEach
            append(nl).append(escape("## " + t.title)).append(nl)
            if (t !== report && t.subtitle.isNotEmpty()) append(escape(t.subtitle)).append(nl)
            if (t !== report) t.summary.forEach { (k, v) -> append(escape(k)).append(',').append(escape(v)).append(nl) }
            append(t.columns.joinToString(",") { escape(it) }).append(nl)
            t.rows.forEach { r -> append(r.joinToString(",") { escape(it.raw()) }).append(nl) }
            t.totals?.let { r -> append(r.joinToString(",") { escape(it.raw()) }).append(nl) }
        }
    }

    fun write(report: ReportTable, out: OutputStream) {
        out.write(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte())) // UTF-8 BOM so Excel reads Gujarati/Hindi correctly
        out.write(toCsv(report).toByteArray(Charsets.UTF_8))
        out.flush()
    }
}
