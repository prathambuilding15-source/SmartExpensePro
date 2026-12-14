package com.smartexpense.pro.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.smartexpense.pro.R
import com.smartexpense.pro.core.DateRanges
import com.smartexpense.pro.core.Money
import com.smartexpense.pro.data.db.TxRow
import com.smartexpense.pro.domain.ApprovalStatus
import com.smartexpense.pro.domain.Frequency
import com.smartexpense.pro.domain.PartyKind
import com.smartexpense.pro.domain.PaymentKind
import com.smartexpense.pro.domain.PaymentState
import com.smartexpense.pro.domain.Role
import com.smartexpense.pro.domain.TxType
import com.smartexpense.pro.domain.paymentState
import com.smartexpense.pro.ui.theme.AppTheme
import com.smartexpense.pro.ui.theme.Spacing

@Composable
fun roleLabel(r: Role): String = stringResource(
    when (r) {
        Role.OWNER -> R.string.role_owner
        Role.ADMIN -> R.string.role_admin
        Role.MANAGER -> R.string.role_manager
        Role.ACCOUNTANT -> R.string.role_accountant
        Role.EMPLOYEE -> R.string.role_employee
    }
)

@Composable
fun paymentKindLabel(k: PaymentKind): String = stringResource(
    when (k) {
        PaymentKind.CASH -> R.string.kind_cash
        PaymentKind.BANK -> R.string.kind_bank
        PaymentKind.UPI -> R.string.kind_upi
        PaymentKind.CARD -> R.string.kind_card
        PaymentKind.WALLET -> R.string.kind_wallet
        PaymentKind.CHEQUE -> R.string.kind_cheque
    }
)

@Composable
fun partyKindLabel(k: PartyKind): String = stringResource(
    when (k) {
        PartyKind.SUPPLIER -> R.string.party_supplier
        PartyKind.CUSTOMER -> R.string.party_customer
        PartyKind.EMPLOYEE -> R.string.party_employee
    }
)

@Composable
fun typeLabel(t: TxType): String = stringResource(if (t == TxType.EXPENSE) R.string.expense else R.string.income)

@Composable
fun frequencyLabel(f: Frequency): String = stringResource(
    when (f) {
        Frequency.DAILY -> R.string.freq_daily
        Frequency.WEEKLY -> R.string.freq_weekly
        Frequency.MONTHLY -> R.string.freq_monthly
        Frequency.YEARLY -> R.string.freq_yearly
    }
)

@Composable
fun statusLabel(s: ApprovalStatus): String = stringResource(
    when (s) {
        ApprovalStatus.APPROVED -> R.string.status_approved
        ApprovalStatus.PENDING_MANAGER -> R.string.status_pending_manager
        ApprovalStatus.PENDING_OWNER -> R.string.status_pending_owner
        ApprovalStatus.REJECTED -> R.string.status_rejected
    }
)

@Composable
fun paymentStateLabel(s: PaymentState): String = stringResource(
    when (s) {
        PaymentState.PAID -> R.string.pay_paid
        PaymentState.PARTIAL -> R.string.pay_partial
        PaymentState.UNPAID -> R.string.pay_unpaid
    }
)

/** A transaction row used on the dashboard, history, approvals and trash. One merged a11y node. */
@Composable
fun TxListItem(row: TxRow, onClick: () -> Unit, modifier: Modifier = Modifier, showDate: Boolean = true) {
    val t = row.tx
    val color = row.categoryColor?.let { Color(it.toInt()) } ?: MaterialTheme.colorScheme.primary
    val state = paymentState(t.amount, row.paidAmount)
    val typeText = typeLabel(t.type)
    val stateText = paymentStateLabel(state)
    val statusText = statusLabel(t.status)
    val a11y = "$typeText, ${t.title}, ${Money.format(t.amount)}, ${row.categoryName ?: ""}, ${DateRanges.formatDate(t.date)}, $stateText, $statusText"
    // Colour by category: the icon strip uses the category's own colour (fallback: neutral tone)
    val steps = AppTheme.finance.iconSteps
    val tone = row.categoryColor?.let { androidx.compose.ui.graphics.Color(it.toInt()) }
        ?: steps[((row.categoryName ?: t.title).hashCode() and 0x7fffffff) % steps.size]
    Row(
        modifier
            .fillMaxWidth()
            .height(androidx.compose.foundation.layout.IntrinsicSize.Min)
            .heightIn(min = 64.dp)
            .clickable(onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = a11y },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(52.dp).fillMaxHeight().background(tone), contentAlignment = Alignment.Center) {
            Icon(categoryIcon(row.categoryIcon), contentDescription = null, tint = androidx.compose.ui.graphics.Color.White, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.width(Spacing.md))
        Column(Modifier.weight(1f).padding(vertical = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(t.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                if (t.isPersonal) {
                    Spacer(Modifier.width(4.dp))
                    Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.outline)
                }
                if (row.attachmentCount > 0) {
                    Spacer(Modifier.width(4.dp))
                    Icon(Icons.Rounded.AttachFile, contentDescription = null, modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.outline)
                }
            }
            Text(
                listOfNotNull(row.categoryName, row.partyName ?: row.paymentMethodName).joinToString(" · ").uppercase(),
                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(Spacing.sm))
        Column(Modifier.padding(end = Spacing.md, top = 10.dp, bottom = 10.dp), horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
            com.smartexpense.pro.ui.components.AmountText(
                (if (t.type == TxType.INCOME) "+" else "−") + Money.format(t.amount),
                style = MaterialTheme.typography.titleMedium,
                color = if (t.type == TxType.INCOME) AppTheme.finance.income else MaterialTheme.colorScheme.onSurface,
            )
            if (showDate) Text(DateRanges.formatDate(t.date).uppercase(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            when {
                t.status != ApprovalStatus.APPROVED -> StatusChip(t.status)
                state != PaymentState.PAID -> Text(
                    stateText + " · " + Money.compact(t.amount - row.paidAmount),
                    style = MaterialTheme.typography.labelSmall, color = AppTheme.finance.pending,
                )
            }
        }
    }
}
