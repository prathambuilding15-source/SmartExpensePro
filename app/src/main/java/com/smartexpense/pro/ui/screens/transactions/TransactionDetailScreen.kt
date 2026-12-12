package com.smartexpense.pro.ui.screens.transactions

import android.content.Intent
import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.smartexpense.pro.R
import com.smartexpense.pro.core.DateRanges
import com.smartexpense.pro.core.Gst
import com.smartexpense.pro.core.Money
import com.smartexpense.pro.data.db.ApprovalEntity
import com.smartexpense.pro.data.db.AttachmentEntity
import com.smartexpense.pro.data.db.PaymentEntity
import com.smartexpense.pro.data.db.PaymentMethodEntity
import com.smartexpense.pro.data.db.SplitShareEntity
import com.smartexpense.pro.data.db.TxRow
import com.smartexpense.pro.data.repo.MasterRepository
import com.smartexpense.pro.data.repo.SessionManager
import com.smartexpense.pro.data.repo.TransactionService
import com.smartexpense.pro.data.security.AttachmentStore
import com.smartexpense.pro.domain.ApprovalPolicy
import com.smartexpense.pro.domain.Decision
import com.smartexpense.pro.domain.Permission
import com.smartexpense.pro.domain.paymentState
import com.smartexpense.pro.ui.BaseViewModel
import com.smartexpense.pro.ui.Messenger
import com.smartexpense.pro.ui.components.AmountText
import com.smartexpense.pro.ui.components.AppTopBar
import com.smartexpense.pro.ui.components.ConfirmDialog
import com.smartexpense.pro.ui.components.DateField
import com.smartexpense.pro.ui.components.EmptyState
import com.smartexpense.pro.ui.components.LabelValue
import com.smartexpense.pro.ui.components.LoadingBox
import com.smartexpense.pro.ui.components.MoneyField
import com.smartexpense.pro.ui.components.SectionCard
import com.smartexpense.pro.ui.components.SelectField
import com.smartexpense.pro.ui.components.StatusChip
import com.smartexpense.pro.ui.components.paymentStateLabel
import com.smartexpense.pro.ui.components.statusLabel
import com.smartexpense.pro.ui.components.typeLabel
import com.smartexpense.pro.ui.navigation.Routes
import com.smartexpense.pro.ui.theme.Spacing
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject

/** Loading = not yet emitted; Missing = not found or not visible to this user. */
sealed interface DetailLoad {
    data object Loading : DetailLoad
    data object Missing : DetailLoad
    data class Ready(val row: TxRow) : DetailLoad
}

@HiltViewModel
class TransactionDetailViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val tx: TransactionService,
    private val session: SessionManager,
    private val store: AttachmentStore,
    masters: MasterRepository,
    messenger: Messenger,
) : BaseViewModel(messenger) {
    val id: Long = savedState.get<Long>("id") ?: 0L
    val row: StateFlow<DetailLoad> = tx.observeRow(id).map { r -> if (r == null) DetailLoad.Missing else DetailLoad.Ready(r) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), DetailLoad.Loading)
    val payments: StateFlow<List<PaymentEntity>> = tx.observePayments(id).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val splits: StateFlow<List<SplitShareEntity>> = tx.observeSplits(id).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val attachments: StateFlow<List<AttachmentEntity>> = tx.observeAttachments(id).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val approvals: StateFlow<List<ApprovalEntity>> = tx.observeApprovals(id).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val methods: StateFlow<List<PaymentMethodEntity>> = masters.observePaymentMethods().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun canEdit(r: TxRow): Boolean = session.user.value?.let { ApprovalPolicy.canEdit(it.role, it.id, r.tx.createdBy, r.tx.isPersonal, r.tx.status) } ?: false
    fun canDelete(r: TxRow): Boolean = session.user.value?.let { ApprovalPolicy.canDelete(it.role, it.id, r.tx.createdBy, r.tx.isPersonal, r.tx.status) } ?: false
    fun canDecide(r: TxRow): Boolean = session.user.value?.let { ApprovalPolicy.canAct(it.role, it.id, r.tx.createdBy, r.tx.status) } ?: false
    fun canPay(r: TxRow): Boolean = session.has(Permission.RECORD_PAYMENTS) || session.user.value?.id == r.tx.createdBy
    fun canCreate(): Boolean = session.has(Permission.CREATE_TRANSACTION)
    fun canDeletePayment(): Boolean = session.has(Permission.RECORD_PAYMENTS)

    fun delete(onDone: () -> Unit) = launchSafe { tx.softDelete(id); messenger.info(R.string.msg_moved_to_trash); onDone() }
    fun duplicate(onDone: (Long) -> Unit) = launchSafe { val newId = tx.duplicate(id); messenger.info(R.string.msg_duplicated); onDone(newId) }
    fun recordPayment(amount: Long, date: Long, methodId: Long?, note: String, onDone: () -> Unit) =
        launchSafe { tx.recordPayment(id, amount, date, methodId, note); messenger.info(R.string.msg_payment_recorded); onDone() }
    fun deletePayment(p: PaymentEntity) = launchSafe { tx.deletePayment(p) }
    fun settle(s: SplitShareEntity, v: Boolean) = launchSafe { tx.setSplitSettled(s.id, id, v) }
    fun addAttachments(uris: List<android.net.Uri>) = launchSafe { tx.addAttachments(id, uris); messenger.info(R.string.msg_saved) }
    fun deleteAttachment(a: AttachmentEntity) = launchSafe { tx.deleteAttachment(a) }
    fun decide(d: Decision, comment: String, onDone: () -> Unit) = launchSafe {
        tx.decide(id, d, comment)
        messenger.info(if (d == Decision.APPROVE) R.string.msg_approved else R.string.msg_rejected)
        onDone()
    }

    suspend fun decrypt(a: AttachmentEntity): ByteArray = withContext(Dispatchers.IO) { store.read(a.storedName) }
    suspend fun exportForViewing(a: AttachmentEntity): File = withContext(Dispatchers.IO) { store.exportForViewing(a.storedName, a.originalName) }
}

@Composable
fun TransactionDetailScreen(onBack: () -> Unit, navigate: (String) -> Unit, vm: TransactionDetailViewModel = hiltViewModel()) {
    val load by vm.row.collectAsStateWithLifecycle()
    var confirmDelete by remember { mutableStateOf(false) }
    var showPay by remember { mutableStateOf(false) }
    var decision by remember { mutableStateOf<Decision?>(null) }
    var viewing by remember { mutableStateOf<AttachmentEntity?>(null) }

    Column(Modifier.fillMaxSize()) {
        val ready = load as? DetailLoad.Ready
        AppTopBar(stringResource(R.string.transaction), onBack = onBack, actions = {
            if (ready != null) {
                val r = ready.row
                if (vm.canCreate()) IconButton(onClick = { vm.duplicate { navigate(Routes.txDetail(it)) } }) {
                    Icon(Icons.Rounded.ContentCopy, contentDescription = stringResource(R.string.duplicate))
                }
                if (vm.canEdit(r)) IconButton(onClick = { navigate(Routes.txEdit(r.tx.id, r.tx.type.name)) }) {
                    Icon(Icons.Rounded.Edit, contentDescription = stringResource(R.string.edit))
                }
                if (vm.canDelete(r)) IconButton(onClick = { confirmDelete = true }) {
                    Icon(Icons.Rounded.Delete, contentDescription = stringResource(R.string.delete))
                }
            }
        })
        when (val l = load) {
            DetailLoad.Loading -> LoadingBox()
            DetailLoad.Missing -> EmptyState(R.string.not_found_or_private, icon = Icons.Rounded.Lock)
            is DetailLoad.Ready -> DetailBody(l.row, vm, onPay = { showPay = true }, onDecide = { decision = it }, onView = { viewing = it })
        }
    }

    if (confirmDelete) {
        ConfirmDialog(
            stringResource(R.string.delete), stringResource(R.string.delete_confirm_msg), stringResource(R.string.delete),
            onConfirm = { vm.delete(onBack) }, onDismiss = { confirmDelete = false }, destructive = true,
        )
    }
    val ready = load as? DetailLoad.Ready
    if (showPay && ready != null) PaymentDialog(ready.row, vm) { showPay = false }
    decision?.let { d -> DecisionDialog(d, onConfirm = { c -> vm.decide(d, c) { decision = null } }, onDismiss = { decision = null }) }
    viewing?.let { a -> AttachmentViewer(a, vm) { viewing = null } }
}

@Composable
private fun DetailBody(
    r: TxRow,
    vm: TransactionDetailViewModel,
    onPay: () -> Unit,
    onDecide: (Decision) -> Unit,
    onView: (AttachmentEntity) -> Unit,
) {
    val t = r.tx
    val payments by vm.payments.collectAsStateWithLifecycle()
    val splits by vm.splits.collectAsStateWithLifecycle()
    val attachments by vm.attachments.collectAsStateWithLifecycle()
    val approvals by vm.approvals.collectAsStateWithLifecycle()
    val methods by vm.methods.collectAsStateWithLifecycle()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris -> if (uris.isNotEmpty()) vm.addAttachments(uris) }
    val due = (t.amount - r.paidAmount).coerceAtLeast(0)

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = Spacing.lg),
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(typeLabel(t.type), style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                StatusChip(t.status)
            }
            Text(t.title, style = MaterialTheme.typography.headlineSmall)
            AmountText(t.amount, t.type, style = MaterialTheme.typography.displaySmall)
            Text(
                paymentStateLabel(paymentState(t.amount, r.paidAmount)) + if (due > 0) " · " + stringResource(R.string.balance_due, Money.format(due)) else "",
                style = MaterialTheme.typography.bodyMedium,
            )
            if (t.isPersonal) Text(stringResource(R.string.personal_private_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        if (vm.canDecide(r)) {
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                Button(onClick = { onDecide(Decision.APPROVE) }, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Rounded.CheckCircle, contentDescription = null); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.approve))
                }
                OutlinedButton(onClick = { onDecide(Decision.REJECT) }, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Rounded.Cancel, contentDescription = null); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.reject))
                }
            }
        }

        SectionCard(stringResource(R.string.details)) {
            LabelValue(stringResource(R.string.date), DateRanges.formatDate(t.date))
            LabelValue(stringResource(R.string.category), listOfNotNull(r.categoryName, r.subcategoryName).joinToString(" › ").ifEmpty { "—" })
            LabelValue(stringResource(R.string.payment_method), r.paymentMethodName ?: "—")
            LabelValue(stringResource(R.string.party), r.partyName ?: "—")
            if (t.reference.isNotBlank()) LabelValue(stringResource(R.string.reference), t.reference)
            if (t.gstRateBp > 0) {
                LabelValue(stringResource(R.string.taxable_value), Money.format(t.taxableAmount))
                LabelValue(stringResource(R.string.gst_amount) + " (" + Gst.label(t.gstRateBp) + ")", Money.format(t.gstAmount))
            }
            LabelValue(stringResource(R.string.created_by), r.creatorName ?: "—")
            LabelValue(stringResource(R.string.last_updated), DateRanges.formatDateTime(t.updatedAt))
            if (t.recurringRuleId != null) LabelValue(stringResource(R.string.source), stringResource(R.string.recurring))
            if (t.note.isNotBlank()) {
                Spacer(Modifier.height(Spacing.xs))
                Text(t.note, style = MaterialTheme.typography.bodyMedium)
            }
        }

        SectionCard(
            stringResource(R.string.payments),
            action = { if (due > 0 && vm.canPay(r)) TextButton(onClick = onPay) { Text(stringResource(R.string.record_payment)) } },
        ) {
            if (payments.isEmpty()) Text(stringResource(R.string.no_payments_yet), style = MaterialTheme.typography.bodyMedium)
            payments.forEach { p ->
                ListItem(
                    headlineContent = { Text(Money.format(p.amount)) },
                    supportingContent = {
                        Text(listOfNotNull(DateRanges.formatDate(p.date), methods.firstOrNull { it.id == p.paymentMethodId }?.name, p.note.takeIf { it.isNotBlank() }).joinToString(" · "))
                    },
                    trailingContent = {
                        if (vm.canDeletePayment()) IconButton(onClick = { vm.deletePayment(p) }) { Icon(Icons.Rounded.Delete, contentDescription = stringResource(R.string.delete)) }
                    },
                )
            }
            LabelValue(stringResource(R.string.paid), Money.format(r.paidAmount))
            LabelValue(stringResource(R.string.due), Money.format(due))
        }

        if (splits.isNotEmpty()) {
            SectionCard(stringResource(R.string.split_expense)) {
                splits.forEach { s ->
                    Row(Modifier.fillMaxWidth().heightIn(min = Spacing.minTouch), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(s.personName, style = MaterialTheme.typography.bodyLarge)
                            Text(
                                if (s.isSelf) stringResource(R.string.my_share) else if (s.settled) stringResource(R.string.settled) else stringResource(R.string.owes_you),
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Text(Money.format(s.shareAmount), style = MaterialTheme.typography.titleSmall)
                        if (!s.isSelf) Checkbox(checked = s.settled, onCheckedChange = { v -> vm.settle(s, v) }, enabled = vm.canEdit(r))
                    }
                }
            }
        }

        SectionCard(
            stringResource(R.string.receipts),
            action = {
                if (vm.canEdit(r)) TextButton(onClick = { picker.launch(arrayOf("image/*", "application/pdf")) }) {
                    Icon(Icons.Rounded.AttachFile, contentDescription = null); Text(stringResource(R.string.attach))
                }
            },
        ) {
            if (attachments.isEmpty()) Text(stringResource(R.string.no_receipts), style = MaterialTheme.typography.bodyMedium)
            attachments.forEach { a ->
                ListItem(
                    modifier = Modifier.heightIn(min = Spacing.minTouch),
                    leadingContent = { Icon(if (a.mimeType.startsWith("image/")) Icons.Rounded.Image else Icons.Rounded.Description, contentDescription = null) },
                    headlineContent = { Text(a.originalName, maxLines = 1) },
                    supportingContent = { Text("${a.sizeBytes / 1024} KB · " + stringResource(R.string.encrypted)) },
                    trailingContent = {
                        Row {
                            TextButton(onClick = { onView(a) }) { Text(stringResource(R.string.view)) }
                            if (vm.canEdit(r)) IconButton(onClick = { vm.deleteAttachment(a) }) { Icon(Icons.Rounded.Delete, contentDescription = stringResource(R.string.remove)) }
                        }
                    },
                )
            }
        }

        if (approvals.isNotEmpty()) {
            SectionCard(stringResource(R.string.approval_history)) {
                approvals.forEach { a ->
                    Column(Modifier.padding(vertical = Spacing.xs)) {
                        Text("${a.actorName}: ${statusLabel(a.toStatus)}", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            DateRanges.formatDateTime(a.timestamp) + if (a.comment.isNotBlank()) " · ${a.comment}" else "",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(Spacing.xl))
    }
}

@Composable
private fun PaymentDialog(r: TxRow, vm: TransactionDetailViewModel, onDismiss: () -> Unit) {
    val methods by vm.methods.collectAsStateWithLifecycle()
    val due = r.tx.amount - r.paidAmount
    var amount by remember { mutableStateOf(Money.toInput(due)) }
    var date by remember { mutableStateOf(System.currentTimeMillis()) }
    var methodId by remember { mutableStateOf(r.tx.paymentMethodId) }
    var note by remember { mutableStateOf("") }
    val parsed = Money.parse(amount)
    val error = when {
        parsed == null || parsed <= 0 -> stringResource(R.string.fe_amount_invalid)
        parsed > due -> stringResource(R.string.fe_paid_exceeds)
        else -> null
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.record_payment)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                Text(stringResource(R.string.balance_due, Money.format(due)), style = MaterialTheme.typography.bodyMedium)
                MoneyField(amount, { amount = it }, stringResource(R.string.amount), error = if (amount.isEmpty()) null else error)
                DateField(stringResource(R.string.date), date, { date = it })
                SelectField(stringResource(R.string.payment_method), methods, methods.firstOrNull { it.id == methodId }, { it.name }, { methodId = it?.id }, allowNone = true)
                OutlinedTextField(note, { note = it.take(100) }, label = { Text(stringResource(R.string.note)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            TextButton(enabled = error == null, onClick = { vm.recordPayment(parsed!!, date, methodId, note, onDismiss) }) { Text(stringResource(R.string.save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
fun DecisionDialog(d: Decision, onConfirm: (String) -> Unit, onDismiss: () -> Unit) {
    var comment by remember { mutableStateOf("") }
    val needsReason = d == Decision.REJECT
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (d == Decision.APPROVE) R.string.approve else R.string.reject)) },
        text = {
            OutlinedTextField(
                comment, { comment = it.take(200) },
                label = { Text(stringResource(if (needsReason) R.string.reject_reason else R.string.comment_optional)) },
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = { TextButton(enabled = !needsReason || comment.isNotBlank(), onClick = { onConfirm(comment) }) { Text(stringResource(R.string.ok)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

/** Images are decrypted into memory and shown in-app; PDFs are decrypted to a cache file and opened read-only. */
@Composable
private fun AttachmentViewer(a: AttachmentEntity, vm: TransactionDetailViewModel, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var bitmap by remember { mutableStateOf<android.graphics.Bitmap?>(null) }
    var failed by remember { mutableStateOf(false) }
    LaunchedEffect(a.id) {
        try {
            if (a.mimeType.startsWith("image/")) {
                val bytes = vm.decrypt(a)
                bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                if (bitmap == null) failed = true
            } else {
                val f = vm.exportForViewing(a)
                val uri = FileProvider.getUriForFile(context, context.packageName + ".fileprovider", f)
                val intent = Intent(Intent.ACTION_VIEW).setDataAndType(uri, a.mimeType).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                intent.clipData = android.content.ClipData.newUri(context.contentResolver, a.originalName, uri)
                com.smartexpense.pro.ui.ExternalAppGuard.begin()
                context.startActivity(Intent.createChooser(intent, a.originalName).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
                onDismiss()
            }
        } catch (e: Exception) {
            failed = true
        }
    }
    if (!a.mimeType.startsWith("image/") && !failed) return
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(a.originalName, maxLines = 1) },
        text = {
            when {
                failed -> Text(stringResource(R.string.err_open_attachment))
                bitmap == null -> LoadingBox(Modifier.height(200.dp))
                else -> Image(bitmap!!.asImageBitmap(), contentDescription = a.originalName, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxWidth().heightIn(max = 480.dp))
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) } },
    )
}
