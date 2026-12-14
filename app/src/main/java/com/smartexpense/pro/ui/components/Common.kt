package com.smartexpense.pro.ui.components

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Inbox
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.foundation.background
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.smartexpense.pro.R
import com.smartexpense.pro.core.Money
import com.smartexpense.pro.domain.ApprovalStatus
import com.smartexpense.pro.domain.TxType
import com.smartexpense.pro.ui.theme.AmountStyle
import com.smartexpense.pro.ui.theme.AppTheme
import com.smartexpense.pro.ui.theme.Spacing

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppTopBar(title: String, onBack: (() -> Unit)? = null, eyebrow: String? = null, actions: @Composable () -> Unit = {}) {
    if (eyebrow != null && onBack == null) {
        // Main screens: actions on top, big two-tone title below ("All recent / History")
        Row(
            Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background).padding(start = Spacing.screen, end = Spacing.xs, top = Spacing.lg, bottom = Spacing.md),
            verticalAlignment = Alignment.Top,
        ) {
            com.smartexpense.pro.ui.components.TwoToneTitle(eyebrow, title, Modifier.weight(1f).padding(top = Spacing.xs))
            Row(verticalAlignment = Alignment.CenterVertically) { actions() }
        }
        return
    }
    TopAppBar(
        title = { Text(title, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.semantics { heading() }) },
        navigationIcon = {
            if (onBack != null) {
                IconButton(onClick = onBack) { Icon(Icons.Rounded.ArrowBack, contentDescription = stringResource(R.string.cd_back)) }
            }
        },
        actions = { actions() },
        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
        // The app's root Scaffold already keeps content below the status bar: don't add it twice
        windowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0),
    )
}

@Composable
fun SectionCard(
    title: String,
    modifier: Modifier = Modifier,
    action: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        // Flat lighter-sage panel, no outline; small capital title over a thin rule
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        shape = MaterialTheme.shapes.medium,
    ) {
        Column(Modifier.padding(horizontal = Spacing.lg, vertical = Spacing.md)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.heightIn(min = 40.dp)) {
                Text(
                    title.uppercase(), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f).semantics { heading() },
                )
                action?.invoke()
            }
            com.smartexpense.pro.ui.components.Hairline()
            Spacer(Modifier.height(Spacing.md))
            content()
        }
    }
}

/** Rounded-square tinted icon used for list leading icons, quick actions and accounts. */
@Composable
fun IconBadge(icon: ImageVector, tint: Color, container: Color, size: Int = 40, modifier: Modifier = Modifier) {
    Surface(color = container, shape = MaterialTheme.shapes.small, modifier = modifier.size(size.dp)) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size((size * 0.5f).dp))
        }
    }
}

@Composable
fun AmountText(
    paise: Long,
    type: TxType? = null,
    style: TextStyle = MaterialTheme.typography.titleMedium,
    modifier: Modifier = Modifier,
    signed: Boolean = false,
) {
    val color = when (type) {
        TxType.INCOME -> AppTheme.finance.income
        TxType.EXPENSE -> AppTheme.finance.expense
        null -> MaterialTheme.colorScheme.onSurface
    }
    val prefix = if (signed && type == TxType.INCOME) "+" else if (signed && type == TxType.EXPENSE) "−" else ""
    Text(prefix + Money.format(paise), style = style.merge(AmountStyle), color = color, modifier = modifier, maxLines = 1)
}

@Composable
fun StatusChip(status: ApprovalStatus) {
    val (label, color) = when (status) {
        ApprovalStatus.APPROVED -> stringResource(R.string.status_approved) to AppTheme.finance.income
        ApprovalStatus.PENDING_MANAGER -> stringResource(R.string.status_pending_manager) to AppTheme.finance.pending
        ApprovalStatus.PENDING_OWNER -> stringResource(R.string.status_pending_owner) to AppTheme.finance.pending
        ApprovalStatus.REJECTED -> stringResource(R.string.status_rejected) to AppTheme.finance.expense
    }
    Surface(color = color.copy(alpha = 0.10f), shape = CircleShape) {
        Text(label, color = color, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
    }
}

@Composable
fun ColorDot(color: Color, size: Int = 10) {
    Surface(color = color, shape = CircleShape, modifier = Modifier.size(size.dp)) {}
}

/**
 * Friendly empty screen: soft icon in a circle, a message and (optionally) one clear next step.
 */
@Composable
fun EmptyState(
    @StringRes message: Int,
    icon: ImageVector = Icons.Rounded.Inbox,
    modifier: Modifier = Modifier,
    @StringRes actionLabel: Int? = null,
    onAction: (() -> Unit)? = null,
) {
    Column(
        modifier.fillMaxWidth().padding(horizontal = Spacing.xl, vertical = Spacing.xxl),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Surface(color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f), shape = androidx.compose.foundation.shape.CircleShape, modifier = Modifier.size(80.dp)) {
            Box(contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(36.dp))
            }
        }
        Spacer(Modifier.height(Spacing.lg))
        Text(stringResource(message), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(Spacing.lg))
            androidx.compose.material3.Button(onClick = onAction, modifier = Modifier.heightIn(min = Spacing.minTouch)) { Text(stringResource(actionLabel)) }
        }
    }
}

/** Loading placeholder: shimmer skeleton (summary card + rows) rather than a spinner. */
@Composable
fun LoadingBox(modifier: Modifier = Modifier) {
    ShimmerScreen(modifier)
}

@Composable
fun ErrorBanner(message: String, modifier: Modifier = Modifier) {
    Surface(color = MaterialTheme.colorScheme.errorContainer, shape = MaterialTheme.shapes.medium, modifier = modifier.fillMaxWidth()) {
        Row(Modifier.padding(Spacing.md), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.error)
            Spacer(Modifier.width(Spacing.sm))
            Text(message, color = MaterialTheme.colorScheme.onErrorContainer, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
fun ConfirmDialog(
    title: String,
    message: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    destructive: Boolean = false,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(message) },
        confirmButton = {
            TextButton(onClick = { onConfirm(); onDismiss() }) {
                Text(confirmLabel, color = if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
fun LabelValue(label: String, value: String, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().padding(vertical = Spacing.xs), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
    }
}
