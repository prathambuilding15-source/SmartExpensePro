package com.smartexpense.pro

import com.smartexpense.pro.export.Cell
import com.smartexpense.pro.export.CsvExporter
import com.smartexpense.pro.export.ReportTable
import com.smartexpense.pro.export.XlsxExporter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory

class ExportTest {
    private val table = ReportTable(
        "Category report", "01 Dec 2026 – 10 Dec 2026",
        listOf("Category", "Amount", "Count", "Share"),
        listOf(
            listOf(Cell.Text("Rent, office"), Cell.Amount(200_000), Cell.Count(1), Cell.Percent(57.47)),
            listOf(Cell.Text("=HYPERLINK(\"x\")"), Cell.Amount(148_050), Cell.Count(2), Cell.Percent(42.53)),
        ),
        totals = listOf(Cell.Text("Total"), Cell.Amount(348_050), Cell.Count(3), Cell.Percent(100.0)),
        summary = listOf("Net" to "₹1,000.00"),
        points = listOf("Rent is the biggest cost"),
        meta = listOf("Report period" to "01 Dec 2026 – 10 Dec 2026"),
        sections = listOf(ReportTable("વેચાણ <Sales> & more", "", listOf("A"), listOf(listOf(Cell.Text("x"))))),
    )

    @Test fun csvEscapingAndFormulaInjection() {
        assertEquals("\"a,b\"", CsvExporter.escape("a,b"))
        assertEquals("\"say \"\"hi\"\"\"", CsvExporter.escape("say \"hi\""))
        assertEquals("'=1+2", CsvExporter.escape("=1+2"))
        assertEquals("-5.00", CsvExporter.escape("-5.00")) // negative numbers stay numeric
        val csv = CsvExporter.toCsv(table)
        assertTrue(csv.contains("\"Rent, office\",2000.00,1,57.47"))
        assertTrue(csv.contains("\"'=HYPERLINK(\"\"x\"\")\",1480.50,2,42.53"))
        assertTrue(csv.contains("Total,3480.50,3,100.00"))
        assertTrue(csv.contains("## Summary"))
        assertTrue(csv.contains("## Key points"))
        assertTrue(csv.contains("1,Rent is the biggest cost"))
    }

    @Test fun csvHasUtf8Bom() {
        val out = ByteArrayOutputStream(); CsvExporter.write(table, out)
        val b = out.toByteArray()
        assertEquals(0xEF.toByte(), b[0]); assertEquals(0xBB.toByte(), b[1]); assertEquals(0xBF.toByte(), b[2])
    }

    @Test fun columnNames() {
        assertEquals("A", XlsxExporter.colName(0)); assertEquals("Z", XlsxExporter.colName(25))
        assertEquals("AA", XlsxExporter.colName(26)); assertEquals("AZ", XlsxExporter.colName(51)); assertEquals("BA", XlsxExporter.colName(52))
    }

    @Test fun xlsxIsValidZipWithWellFormedXml() {
        val out = ByteArrayOutputStream(); XlsxExporter.write(table, out)
        val entries = mutableMapOf<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(out.toByteArray())).use { z ->
            while (true) { val e = z.nextEntry ?: break; entries[e.name] = z.readBytes() }
        }
        listOf("[Content_Types].xml", "_rels/.rels", "xl/workbook.xml", "xl/_rels/workbook.xml.rels", "xl/styles.xml", "xl/worksheets/sheet1.xml", "xl/worksheets/sheet2.xml", "xl/worksheets/sheet3.xml")
            .forEach { assertTrue("missing $it", it in entries) }
        val f = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
        entries.filterKeys { it.endsWith(".xml") || it.endsWith(".rels") }.forEach { (name, bytes) ->
            f.newDocumentBuilder().parse(ByteArrayInputStream(bytes)) // throws if malformed
            assertTrue(name, bytes.isNotEmpty())
        }
        val summarySheet = String(entries.getValue("xl/worksheets/sheet1.xml"), Charsets.UTF_8)
        assertTrue(summarySheet.contains("Category report"))
        assertTrue(summarySheet.contains("Net"))
        val sheet = String(entries.getValue("xl/worksheets/sheet2.xml"), Charsets.UTF_8)
        assertTrue(sheet.contains("state=\"frozen\""))
        assertTrue(sheet.contains("<v>2000.00</v>"))                 // numeric amount cell, not text
        assertTrue(sheet.contains("=HYPERLINK(&quot;x&quot;)"))       // stored as escaped inline text
        val wb = String(entries.getValue("xl/workbook.xml"), Charsets.UTF_8)
        assertTrue(wb.contains("વેચાણ &lt;Sales&gt; &amp; more"))
    }
}
