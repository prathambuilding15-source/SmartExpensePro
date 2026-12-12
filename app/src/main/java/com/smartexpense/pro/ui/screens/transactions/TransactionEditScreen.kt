package com.smartexpense.pro.ui.screens.transactions

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.smartexpense.pro.R
import com.smartexpense.pro.core.Gst
import com.smartexpense.pro.core.Money
import com.smartexpense.pro.data.db.CategoryEntity
import com.smartexpense.pro.data.db.PartyEntity
import com.smartexpense.pro.data.db.PaymentMethodEntity
import com.smartexpense.pro.data.repo.DraftInvalidException
import com.smartexpense.pro.data.repo.MasterRepository
import com.smartexpense.pro.data.repo.TransactionService
import com.smartexpense.pro.domain.FieldError
import com.smartexpense.pro.domain.SplitInput
import com.smartexpense.pro.domain.TransactionDraft
import com.smartexpense.pro.domain.TransactionValidator
import com.smartexpense.pro.domain.TxField
import com.smartexpense.pro.domain.TxType
import com.smartexpense.pro.ui.BaseViewModel
import com.smartexpense.pro.ui.Messenger
import com.smartexpense.pro.ui.components.AppTopBar
import com.smartexpense.pro.ui.components.DateField
import com.smartexpense.pro.ui.components.LabelValue
import com.smartexpense.pro.ui.components.LoadingBox
import com.smartexpense.pro.ui.components.MoneyField
import com.smartexpense.pro.ui.components.SelectField
import com.smartexpense.pro.ui.components.paymentKindLabel
import com.smartexpense.pro.ui.components.partyKindLabel
import com.smartexpense.pro.ui.theme.Spacing
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import javax.inject.Inject

enum class PayMode { FULL, PARTIAL, UNPAID }

data class SplitRow(val name: String = "", val amount: String = "", val isSelf: Boolean = false)

data class TxForm(
    val loaded: Boolean = false,
    val id: Long = 0,
    val type: TxType = TxType.EXPENSE,
    val title: String = "",
    val amount: String = "",
    val gstRateBp: Int = 0,
    val gstInclusive: Boolean = true,
    val date: Long = System.currentTimeMillis(),
    val categoryId: Long? = null,
    val subcategoryId: Long? = null,
    val methodId: Long? = null,
    val partyId: Long? = null,
    val reference: String = "",
    val note: String = "",
    val isPersonal: Boolean = false,
    val payMode: PayMode = PayMode.FULL,
    val paidNow: String = "",
    val splitEnabled: Boolean = false,
    val splits: List<SplitRow> = listOf(SplitRow(isSelf = true), SplitRow()),
    val attachments: List<Uri> = emptyList(),
    val errors: Map<TxField, FieldError> = emptyMap(),
    val saving: Boolean = false,
) {
    val amountPaise: Long get() = Money.parse(amount) ?: 0
    val gst: Gst.Split get() = Gst.compute(amountPaise, gstRateBp, gstInclusive)
}

@HiltViewModel
class TransactionEditViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val tx: TransactionService,
    masters: MasterRepository,
    messenger: Messenger,
) : BaseViewModel(messenger) {
    private val editId: Long = savedState.get<Long>("id") ?: 0L
    private val initialType: TxType = runCatching { TxType.valueOf(savedState.get<String>("type") ?: "EXPENSE") }.getOrDefault(TxType.EXPENSE)

    private val _form = MutableStateFlow(TxForm(type = initialType))
    val form: StateFlow<TxForm> = _form.asStateFlow()

    val categories: StateFlow<List<CategoryEntity>> = masters.observeCategories().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val methods: StateFlow<List<PaymentMethodEntity>> = masters.observePaymentMethods().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val parties: StateFlow<List<PartyEntity>> = masters.observeParties().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    init {
        if (editId == 0L) _form.update { it.copy(loaded = true) }
        else launchSafe {
            val t = tx.byId(editId) ?: throw IllegalArgumentException("Not found")
            val splits = tx.splitsFor(editId)
            _form.value = TxForm(
                loaded = true, id = t.id, type = t.type, title = t.title,
                amount = Money.toInput(if (t.gstInclusive) t.amount else t.taxableAmount),
                gstRateBp = t.gstRateBp, gstInclusive = t.gstInclusive, date = t.date, categoryId = t.categoryId,
                subcategoryId = t.subcategoryId, methodId = t.paymentMethodId, partyId = t.partyId,
                reference = t.reference, note = t.note, isPersonal = t.isPersonal,
                splitEnabled = splits.isNotEmpty(),
                splits = if (splits.isEmpty()) TxForm().splits else splits.map { SplitRow(it.personName, Money.toInput(it.shareAmount), it.isSelf) },
            )
        }
    }

    fun edit(f: (TxForm) -> TxForm) = _form.update { f(it).copy(errors = it.errors) }

    fun splitEqually() = _form.update { f ->
        val total = f.gst.total
        if (total <= 0 || f.splits.isEmpty()) return@update f
        val shares = TransactionValidator.equalShares(total, f.splits.size)
        f.copy(splits = f.splits.mapIndexed { i, r -> r.copy(amount = Money.toInput(shares[i])) })
    }

    private fun toDraft(f: TxForm, selfLabel: String): TransactionDraft {
        val total = f.gst.total
        val paid = when (f.payMode) {
            PayMode.FULL -> total
            PayMode.UNPAID -> 0
            PayMode.PARTIAL -> Money.parse(f.paidNow) ?: -1
        }
        return TransactionDraft(
            id = f.id, type = f.type, title = f.title, amount = f.amountPaise, gstRateBp = f.gstRateBp,
            gstInclusive = f.gstInclusive, date = f.date, categoryId = f.categoryId, subcategoryId = f.subcategoryId,
            paymentMethodId = f.methodId, partyId = f.partyId, reference = f.reference, note = f.note,
            isPersonal = f.isPersonal, paidNow = paid,
            splits = if (f.splitEnabled && f.type == TxType.EXPENSE) f.splits.map { SplitInput(if (it.isSelf) it.name.ifBlank { selfLabel } else it.name, null, Money.parse(it.amount) ?: 0, it.isSelf) } else emptyList(),
        )
    }

    fun save(selfLabel: String, onSaved: () -> Unit) {
        val f = _form.value
        if (f.saving) return
        if (f.amount.isNotBlank() && Money.parse(f.amount) == null) {
            _form.update { it.copy(errors = mapOf(TxField.AMOUNT to FieldError.AMOUNT_INVALID)) }
            return
        }
        _form.update { it.copy(saving = true, errors = emptyMap()) }
        launchSafe(onError = { t ->
            _form.update { it.copy(saving = false, errors = (t as? DraftInvalidException)?.errors ?: emptyMap()) }
        }) {
            tx.save(toDraft(f, selfLabel), f.attachments)
            _form.update { it.copy(saving = false) }
            messenger.info(R.string.msg_saved)
            onSaved()
        }
    }
}

fun fieldErrorRes(e: FieldError): Int = when (e) {
    FieldError.REQUIRED -> R.string.fe_required
    FieldError.TOO_LONG -> R.string.fe_too_long
    FieldError.AMOUNT_INVALID -> R.string.fe_amount_invalid
    FieldError.AMOUNT_TOO_LARGE -> R.string.fe_amount_large
    FieldError.DATE_IN_FUTURE -> R.string.fe_future_date
    FieldError.PAID_EXCEEDS_TOTAL -> R.string.fe_paid_exceeds
    FieldError.PAID_NEGATIVE -> R.string.fe_amount_invalid
    FieldError.AMOUNT_BELOW_PAID -> R.string.fe_below_paid
    FieldError.SPLIT_SUM_MISMATCH -> R.string.fe_split_sum
    FieldError.SPLIT_SHARE_INVALID -> R.string.fe_split_share
    FieldError.SPLIT_NAME_REQUIRED -> R.string.fe_split_name
    FieldError.GST_INVALID -> R.string.fe_gst
    FieldError.SUBCATEGORY_MISMATCH -> R.string.fe_subcategory
}

@Composable
private fun err(form: TxForm, field: TxField): String? = form.errors[field]?.let { stringResource(fieldErrorRes(it)) }

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun TransactionEditScreen(onBack: () -> Unit, vm: TransactionEditViewModel = hiltViewModel()) {
    val f by vm.form.collectAsStateWithLifecycle()
    val allCats by vm.categories.collectAsStateWithLifecycle()
    val methods by vm.methods.collectAsStateWithLifecycle()
    val parties by vm.parties.collectAsStateWithLifecycle()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) vm.edit { it.copy(attachments = (it.attachments + uris).distinct().take(10)) }
    }
    val kindNames = com.smartexpense.pro.domain.PaymentKind.entries.associateWith { paymentKindLabel(it) }
    val partyKindNames = com.smartexpense.pro.domain.PartyKind.entries.associateWith { partyKindLabel(it) }
    val myShareLabel = stringResource(R.string.my_share)

    Column(Modifier.fillMaxSize()) {
        AppTopBar(
            stringResource(if (f.id == 0L) (if (f.type == TxType.EXPENSE) R.string.add_expense else R.string.add_income) else R.string.edit_transaction),
            onBack = onBack,
        )
        if (!f.loaded) { LoadingBox(); return@Column }
        val topCats = allCats.filter { it.parentId == null && it.type == f.type }
        val subCats = allCats.filter { it.parentId != null && it.parentId == f.categoryId }

        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).imePadding().padding(horizontal = Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                listOf(TxType.EXPENSE, TxType.INCOME).forEachIndexed { i, t ->
                    SegmentedButton(
                        selected = f.type == t,
                        onClick = { vm.edit { it.copy(type = t, categoryId = null, subcategoryId = null, splitEnabled = false) } },
                        shape = SegmentedButtonDefaults.itemShape(i, 2),
                    ) { Text(stringResource(if (t == TxType.EXPENSE) R.string.expense else R.string.income)) }
                }
            }
            OutlinedTextField(
                f.title, { v -> vm.edit { it.copy(title = v.take(TransactionValidator.MAX_TITLE + 5)) } },
                label = { Text(stringResource(R.string.title_field)) }, singleLine = true,
                isError = err(f, TxField.TITLE) != null, supportingText = err(f, TxField.TITLE)?.let { { Text(it) } },
                modifier = Modifier.fillMaxWidth(),
            )
            MoneyField(f.amount, { v -> vm.edit { it.copy(amount = v) } }, stringResource(R.string.amount), error = err(f, TxField.AMOUNT))

            // GST
            Text(stringResource(R.string.gst_rate), style = MaterialTheme.typography.labelLarge)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Gst.STANDARD_RATES_BP.forEach { r ->
                    FilterChip(selected = f.gstRateBp == r, onClick = { vm.edit { it.copy(gstRateBp = r) } }, label = { Text(if (r == 0) stringResource(R.string.no_gst) else Gst.label(r)) })
                }
            }
            if (f.gstRateBp > 0) {
                SwitchRow(stringResource(R.string.gst_inclusive), f.gstInclusive) { v -> vm.edit { it.copy(gstInclusive = v) } }
                Surface(color = MaterialTheme.colorScheme.surfaceContainerLow, shape = MaterialTheme.shapes.medium) {
                    Column(Modifier.padding(Spacing.md).semantics { liveRegion = LiveRegionMode.Polite }) {
                        LabelValue(stringResource(R.string.taxable_value), Money.format(f.gst.taxable))
                        LabelValue(stringResource(R.string.gst_amount) + " (" + Gst.label(f.gstRateBp) + ")", Money.format(f.gst.gst))
                        LabelValue(stringResource(R.string.cgst_sgst), Money.format(f.gst.gst - f.gst.gst / 2) + " + " + Money.format(f.gst.gst / 2))
                        LabelValue(stringResource(R.string.total), Money.format(f.gst.total))
                    }
                }
            }

            DateField(stringResource(R.string.date), f.date, { d -> vm.edit { it.copy(date = d) } }, error = err(f, TxField.DATE))
            SelectField(
                stringResource(R.string.category), topCats, topCats.firstOrNull { it.id == f.categoryId }, { it.name },
                { c -> vm.edit { it.copy(categoryId = c?.id, subcategoryId = null) } }, error = err(f, TxField.CATEGORY),
            )
            if (subCats.isNotEmpty()) {
                SelectField(
                    stringResource(R.string.subcategory), subCats, subCats.firstOrNull { it.id == f.subcategoryId }, { it.name },
                    { c -> vm.edit { it.copy(subcategoryId = c?.id) } }, allowNone = true, error = err(f, TxField.SUBCATEGORY),
                )
            }
            SelectField(
                stringResource(R.string.payment_method), methods, methods.firstOrNull { it.id == f.methodId },
                { it.name + " · " + (kindNames[it.kind] ?: it.kind.name) }, { m -> vm.edit { it.copy(methodId = m?.id) } }, allowNone = true,
            )
            SelectField(
                stringResource(if (f.type == TxType.EXPENSE) R.string.paid_to else R.string.received_from), parties,
                parties.firstOrNull { it.id == f.partyId }, { it.name + " · " + (partyKindNames[it.kind] ?: it.kind.name) },
                { p -> vm.edit { it.copy(partyId = p?.id) } }, allowNone = true,
            )
            OutlinedTextField(
                f.reference, { v -> vm.edit { it.copy(reference = v.take(40)) } }, label = { Text(stringResource(R.string.reference)) },
                singleLine = true, modifier = Modifier.fillMaxWidth(),
            )

            if (f.id == 0L) {
                Text(stringResource(R.string.payment_status), style = MaterialTheme.typography.labelLarge)
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    PayMode.entries.forEachIndexed { i, m ->
                        SegmentedButton(selected = f.payMode == m, onClick = { vm.edit { it.copy(payMode = m) } }, shape = SegmentedButtonDefaults.itemShape(i, 3)) {
                            Text(stringResource(when (m) { PayMode.FULL -> R.string.pay_paid; PayMode.PARTIAL -> R.string.pay_partial; PayMode.UNPAID -> R.string.pay_unpaid }), maxLines = 1)
                        }
                    }
                }
                if (f.payMode == PayMode.PARTIAL) {
                    MoneyField(f.paidNow, { v -> vm.edit { it.copy(paidNow = v) } }, stringResource(R.string.amount_paid_now), error = err(f, TxField.PAID))
                    val due = f.gst.total - (Money.parse(f.paidNow) ?: 0)
                    Text(stringResource(R.string.balance_due, Money.format(due.coerceAtLeast(0))), style = MaterialTheme.typography.bodySmall)
                }
            }

            SwitchRow(stringResource(R.string.personal_private), f.isPersonal, icon = true, enabled = f.id == 0L) { v -> vm.edit { it.copy(isPersonal = v) } }

            if (f.type == TxType.EXPENSE) {
                SwitchRow(stringResource(R.string.split_expense), f.splitEnabled) { v -> vm.edit { it.copy(splitEnabled = v) } }
                if (f.splitEnabled) SplitEditor(f, vm)
            }

            // Attachments
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.receipts), style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                TextButton(onClick = { picker.launch(arrayOf("image/*", "application/pdf")) }) {
                    Icon(Icons.Rounded.AttachFile, contentDescription = null); Spacer(Modifier.width(4.dp)); Text(stringResource(R.string.attach))
                }
            }
            if (f.attachments.isNotEmpty()) {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    f.attachments.forEachIndexed { i, u ->
                        InputChip(
                            selected = false, onClick = {},
                            label = { Text(stringResource(R.string.receipt_n, i + 1)) },
                            trailingIcon = {
                                IconButton(onClick = { vm.edit { it.copy(attachments = it.attachments - u) } }) {
                                    Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.remove))
                                }
                            },
                        )
                    }
                }
            }
            Text(stringResource(R.string.receipts_encrypted_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

            OutlinedTextField(
                f.note, { v -> vm.edit { it.copy(note = v.take(TransactionValidator.MAX_NOTE + 10)) } },
                label = { Text(stringResource(R.string.note)) }, minLines = 2,
                isError = err(f, TxField.NOTE) != null, supportingText = err(f, TxField.NOTE)?.let { { Text(it) } },
                modifier = Modifier.fillMaxWidth(),
            )
            if (f.errors.isNotEmpty()) {
                Text(stringResource(R.string.err_fix_fields), color = MaterialTheme.colorScheme.error, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive })
            }
            Button(onClick = { vm.save(myShareLabel, onBack) }, enabled = !f.saving, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                Text(stringResource(R.string.save))
            }
            Spacer(Modifier.height(Spacing.xl))
        }
    }
}

@Composable
private fun SplitEditor(f: TxForm, vm: TransactionEditViewModel) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainerLow, shape = MaterialTheme.shapes.medium) {
        Column(Modifier.padding(Spacing.md), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            f.splits.forEachIndexed { i, r ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = if (r.isSelf && r.name.isEmpty()) stringResource(R.string.my_share) else r.name,
                        onValueChange = { v -> vm.edit { it.copy(splits = it.splits.toMutableList().also { l -> l[i] = r.copy(name = v) }) } },
                        label = { Text(stringResource(R.string.person)) }, singleLine = true, enabled = !r.isSelf, modifier = Modifier.weight(1.3f),
                    )
                    Spacer(Modifier.width(Spacing.xs))
                    OutlinedTextField(
                        value = r.amount,
                        onValueChange = { v -> if (v.all { c -> c.isDigit() || c == '.' }) vm.edit { it.copy(splits = it.splits.toMutableList().also { l -> l[i] = r.copy(amount = v) }) } },
                        label = { Text(stringResource(R.string.share)) }, singleLine = true, prefix = { Text("₹") }, modifier = Modifier.weight(1f),
                    )
                    if (!r.isSelf && f.splits.size > 2) {
                        IconButton(onClick = { vm.edit { it.copy(splits = it.splits.filterIndexed { j, _ -> j != i }) } }) {
                            Icon(Icons.Rounded.Delete, contentDescription = stringResource(R.string.remove))
                        }
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                OutlinedButton(onClick = { vm.edit { it.copy(splits = it.splits + SplitRow()) } }) { Text(stringResource(R.string.add_person)) }
                OutlinedButton(onClick = vm::splitEqually) { Text(stringResource(R.string.split_equally)) }
            }
            val sum = f.splits.sumOf { Money.parse(it.amount) ?: 0 }
            Text(
                stringResource(R.string.split_progress, Money.format(sum), Money.format(f.gst.total)),
                style = MaterialTheme.typography.bodySmall,
                color = if (sum == f.gst.total) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
            )
            f.errors[TxField.SPLITS]?.let { Text(stringResource(fieldErrorRes(it)), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
        }
    }
}

@Composable
fun SwitchRow(label: String, checked: Boolean, icon: Boolean = false, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    val on = stringResource(R.string.on)
    val off = stringResource(R.string.off)
    Row(
        Modifier.fillMaxWidth().padding(vertical = Spacing.xs).semantics(mergeDescendants = true) { stateDescription = if (checked) on else off },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon) { Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.padding(end = Spacing.sm)) }
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange, enabled = enabled)
    }
}
