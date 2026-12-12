package com.smartexpense.pro.export

import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import java.io.OutputStream

/** Renders a ReportTable to A4 PDF pages with Android's built-in PdfDocument (no network, no libraries). */
object PdfExporter {
    private const val W = 595 // A4 at 72 dpi
    private const val H = 842
    private const val M = 36f

    fun write(report: ReportTable, businessName: String, generatedLine: String, out: OutputStream) {
        val doc = PdfDocument()
        val titleP = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 16f; typeface = Typeface.DEFAULT_BOLD; color = Color.rgb(11, 93, 75) }
        val subP = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 9f; color = Color.DKGRAY }
        val headP = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 9f; typeface = Typeface.DEFAULT_BOLD; color = Color.WHITE }
        val cellP = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 9f; color = Color.BLACK }
        val boldP = Paint(cellP).apply { typeface = Typeface.DEFAULT_BOLD }
        val fill = Paint().apply { color = Color.rgb(11, 93, 75) }
        val zebra = Paint().apply { color = Color.rgb(240, 246, 244) }
        val line = Paint().apply { color = Color.LTGRAY; strokeWidth = 0.5f }

        var pageNo = 0
        var page: PdfDocument.Page? = null
        var y = 0f

        fun finishPage() {
            page?.let { p ->
                p.canvas.drawText("$pageNo", W - M, H - 18f, subP.apply { textAlign = Paint.Align.RIGHT })
                subP.textAlign = Paint.Align.LEFT
                doc.finishPage(p)
            }
        }

        fun newPage() {
            finishPage()
            pageNo++
            page = doc.startPage(PdfDocument.PageInfo.Builder(W, H, pageNo).create())
            y = M
            page!!.canvas.drawText(businessName, M, y + 10f, subP); y += 16f
        }

        fun ellipsize(text: String, p: Paint, maxW: Float): String {
            if (p.measureText(text) <= maxW) return text
            var t = text
            while (t.isNotEmpty() && p.measureText("$t…") > maxW) t = t.dropLast(1)
            return "$t…"
        }

        newPage()
        for (t in report.allTables()) {
            if (y > H - 140) newPage()
            val c = page!!.canvas
            c.drawText(t.title, M, y + 16f, titleP); y += 24f
            if (t.subtitle.isNotEmpty()) { c.drawText(t.subtitle, M, y + 9f, subP); y += 14f }
            if (t === report) { c.drawText(generatedLine, M, y + 9f, subP); y += 14f }
            for ((k, v) in t.summary) {
                if (y > H - 60) newPage()
                page!!.canvas.drawText(k, M, y + 10f, boldP)
                page!!.canvas.drawText(v, M + 200f, y + 10f, cellP); y += 14f
            }
            y += 6f
            if (t.columns.isEmpty()) continue
            val usable = W - 2 * M
            // First column gets extra room for labels
            val n = t.columns.size
            val firstW = if (n == 1) usable else usable * 0.34f.coerceAtLeast(1f / n)
            val otherW = if (n == 1) 0f else (usable - firstW) / (n - 1)
            fun colX(i: Int) = M + if (i == 0) 0f else firstW + otherW * (i - 1)
            fun colW(i: Int) = if (i == 0) firstW else otherW

            fun header() {
                val cv = page!!.canvas
                cv.drawRect(M, y, W - M, y + 16f, fill)
                t.columns.forEachIndexed { i, h ->
                    val numeric = t.rows.firstOrNull()?.getOrNull(i)?.isNumeric == true
                    val txt = ellipsize(h, headP, colW(i) - 6f)
                    if (numeric) { headP.textAlign = Paint.Align.RIGHT; cv.drawText(txt, colX(i) + colW(i) - 3f, y + 11.5f, headP) }
                    else { headP.textAlign = Paint.Align.LEFT; cv.drawText(txt, colX(i) + 3f, y + 11.5f, headP) }
                }
                headP.textAlign = Paint.Align.LEFT
                y += 16f
            }

            fun row(cells: List<Cell>, bold: Boolean, shade: Boolean) {
                if (y > H - 50) { newPage(); header() }
                val cv = page!!.canvas
                if (shade) cv.drawRect(M, y, W - M, y + 14f, zebra)
                val p = if (bold) boldP else cellP
                cells.forEachIndexed { i, cell ->
                    val txt = ellipsize(cell.display(), p, colW(i) - 6f)
                    if (cell.isNumeric) { p.textAlign = Paint.Align.RIGHT; cv.drawText(txt, colX(i) + colW(i) - 3f, y + 10f, p) }
                    else { p.textAlign = Paint.Align.LEFT; cv.drawText(txt, colX(i) + 3f, y + 10f, p) }
                }
                p.textAlign = Paint.Align.LEFT
                y += 14f
                if (bold) cv.drawLine(M, y, W - M, y, line)
            }

            header()
            t.rows.forEachIndexed { idx, r -> row(r, false, idx % 2 == 1) }
            t.totals?.let { row(it, true, false) }
            y += 16f
        }
        finishPage()
        doc.writeTo(out)
        doc.close()
    }
}
