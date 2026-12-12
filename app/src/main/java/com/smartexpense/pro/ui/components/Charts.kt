package com.smartexpense.pro.ui.components

import androidx.compose.foundation.Canvas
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
 * Grouped bar chart (income vs expense). The whole chart is a single accessibility node whose
 * description lists every value, so TalkBack users get the same information.
 */
@Composable
fun GroupedBarChart(points: List<BarPoint>, aLabel: String, bLabel: String, a11ySummary: String, modifier: Modifier = Modifier) {
    val aColor = AppTheme.finance.income
    val bColor = AppTheme.finance.expense
    val grid = MaterialTheme.colorScheme.outlineVariant
    val max = (points.maxOfOrNull { maxOf(it.a, it.b) } ?: 0L).coerceAtLeast(1L)
    val desc = a11ySummary + ". " + points.joinToString("; ") { "${it.label}: $aLabel ${Money.format(it.a)}, $bLabel ${Money.format(it.b)}" }
    Column(modifier.semantics(mergeDescendants = true) { contentDescription = desc }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ColorDot(aColor); Spacer(Modifier.width(4.dp)); Text(aLabel, style = MaterialTheme.typography.labelMedium)
            Spacer(Modifier.width(Spacing.md))
            ColorDot(bColor); Spacer(Modifier.width(4.dp)); Text(bLabel, style = MaterialTheme.typography.labelMedium)
            Spacer(Modifier.weight(1f))
            Text(Money.compact(max), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(Spacing.sm))
        val scroll = rememberScrollState()
        val slot = 36.dp
        Box(Modifier.fillMaxWidth().horizontalScroll(scroll)) {
            Column {
                Canvas(Modifier.height(140.dp).width(maxOf(slot * points.size.coerceAtLeast(1), 280.dp))) {
                    val slotPx = size.width / points.size.coerceAtLeast(1)
                    val barW = (slotPx * 0.3f).coerceAtMost(14.dp.toPx())
                    for (i in 0..3) {
                        val y = size.height * i / 3f
                        drawLine(grid, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
                    }
                    points.forEachIndexed { i, p ->
                        val cx = slotPx * i + slotPx / 2
                        val ha = size.height * (p.a.toFloat() / max)
                        val hb = size.height * (p.b.toFloat() / max)
                        if (p.a > 0) drawRoundRect(aColor, Offset(cx - barW - 1, size.height - ha), Size(barW, ha), CornerRadius(4f, 4f))
                        if (p.b > 0) drawRoundRect(bColor, Offset(cx + 1, size.height - hb), Size(barW, hb), CornerRadius(4f, 4f))
                    }
                }
                Row(Modifier.width(maxOf(slot * points.size.coerceAtLeast(1), 280.dp))) {
                    points.forEach {
                        Text(
                            it.label, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Clip,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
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
                val stroke = 22.dp.toPx()
                val inset = stroke / 2
                val arcSize = Size(size.width - stroke, size.height - stroke)
                drawArc(track, 0f, 360f, false, Offset(inset, inset), arcSize, style = Stroke(stroke))
                var start = -90f
                slices.forEach { s ->
                    val sweep = 360f * s.value / total
                    drawArc(s.color, start, (sweep - 1.5f).coerceAtLeast(0.5f), false, Offset(inset, inset), arcSize, style = Stroke(stroke, cap = StrokeCap.Butt))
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
            modifier = Modifier.fillMaxWidth().height(8.dp),
            strokeCap = StrokeCap.Round,
        )
    }
}
