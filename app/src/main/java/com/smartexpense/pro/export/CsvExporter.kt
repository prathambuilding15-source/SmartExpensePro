package com.smartexpense.pro.export

import java.io.OutputStream

object CsvExporter {
    fun escape(v: String): String {
        // Neutralise spreadsheet formula injection, then RFC 4180 quoting
        val safe = if (v.isNotEmpty() && v[0] in "=+-@\t\r" && v.toDoubleOrNull() == null) "'$v" else v
        return if (safe.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) "\"" + safe.replace("\"", "\"\"") + "\"" else safe
    }

    fun toCsv(report: ReportTable): String = buildString {
        report.allTables().forEachIndexed { i, t ->
            if (i > 0) append("\r\n")
            append(escape(t.title)).append("\r\n")
            if (t.subtitle.isNotEmpty()) append(escape(t.subtitle)).append("\r\n")
            t.summary.forEach { (k, v) -> append(escape(k)).append(',').append(escape(v)).append("\r\n") }
            append(t.columns.joinToString(",") { escape(it) }).append("\r\n")
            t.rows.forEach { r -> append(r.joinToString(",") { escape(it.raw()) }).append("\r\n") }
            t.totals?.let { r -> append(r.joinToString(",") { escape(it.raw()) }).append("\r\n") }
        }
    }

    fun write(report: ReportTable, out: OutputStream) {
        out.write(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte())) // UTF-8 BOM so Excel reads Gujarati/Hindi correctly
        out.write(toCsv(report).toByteArray(Charsets.UTF_8))
        out.flush()
    }
}
