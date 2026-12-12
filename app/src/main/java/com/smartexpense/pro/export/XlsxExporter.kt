package com.smartexpense.pro.export

import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Minimal, dependency-free Office Open XML (.xlsx) writer. One worksheet per table/section,
 * inline strings, numeric cells for amounts (in rupees with ₹ number format), bold header row.
 */
object XlsxExporter {
    private fun xml(s: String): String = buildString(s.length) {
        for (c in s) when {
            c == '&' -> append("&amp;")
            c == '<' -> append("&lt;")
            c == '>' -> append("&gt;")
            c == '"' -> append("&quot;")
            c == '\t' || c == '\n' || c == '\r' -> append(c)
            c < ' ' -> {} // strip control characters invalid in XML 1.0
            else -> append(c)
        }
    }

    fun colName(index: Int): String {
        var n = index + 1
        val sb = StringBuilder()
        while (n > 0) {
            val rem = (n - 1) % 26
            sb.insert(0, ('A' + rem))
            n = (n - 1) / 26
        }
        return sb.toString()
    }

    private fun sheetName(raw: String, used: MutableSet<String>): String {
        var base = raw.replace(Regex("[\\[\\]:*?/\\\\]"), " ").trim().take(28).ifEmpty { "Sheet" }
        var name = base
        var i = 2
        while (!used.add(name.lowercase())) { name = base.take(25) + " " + i++ }
        return name
    }

    // style 0 default, 1 bold, 2 currency, 3 bold currency, 4 percent(0.0%), 5 bold title
    private const val STYLES = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
<numFmts count="2"><numFmt numFmtId="164" formatCode="&quot;₹&quot;#,##0.00;[Red]-&quot;₹&quot;#,##0.00"/><numFmt numFmtId="165" formatCode="0.0&quot;%&quot;"/></numFmts>
<fonts count="5"><font><sz val="11"/><name val="Calibri"/></font><font><b/><sz val="11"/><name val="Calibri"/></font><font><b/><sz val="16"/><color rgb="FF0A1F44"/><name val="Calibri"/></font><font><b/><sz val="12"/><color rgb="FF1D4ED8"/><name val="Calibri"/></font><font><sz val="10"/><color rgb="FF475569"/><name val="Calibri"/></font></fonts>
<fills count="3"><fill><patternFill patternType="none"/></fill><fill><patternFill patternType="gray125"/></fill><fill><patternFill patternType="solid"><fgColor rgb="FFDBE7FF"/><bgColor indexed="64"/></patternFill></fill></fills>
<borders count="1"><border><left/><right/><top/><bottom/><diagonal/></border></borders>
<cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs>
<cellXfs count="9">
<xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/>
<xf numFmtId="0" fontId="1" fillId="2" borderId="0" xfId="0" applyFont="1" applyFill="1"/>
<xf numFmtId="164" fontId="0" fillId="0" borderId="0" xfId="0" applyNumberFormat="1"/>
<xf numFmtId="164" fontId="1" fillId="2" borderId="0" xfId="0" applyNumberFormat="1" applyFont="1" applyFill="1"/>
<xf numFmtId="165" fontId="0" fillId="0" borderId="0" xfId="0" applyNumberFormat="1"/>
<xf numFmtId="0" fontId="2" fillId="0" borderId="0" xfId="0" applyFont="1"/>
<xf numFmtId="0" fontId="3" fillId="0" borderId="0" xfId="0" applyFont="1"/>
<xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0" applyAlignment="1"><alignment wrapText="1" vertical="top"/></xf>
<xf numFmtId="0" fontId="4" fillId="0" borderId="0" xfId="0" applyFont="1"/>
</cellXfs>
<cellStyles count="1"><cellStyle name="Normal" xfId="0" builtinId="0"/></cellStyles>
</styleSheet>"""

    private fun cellXml(ref: String, c: Cell, bold: Boolean): String = when (c) {
        is Cell.Text -> "<c r=\"$ref\" t=\"inlineStr\"${if (bold) " s=\"1\"" else ""}><is><t xml:space=\"preserve\">${xml(c.value)}</t></is></c>"
        is Cell.Amount -> "<c r=\"$ref\" s=\"${if (bold) 3 else 2}\"><v>${c.raw()}</v></c>"
        is Cell.Count -> "<c r=\"$ref\"${if (bold) " s=\"1\"" else ""}><v>${c.value}</v></c>"
        is Cell.Percent -> if (c.value == null) "<c r=\"$ref\"/>" else "<c r=\"$ref\" s=\"4\"><v>${c.raw()}</v></c>"
    }

    private fun styled(ref: String, text: String, style: Int) =
        "<c r=\"$ref\" t=\"inlineStr\" s=\"$style\"><is><t xml:space=\"preserve\">${xml(text)}</t></is></c>"

    /** First sheet: report header, meta, numbered key points and summary figures. */
    fun summarySheetXml(t: ReportTable): String {
        val sb = StringBuilder()
        sb.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        sb.append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">""")
        sb.append("<cols><col min=\"1\" max=\"1\" width=\"34\" customWidth=\"1\"/><col min=\"2\" max=\"2\" width=\"90\" customWidth=\"1\"/></cols><sheetData>")
        var r = 1
        fun row(content: String) { sb.append("<row r=\"$r\">$content</row>"); r++ }
        row(styled("A$r", t.title, 5))
        if (t.subtitle.isNotEmpty()) row(styled("A$r", t.subtitle, 8))
        t.meta.forEach { (k, v) -> row(styled("A$r", k, 1) + styled("B$r", v, 0)) }
        if (t.points.isNotEmpty()) {
            r++; row(styled("A$r", t.headings.keyPoints, 6))
            t.points.forEachIndexed { i, p -> row(styled("A$r", "${i + 1}.", 0) + styled("B$r", p, 7)) }
        }
        if (t.summary.isNotEmpty()) {
            r++; row(styled("A$r", t.headings.summary, 6))
            t.summary.forEach { (k, v) -> row(styled("A$r", k, 1) + styled("B$r", v, 0)) }
        }
        r++; row(styled("A$r", t.headings.reportDetails, 6))
        t.allTables().filter { it.columns.isNotEmpty() }.forEach { tb -> row(styled("A$r", "• " + tb.title, 0) + styled("B$r", "${tb.rows.size} rows", 8)) }
        sb.append("</sheetData></worksheet>")
        return sb.toString()
    }

    fun sheetXml(t: ReportTable): String {
        val sb = StringBuilder()
        sb.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        sb.append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">""")
        val headerRowNo = 3 + (if (t.subtitle.isNotEmpty()) 1 else 0) + t.summary.size
        sb.append("<sheetViews><sheetView workbookViewId=\"0\"><pane ySplit=\"$headerRowNo\" topLeftCell=\"A${headerRowNo + 1}\" activePane=\"bottomLeft\" state=\"frozen\"/></sheetView></sheetViews>")
        val widths = t.columns.indices.map { i ->
            val maxLen = (listOf(t.columns[i].length) + t.rows.map { it.getOrNull(i)?.display()?.length ?: 0 }).max()
            (maxLen + 3).coerceIn(10, 50)
        }
        if (widths.isNotEmpty()) {
            sb.append("<cols>")
            widths.forEachIndexed { i, w -> sb.append("<col min=\"${i + 1}\" max=\"${i + 1}\" width=\"$w\" customWidth=\"1\"/>") }
            sb.append("</cols>")
        }
        sb.append("<sheetData>")
        var r = 1
        sb.append("<row r=\"$r\"><c r=\"A$r\" t=\"inlineStr\" s=\"5\"><is><t xml:space=\"preserve\">${xml(t.title)}</t></is></c></row>"); r++
        if (t.subtitle.isNotEmpty()) { sb.append("<row r=\"$r\">${cellXml("A$r", Cell.Text(t.subtitle), false)}</row>"); r++ }
        for ((k, v) in t.summary) {
            sb.append("<row r=\"$r\">${cellXml("A$r", Cell.Text(k), true)}${cellXml("B$r", Cell.Text(v), false)}</row>"); r++
        }
        r++
        val headerRow = r
        sb.append("<row r=\"$r\">")
        t.columns.forEachIndexed { i, h -> sb.append(cellXml(colName(i) + r, Cell.Text(h), true)) }
        sb.append("</row>"); r++
        for (row in t.rows) {
            sb.append("<row r=\"$r\">")
            row.forEachIndexed { i, c -> sb.append(cellXml(colName(i) + r, c, false)) }
            sb.append("</row>"); r++
        }
        t.totals?.let { tot ->
            sb.append("<row r=\"$r\">")
            tot.forEachIndexed { i, c -> sb.append(cellXml(colName(i) + r, c, true)) }
            sb.append("</row>"); r++
        }
        sb.append("</sheetData>")
        if (t.columns.isNotEmpty() && t.rows.isNotEmpty()) {
            sb.append("<autoFilter ref=\"A$headerRow:${colName(t.columns.size - 1)}${headerRow + t.rows.size}\"/>")
        }
        sb.append("</worksheet>")
        return sb.toString()
    }

    fun write(report: ReportTable, out: OutputStream) {
        // Sheet 1 = Summary; then one sheet per table (main table, breakdowns, transaction details)
        val dataTables = report.allTables().filter { it.columns.isNotEmpty() }.map { if (it === report) it.copy(summary = emptyList()) else it }
        val used = mutableSetOf<String>()
        val names = listOf(sheetName(report.headings.summary, used)) + dataTables.map { sheetName(it.title, used) }
        val sheets: List<String> = listOf(summarySheetXml(report)) + dataTables.map { sheetXml(it) }
        val tables = sheets
        ZipOutputStream(out).use { zip ->
            fun put(path: String, content: String) {
                zip.putNextEntry(ZipEntry(path))
                zip.write(content.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
            put(
                "[Content_Types].xml",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types"><Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Default Extension="xml" ContentType="application/xml"/><Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/><Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>""" +
                    tables.indices.joinToString("") { """<Override PartName="/xl/worksheets/sheet${it + 1}.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>""" } +
                    "</Types>"
            )
            put("_rels/.rels", """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/></Relationships>""")
            put(
                "xl/workbook.xml",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"><sheets>""" +
                    names.mapIndexed { i, n -> """<sheet name="${xml(n)}" sheetId="${i + 1}" r:id="rId${i + 1}"/>""" }.joinToString("") +
                    "</sheets></workbook>"
            )
            put(
                "xl/_rels/workbook.xml.rels",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""" +
                    tables.indices.joinToString("") { """<Relationship Id="rId${it + 1}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet${it + 1}.xml"/>""" } +
                    """<Relationship Id="rId${tables.size + 1}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/></Relationships>"""
            )
            put("xl/styles.xml", STYLES)
            sheets.forEachIndexed { i, x -> put("xl/worksheets/sheet${i + 1}.xml", x) }
        }
    }
}
