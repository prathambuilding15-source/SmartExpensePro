package com.smartexpense.pro.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.smartexpense.pro.R
import com.smartexpense.pro.ui.theme.Spacing

/** Soft moving highlight used on placeholder shapes while data loads. */
fun Modifier.shimmer(shape: Shape = androidx.compose.foundation.shape.RoundedCornerShape(8.dp)): Modifier = composed {
    val base = MaterialTheme.colorScheme.surfaceVariant
    val shine = MaterialTheme.colorScheme.surfaceContainerLowest
    val x by rememberInfiniteTransition(label = "shimmer").animateFloat(
        initialValue = -400f, targetValue = 1200f,
        animationSpec = infiniteRepeatable(tween(1100, easing = LinearEasing), RepeatMode.Restart), label = "x",
    )
    clip(shape).background(Brush.linearGradient(listOf(base, shine, base), start = Offset(x, 0f), end = Offset(x + 400f, 200f)))
}

/** Placeholder for one list row: round icon, two text lines, amount. */
@Composable
fun ShimmerRow() {
    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(44.dp).shimmer(CircleShape))
        Spacer(Modifier.width(Spacing.md))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(Modifier.fillMaxWidth(0.6f).height(14.dp).shimmer())
            Box(Modifier.fillMaxWidth(0.35f).height(11.dp).shimmer())
        }
        Spacer(Modifier.width(Spacing.md))
        Box(Modifier.width(64.dp).height(14.dp).shimmer())
    }
}

/** Placeholder screen: a summary card and a few rows, instead of a bare spinner. */
@Composable
fun ShimmerScreen(modifier: Modifier = Modifier, rows: Int = 6) {
    val desc = stringResource(R.string.loading)
    Column(
        modifier.fillMaxSize().padding(horizontal = Spacing.screen, vertical = Spacing.lg).semantics { contentDescription = desc },
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        Box(Modifier.fillMaxWidth().height(120.dp).shimmer(MaterialTheme.shapes.large))
        Spacer(Modifier.height(Spacing.sm))
        Box(Modifier.fillMaxWidth(0.4f).height(16.dp).shimmer())
        repeat(rows) { ShimmerRow() }
    }
}
