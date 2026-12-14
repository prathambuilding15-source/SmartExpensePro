package com.smartexpense.pro.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.NorthEast
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.smartexpense.pro.ui.theme.AmountStyle

/**
 * "₹1,894.00" with the paise part greyed out, the signature look of this design: the eye reads the
 * rupees first. Text without a decimal part is returned unchanged.
 */
fun dimDecimals(text: String, dim: Color): AnnotatedString {
    val dot = text.lastIndexOf('.')
    if (dot < 0 || dot == text.length - 1 || !text.substring(dot + 1).all { it.isDigit() }) return AnnotatedString(text)
    return buildAnnotatedString {
        append(text.substring(0, dot))
        withStyle(SpanStyle(color = dim)) { append(text.substring(dot)) }
    }
}

/** Money figure in the squared figures font, decimals dimmed. */
@Composable
fun AmountText(
    text: String,
    style: TextStyle,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.onSurface,
    dimAlpha: Float = 0.42f,
) {
    Text(
        dimDecimals(text, color.copy(alpha = dimAlpha)),
        style = style.merge(AmountStyle).copy(fontWeight = style.fontWeight),
        color = color, maxLines = 1, softWrap = false, overflow = TextOverflow.Clip, modifier = modifier,
    )
}

/** Small capital caption: "AVAILABLE BALANCE", "SHOPPING". */
@Composable
fun Caption(text: String, modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.onSurfaceVariant) {
    Text(text.uppercase(), style = MaterialTheme.typography.labelSmall, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = modifier)
}

/** Two-tone heading: a light first line and a bold second line ("All recent / Transactions"). */
@Composable
fun TwoToneTitle(light: String, bold: String, modifier: Modifier = Modifier) {
    Column(modifier.semantics(mergeDescendants = true) { heading() }) {
        Text(light, style = MaterialTheme.typography.headlineMedium.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Normal), color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(bold, style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Thin rule line used between figures instead of boxes. */
@Composable
fun Hairline(modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)) {
    HorizontalDivider(modifier, thickness = 1.dp, color = color)
}

/**
 * Field of thin vertical lines ("barcode"). [fraction] (0..1) sets how tall the lines are within the
 * box, so it doubles as a quiet bar showing how big a figure is. Decorative for screen readers.
 */
@Composable
fun BarcodeLines(fraction: Float, modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f), gap: Dp = 7.dp, stroke: Dp = 1.dp) {
    val f = fraction.coerceIn(0f, 1f)
    Canvas(modifier) {
        val step = gap.toPx()
        val w = stroke.toPx()
        val top = size.height * (1f - f)
        var x = w / 2
        while (x <= size.width) {
            drawLine(color, Offset(x, top), Offset(x, size.height), strokeWidth = w)
            x += step
        }
    }
}

/** Round ↗ button on colour blocks ("see details"). */
@Composable
fun ArrowCircle(contentDescription: String, onClick: () -> Unit, modifier: Modifier = Modifier, tint: Color, container: Color, size: Dp = 48.dp) {
    Surface(
        color = container, shape = CircleShape,
        modifier = modifier.size(size).clip(CircleShape).clickable(role = Role.Button, onClick = onClick).semantics { this.contentDescription = contentDescription },
    ) {
        Box(contentAlignment = Alignment.Center) { Icon(Icons.Rounded.NorthEast, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp)) }
    }
}

/** Outline circle (thin line) used for quick actions and keypad keys. */
@Composable
fun OutlineCircle(size: Dp, modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f), content: @Composable () -> Unit) {
    Surface(color = Color.Transparent, shape = CircleShape, border = BorderStroke(1.dp, color), modifier = modifier.size(size)) {
        Box(contentAlignment = Alignment.Center) { content() }
    }
}
