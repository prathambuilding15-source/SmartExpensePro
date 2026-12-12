package com.smartexpense.pro.ui.components

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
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

@Composable
fun PeriodSelector(
    preset: PeriodPreset,
    range: DateRange,
    onSelect: (PeriodPreset, DateRange?) -> Unit,
    modifier: Modifier = Modifier,
    presets: List<PeriodPreset> = listOf(
        PeriodPreset.TODAY, PeriodPreset.THIS_WEEK, PeriodPreset.THIS_MONTH, PeriodPreset.LAST_MONTH,
        PeriodPreset.THIS_QUARTER, PeriodPreset.FINANCIAL_YEAR, PeriodPreset.THIS_YEAR, PeriodPreset.CUSTOM,
    ),
) {
    var showPicker by remember { mutableStateOf(false) }
    Row(modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        presets.forEach { p ->
            FilterChip(
                selected = p == preset,
                onClick = { if (p == PeriodPreset.CUSTOM) showPicker = true else onSelect(p, null) },
                label = {
                    Text(
                        if (p == PeriodPreset.CUSTOM && preset == PeriodPreset.CUSTOM)
                            DateRanges.formatDate(range.start) + " – " + DateRanges.formatDate(range.end)
                        else presetLabel(p)
                    )
                },
            )
        }
    }
    if (showPicker) {
        DateRangeDialog(initial = range, onConfirm = { onSelect(PeriodPreset.CUSTOM, it) }, onDismiss = { showPicker = false })
    }
}
