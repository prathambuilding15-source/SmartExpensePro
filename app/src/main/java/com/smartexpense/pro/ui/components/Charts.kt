package com.smartexpense.pro.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextAlign
import com.smartexpense.pro.ui.theme.AmountStyle
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.smartexpense.pro.core.Money
import com.smartexpense.pro.ui.theme.AppTheme
import com.smartexpense.pro.ui.theme.Spacing

data class BarPoint(val label: String, val a: Long, val b: Long)

/**
 * Grouped bar chart (income vs expense) with a value axis and tap-to-inspect: tapping a group
 * shows its exact amounts above the chart. The whole chart is one accessibility node whose
 * description lists every value, so TalkBack users get the same information.
 */
@Composable
fun GroupedBarChart(points: List<BarPoint>, aLabel: String, bLabel: String, a11ySummary: String, modifier: Modifier = Modifier) {
    val aColor = AppTheme.finance.barIncome
    val bColor = AppTheme.finance.barExpense
    val grid = MaterialTheme.colorScheme.outlineVariant
    val selectedTint = MaterialTheme.colorScheme.primary.copy(alpha = 0.08f)
    val rawMax = (points.maxOfOrNull { maxOf(it.a, it.b) } ?: 0L).coerceAtLeast(1L)
    val max = niceCeiling(rawMax)
    var selected by remember(points) { mutableStateOf(points.indexOfLast { it.a > 0 || it.b > 0 }.coerceAtLeast(0)) }
    val desc = a11ySummary + ". " + points.joinToString("; ") { "${it.label}: $aLabel ${Money.format(it.a)}, $bLabel ${Money.format(it.b)}" }
    Column(modifier.semantics(mergeDescendants = true) { contentDescription = desc }) {
        // Legend + selected values
        val sel = points.getOrNull(selected)
        Row(verticalAlignment = Alignment.CenterVertically) {
            LegendDot(aColor); Spacer(Modifier.width(6.dp)); Text(aLabel, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.width(Spacing.md))
            LegendDot(bColor); Spacer(Modifier.width(6.dp)); Text(bLabel, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (sel != null) {
            Spacer(Modifier.height(Spacing.sm))
            Row(verticalAlignment = Alignment.Bottom) {
                Text(sel.label, style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                Text(Money.compact(sel.a), style = MaterialTheme.typography.titleSmall.merge(AmountStyle), color = AppTheme.finance.income)
                Spacer(Modifier.width(Spacing.md))
                Text(Money.compact(sel.b), style = MaterialTheme.typography.titleSmall.merge(AmountStyle), color = AppTheme.finance.expense)
            }
        }
        Spacer(Modifier.height(Spacing.sm))
        val n = points.size.coerceAtLeast(1)
        val slot = 44.dp
        Row {
            // Value axis
            Column(Modifier.height(160.dp).width(44.dp), verticalArrangement = Arrangement.SpaceBetween) {
                listOf(max, max * 2 / 3, max / 3, 0L).forEach {
                    Text(Money.compact(it), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                }
            }
            Box(Modifier.weight(1f).horizontalScroll(rememberScrollState())) {
                val width = maxOf(slot * n, 240.dp)
                Column {
                    Canvas(
                        Modifier.height(160.dp).width(width).pointerInput(points) {
                            detectTapGestures { o -> selected = (o.x / (size.width / n.toFloat())).toInt().coerceIn(0, n - 1) }
                        }
                    ) {
                        val slotPx = size.width / n
                        val barW = (slotPx * 0.26f).coerceAtMost(12.dp.toPx())
                        val top = 7.dp.toPx()
                        val h = size.height - top
                        for (i in 0..3) {
                            val y = top + h * i / 3f
                            drawLine(grid, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.dp.toPx())
                        }
                        points.forEachIndexed { i, p ->
                            val cx = slotPx * i + slotPx / 2
                            if (i == selected) drawRoundRect(selectedTint, Offset(slotPx * i + 2, 0f), Size(slotPx - 4, size.height), CornerRadius(8.dp.toPx()))
                            val ha = h * (p.a.toFloat() / max)
                            val hb = h * (p.b.toFloat() / max)
                            val r = CornerRadius(barW / 2, barW / 2)
                            if (p.a > 0) drawRoundRect(aColor, Offset(cx - barW - 2, size.height - ha), Size(barW, ha), r)
                            if (p.b > 0) drawRoundRect(bColor, Offset(cx + 2, size.height - hb), Size(barW, hb), r)
                        }
                    }
                    Row(Modifier.width(width).padding(top = 6.dp)) {
                        points.forEachIndexed { i, it ->
                            Text(
                                it.label, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Clip,
                                color = if (i == selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center, modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LegendDot(color: Color) {
    Box(Modifier.size(width = 12.dp, height = 8.dp).background(color, RoundedCornerShape(4.dp)))
}

/** Rounds an axis maximum up to 1, 2, 2.5 or 5 × 10^n so labels are clean numbers. */
fun niceCeiling(v: Long): Long {
    if (v <= 0) return 1
    var mag = 1L
    while (mag * 10 <= v) mag *= 10
    // candidates 1, 2, 2.5, 5, 10 × mag (2.5 only when it stays a whole number)
    val candidates = listOf(mag, 2 * mag, if (mag >= 10) 25 * mag / 10 else 3 * mag, 5 * mag, 10 * mag)
    return candidates.first { it >= v }
}

data class Slice(val label: String, val value: Long, val color: Color)

@Composable
fun DonutChart(slices: List<Slice>, centerLabel: String, centerValue: String, modifier: Modifier = Modifier) {
    val total = slices.sumOf { it.value }.coerceAtLeast(1L)
    val track = MaterialTheme.colorScheme.surfaceVariant
    val desc = "$centerLabel $centerValue. " + slices.joinToString("; ") {
        "${it.label} ${Money.format(it.value)} (${(it.value * 100 / total)}%)"
    }
    Row(modifier.semantics(mergeDescendants = true) { contentDescription = desc }, verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(140.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(140.dp)) {
                val stroke = 18.dp.toPx()
                val inset = stroke / 2
                val arcSize = Size(size.width - stroke, size.height - stroke)
                drawArc(track, 0f, 360f, false, Offset(inset, inset), arcSize, style = Stroke(stroke))
                var start = -90f
                slices.forEach { s ->
                    val sweep = 360f * s.value / total
                    drawArc(s.color, start, (sweep - 2f).coerceAtLeast(0.5f), false, Offset(inset, inset), arcSize, style = Stroke(stroke, cap = StrokeCap.Butt))
                    start += sweep
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(centerLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(centerValue, style = MaterialTheme.typography.titleSmall)
            }
        }
        Spacer(Modifier.width(Spacing.lg))
        Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
            slices.take(6).forEach { s ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ColorDot(s.color)
                    Spacer(Modifier.width(6.dp))
                    Text(s.label, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    Text("${s.value * 100 / total}%", style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}

@Composable
fun LineChart(values: List<Long>, labels: List<String>, a11ySummary: String, modifier: Modifier = Modifier) {
    val color = MaterialTheme.colorScheme.primary
    val zero = MaterialTheme.colorScheme.outline
    val min = (values.minOrNull() ?: 0L).coerceAtMost(0L)
    val max = (values.maxOrNull() ?: 0L).coerceAtLeast(min + 1)
    val desc = a11ySummary + ". " + values.indices.joinToString("; ") { "${labels.getOrElse(it) { "" }}: ${Money.format(values[it])}" }
    Canvas(modifier.fillMaxWidth().height(120.dp).padding(vertical = 4.dp).semantics { contentDescription = desc }) {
        if (values.isEmpty()) return@Canvas
        fun y(v: Long) = size.height - size.height * ((v - min).toFloat() / (max - min))
        val zy = y(0)
        drawLine(zero, Offset(0f, zy), Offset(size.width, zy), strokeWidth = 1f)
        val step = if (values.size > 1) size.width / (values.size - 1) else 0f
        val path = Path()
        values.forEachIndexed { i, v -> if (i == 0) path.moveTo(0f, y(v)) else path.lineTo(step * i, y(v)) }
        drawPath(path, color, style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round))
        values.forEachIndexed { i, v -> drawCircle(color, 3.dp.toPx(), Offset(step * i, y(v))) }
    }
}

@Composable
fun ProgressRow(label: String, value: String, ratio: Float, color: Color, modifier: Modifier = Modifier, over: Boolean = false) {
    Column(modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Row {
            Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(value, style = MaterialTheme.typography.labelLarge, color = if (over) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
        }
        Spacer(Modifier.height(4.dp))
        LinearProgressIndicator(
            progress = { ratio.coerceIn(0f, 1f) },
            color = if (over) MaterialTheme.colorScheme.error else color,
            trackColor = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier.fillMaxWidth().height(6.dp),
            strokeCap = StrokeCap.Round,
            gapSize = 0.dp,
            drawStopIndicator = {},
        )
    }
}
