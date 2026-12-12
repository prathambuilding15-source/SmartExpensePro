package com.smartexpense.pro.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DateRange
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.smartexpense.pro.R
import com.smartexpense.pro.core.DateRange
import com.smartexpense.pro.core.DateRanges
import com.smartexpense.pro.core.PeriodPreset

@Composable
fun presetLabel(p: PeriodPreset): String = stringResource(
    when (p) {
        PeriodPreset.TODAY -> R.string.period_today
        PeriodPreset.YESTERDAY -> R.string.period_yesterday
        PeriodPreset.THIS_WEEK -> R.string.period_week
        PeriodPreset.LAST_7_DAYS -> R.string.period_last7
        PeriodPreset.THIS_MONTH -> R.string.period_month
        PeriodPreset.LAST_MONTH -> R.string.period_last_month
        PeriodPreset.THIS_QUARTER -> R.string.period_quarter
        PeriodPreset.THIS_YEAR -> R.string.period_year
        PeriodPreset.FINANCIAL_YEAR -> R.string.period_fy
        PeriodPreset.CUSTOM -> R.string.period_custom
    }
)

/**
 * A single pill showing the current period ("This month ▾"); tapping it opens a menu of presets
 * and a custom date range. Replaces the old chip row to keep screens uncluttered.
 * [onDark] styles it for use on the navy hero card.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun PeriodSelector(
    preset: PeriodPreset,
    range: DateRange,
    onSelect: (PeriodPreset, DateRange?) -> Unit,
    modifier: Modifier = Modifier,
    onDark: Boolean = false,
    presets: List<PeriodPreset> = listOf(
        PeriodPreset.TODAY, PeriodPreset.YESTERDAY, PeriodPreset.THIS_WEEK, PeriodPreset.LAST_7_DAYS,
        PeriodPreset.THIS_MONTH, PeriodPreset.LAST_MONTH, PeriodPreset.THIS_QUARTER,
        PeriodPreset.FINANCIAL_YEAR, PeriodPreset.THIS_YEAR, PeriodPreset.CUSTOM,
    ),
) {
    var open by remember { mutableStateOf(false) }
    var showPicker by remember { mutableStateOf(false) }
    val label = if (preset == PeriodPreset.CUSTOM)
        DateRanges.formatDate(range.start) + " – " + DateRanges.formatDate(range.end)
    else presetLabel(preset)
    val container = if (onDark) Color.White.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceContainerLowest
    val content = if (onDark) Color.White else MaterialTheme.colorScheme.onSurface
    val desc = stringResource(R.string.period) + ": " + label
    Box(modifier) {
        Surface(
            onClick = { open = true },
            color = container,
            contentColor = content,
            shape = CircleShape,
            border = if (onDark) null else androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.heightIn(min = 40.dp).semantics { contentDescription = desc },
        ) {
            androidx.compose.foundation.layout.Row(
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                modifier = Modifier.padding(start = 14.dp, end = 10.dp, top = 8.dp, bottom = 8.dp),
            ) {
                Icon(Icons.Rounded.DateRange, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(label, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Icon(Icons.Rounded.ExpandMore, contentDescription = null, modifier = Modifier.size(20.dp))
            }
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            presets.forEach { p ->
                DropdownMenuItem(
                    text = { Text(presetLabel(p), style = MaterialTheme.typography.bodyLarge) },
                    trailingIcon = { if (p == preset) Icon(Icons.Rounded.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                    onClick = {
                        open = false
                        if (p == PeriodPreset.CUSTOM) showPicker = true else onSelect(p, null)
                    },
                )
            }
        }
    }
    if (showPicker) {
        DateRangeDialog(initial = range, onConfirm = { onSelect(PeriodPreset.CUSTOM, it) }, onDismiss = { showPicker = false })
    }
}
