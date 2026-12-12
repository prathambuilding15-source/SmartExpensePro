package com.smartexpense.pro.export

import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import java.io.OutputStream

/**
 * Structured A4 PDF built with Android's PdfDocument (offline, no libraries):
 *  1. Navy header band: business name, report title, period
 *  2. Details block (meta: period, scope, prepared by, generated on)
 *  3. Key points as a numbered list
 *  4. Summary key figures in a 2-column grid
 *  5. Each table as its own titled section (main table, breakdowns, transaction details);
 *     the column header repeats on every new page; totals row in bold
 *  Footer on every page: report title and page number.
 */
object PdfExporter {
    private const val PORTRAIT_W = 595 // A4 at 72 dpi
    private const val PORTRAIT_H = 842
    private const val M = 36f
    private val NAVY = Color.rgb(10, 31, 68)
    private val BLUE = Color.rgb(29, 78, 216)
    private val GREY = Color.rgb(71, 85, 105)
    private val LINE = Color.rgb(226, 232, 240)
    private val ZEBRA = Color.rgb(244, 246, 250)
    private val TINT = Color.rgb(219, 231, 255)

    fun write(report: ReportTable, businessName: String, generatedLine: String, out: OutputStream) {
        val doc = PdfDocument()
        val white = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = 10f }
        val bandTitle = TextPaint(white).apply { textSize = 18f; typeface = Typeface.DEFAULT_BOLD }
        val h2 = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 12.5f; typeface = Typeface.DEFAULT_BOLD; color = BLUE }
        val body = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 9.5f; color = Color.BLACK }
        val muted = TextPaint(body).apply { color = GREY; textSize = 8.5f }
        val bold = TextPaint(body).apply { typeface = Typeface.DEFAULT_BOLD }
        val headP = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 8.5f; typeface = Typeface.DEFAULT_BOLD; color = NAVY }
        val cellP = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 8.5f; color = Color.BLACK }
        val cellBold = TextPaint(cellP).apply { typeface = Typeface.DEFAULT_BOLD }
        val fill = Paint(Paint.ANTI_ALIAS_FLAG)
        val line = Paint().apply { color = LINE; strokeWidth = 0.6f }

        var pageNo = 0
        var page: PdfDocument.Page? = null
        var y = 0f
        // Page size can change per section: wide tables are printed on landscape pages.
        var W = PORTRAIT_W
        var H = PORTRAIT_H
        fun usable(): Float = W - 2 * M

        fun footer() {
            val p = page ?: return
            val c = p.canvas
            c.drawLine(M, H - 30f, W - M, H - 30f, line)
            c.drawText(ellipsize(report.title + " · " + businessName, muted, usable() - 80), M, H - 18f, muted)
            muted.textAlign = Paint.Align.RIGHT
            c.drawText("${report.headings.page} $pageNo", W - M, H - 18f, muted)
            muted.textAlign = Paint.Align.LEFT
            doc.finishPage(p)
        }

        fun newPage(landscape: Boolean = W > H) {
            footer()
            pageNo++
            W = if (landscape) PORTRAIT_H else PORTRAIT_W
            H = if (landscape) PORTRAIT_W else PORTRAIT_H
            page = doc.startPage(PdfDocument.PageInfo.Builder(W, H, pageNo).create())
            y = M
        }

        fun ensure(space: Float) { if (y + space > H - 44f) newPage() }

        /** Draws wrapped text and advances y. */
        fun para(text: String, paint: TextPaint, x: Float = M, width: Float = usable(), gap: Float = 3f) {
            val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, width.toInt()).setAlignment(Layout.Alignment.ALIGN_NORMAL).build()
            ensure(layout.height.toFloat())
            val c = page!!.canvas
            c.save(); c.translate(x, y); layout.draw(c); c.restore()
            y += layout.height + gap
        }

        fun heading(text: String) {
            ensure(40f)
            y += 8f
            page!!.canvas.drawText(text, M, y + 12f, h2)
            y += 18f
            page!!.canvas.drawLine(M, y, W - M, y, line)
            y += 6f
        }

        // ---- 1. Header band ----
        newPage()
        run {
            val c = page!!.canvas
            fill.color = NAVY
            c.drawRoundRect(RectF(M, y, W - M, y + 76f), 10f, 10f, fill)
            c.drawText(ellipsize(businessName.ifBlank { "SMART EXPENSE PRO" }, white, usable() - 24), M + 14f, y + 22f, white)
            c.drawText(ellipsize(report.title, bandTitle, usable() - 24), M + 14f, y + 46f, bandTitle)
            c.drawText(ellipsize(report.subtitle, white, usable() - 24), M + 14f, y + 64f, white.apply { alpha = 210 })
            white.alpha = 255
            y += 88f
        }

        // ---- 2. Details ----
        if (report.meta.isNotEmpty()) {
            report.meta.forEach { (k, v) ->
                ensure(14f)
                page!!.canvas.drawText(k, M, y + 10f, muted)
                page!!.canvas.drawText(ellipsize(v, body, usable() - 140), M + 140f, y + 10f, body)
                y += 14f
            }
            y += 4f
        } else {
            para(generatedLine, muted)
        }

        // ---- 3. Key points ----
        if (report.points.isNotEmpty()) {
            heading(report.headings.keyPoints)
            report.points.forEachIndexed { i, p ->
                ensure(14f)
                page!!.canvas.drawText("${i + 1}.", M + 2f, y + 9.5f, bold)
                para(p, body, x = M + 18f, width = usable() - 18f, gap = 4f)
            }
        }

        // ---- 4. Summary grid ----
        if (report.summary.isNotEmpty()) {
            heading(report.headings.summary)
            val colW = (usable() - 10f) / 2
            report.summary.chunked(2).forEach { pair ->
                ensure(40f)
                pair.forEachIndexed { i, (k, v) ->
                    val x = M + i * (colW + 10f)
                    fill.color = ZEBRA
                    page!!.canvas.drawRoundRect(RectF(x, y, x + colW, y + 34f), 6f, 6f, fill)
                    page!!.canvas.drawText(ellipsize(k, muted, colW - 16), x + 8f, y + 13f, muted)
                    page!!.canvas.drawText(ellipsize(v, bold.apply { textSize = 11f }, colW - 16), x + 8f, y + 27f, bold)
                    bold.textSize = 9.5f
                }
                y += 40f
            }
        }

        // ---- 5. Tables ----
        for (t in report.allTables()) {
            if (t.columns.isEmpty()) continue
            val n = t.columns.size
            val wide = n > 7
            // Switch orientation when needed: landscape for wide tables, back to portrait afterwards.
            if (wide != (W > H)) newPage(landscape = wide)
            heading(t.title)
            if (t !== report && t.subtitle.isNotEmpty()) para(t.subtitle, muted)
            if (t !== report) t.summary.forEach { (k, v) -> para("$k: $v", body, gap = 1f) }

            val numericCols = t.columns.indices.map { i -> (t.rows + listOfNotNull(t.totals)).any { r -> r.getOrNull(i)?.isNumeric == true } }
            // Column widths from content: measure header and cells, then fit to the page.
            val sample = t.rows.take(200) + listOfNotNull(t.totals)
            val natural = t.columns.indices.map { i ->
                val cellMax = sample.maxOfOrNull { r -> r.getOrNull(i)?.let { cellP.measureText(it.display()) } ?: 0f } ?: 0f
                (maxOf(headP.measureText(t.columns[i]) * 0.85f, cellMax) + 10f).coerceIn(34f, 190f)
            }
            val widths: List<Float> = run {
                val sum = natural.sum()
                if (sum <= usable()) natural.map { it * usable() / sum }
                else {
                    // Keep numbers whole; shrink text columns first, then everything if still too wide.
                    val numSum = natural.filterIndexed { i, _ -> numericCols[i] }.sum()
                    val textSum = sum - numSum
                    val room = usable() - numSum
                    if (room > textSum * 0.45f) natural.mapIndexed { i, w -> if (numericCols[i]) w else w * room / textSum }
                    else natural.map { it * usable() / sum }
                }
            }
            val xs = widths.runningFold(M) { acc, w -> acc + w }

            fun header() {
                ensure(36f)
                val c = page!!.canvas
                fill.color = TINT
                c.drawRect(M, y, W - M, y + 18f, fill)
                t.columns.forEachIndexed { i, h ->
                    val txt = ellipsize(h, headP, widths[i] - 6f)
                    if (numericCols[i]) { headP.textAlign = Paint.Align.RIGHT; c.drawText(txt, xs[i] + widths[i] - 3f, y + 12.5f, headP) }
                    else { headP.textAlign = Paint.Align.LEFT; c.drawText(txt, xs[i] + 3f, y + 12.5f, headP) }
                }
                headP.textAlign = Paint.Align.LEFT
                y += 18f
            }

            fun row(cells: List<Cell>, isTotal: Boolean, shade: Boolean) {
                if (y + 15f > H - 44f) { newPage(); header() }
                val c = page!!.canvas
                if (shade) { fill.color = ZEBRA; c.drawRect(M, y, W - M, y + 15f, fill) }
                if (isTotal) { fill.color = TINT; c.drawRect(M, y, W - M, y + 15f, fill) }
                val p = if (isTotal) cellBold else cellP
                cells.forEachIndexed { i, cell ->
                    if (i >= n) return@forEachIndexed
                    val txt = ellipsize(cell.display(), p, widths[i] - 6f)
                    if (cell.isNumeric) { p.textAlign = Paint.Align.RIGHT; c.drawText(txt, xs[i] + widths[i] - 3f, y + 10.5f, p) }
                    else { p.textAlign = Paint.Align.LEFT; c.drawText(txt, xs[i] + 3f, y + 10.5f, p) }
                }
                p.textAlign = Paint.Align.LEFT
                y += 15f
                c.drawLine(M, y, W - M, y, line)
            }

            header()
            if (t.rows.isEmpty()) para("—", muted)
            t.rows.forEachIndexed { idx, r -> row(r, false, idx % 2 == 1) }
            t.totals?.let { row(it, true, false) }
            y += 6f
        }
        para(generatedLine, muted)
        footer()
        doc.writeTo(out)
        doc.close()
    }

    private fun ellipsize(text: String, p: Paint, maxW: Float): String {
        if (p.measureText(text) <= maxW) return text
        var t = text
        while (t.isNotEmpty() && p.measureText("$t…") > maxW) t = t.dropLast(1)
        return "$t…"
    }
}
