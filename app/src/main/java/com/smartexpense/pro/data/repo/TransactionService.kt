package com.smartexpense.pro.data.repo

import com.smartexpense.pro.R
import android.net.Uri
import androidx.room.withTransaction
import com.smartexpense.pro.core.DateRanges
import com.smartexpense.pro.core.Gst
import com.smartexpense.pro.core.Money
import com.smartexpense.pro.data.db.AppDatabase
import com.smartexpense.pro.data.db.ApprovalEntity
import com.smartexpense.pro.data.db.AttachmentEntity
import com.smartexpense.pro.data.db.PaymentEntity
import com.smartexpense.pro.data.db.SplitShareEntity
import com.smartexpense.pro.data.db.TransactionEntity
import com.smartexpense.pro.data.db.TxRow
import com.smartexpense.pro.data.security.AttachmentStore
import com.smartexpense.pro.domain.ApprovalPolicy
import com.smartexpense.pro.domain.ApprovalStatus
import com.smartexpense.pro.domain.Decision
import com.smartexpense.pro.domain.FieldError
import com.smartexpense.pro.domain.Permission
import com.smartexpense.pro.domain.Role
import com.smartexpense.pro.domain.TransactionDraft
import com.smartexpense.pro.domain.TransactionValidator
import com.smartexpense.pro.domain.TxField
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.withContext
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

class DraftInvalidException(val errors: Map<TxField, FieldError>) : IllegalArgumentException("Invalid transaction: $errors")

@OptIn(ExperimentalCoroutinesApi::class)
@Singleton
class TransactionService @Inject constructor(
    private val db: AppDatabase,
    private val session: SessionManager,
    private val audit: AuditLogger,
    private val attachments: AttachmentStore,
    private val clock: Clock,
) {
    private val txDao = db.transactionDao()
    private val payDao = db.paymentDao()
    private val splitDao = db.splitDao()
    private val attDao = db.attachmentDao()
    private val apprDao = db.approvalDao()

    /** Emits rows visible to whoever is signed in; re-queries when the user changes. */
    fun observeRows(from: Long, to: Long): Flow<List<TxRow>> = session.user.flatMapLatest { u ->
        if (u == null) flowOf(emptyList()) else txDao.observeRows(from, to, u.id, session.viewAll)
    }

    fun observeRecent(limit: Int): Flow<List<TxRow>> = session.user.flatMapLatest { u ->
        if (u == null) flowOf(emptyList()) else txDao.observeRecent(u.id, session.viewAll, limit)
    }

    fun observeDeleted(): Flow<List<TxRow>> = session.user.flatMapLatest { u ->
        if (u == null) flowOf(emptyList()) else txDao.observeDeleted(u.id, session.viewAll)
    }

    fun observeOutstanding(): Flow<List<TxRow>> = session.user.flatMapLatest { u ->
        if (u == null) flowOf(emptyList()) else txDao.observeOutstanding(u.id, session.viewAll)
    }

    fun observeApprovalInbox(): Flow<List<TxRow>> = session.user.flatMapLatest { u ->
        val statuses = u?.let { ApprovalPolicy.inboxStatuses(it.role) }.orEmpty()
        if (statuses.isEmpty()) flowOf(emptyList()) else txDao.observeByStatus(statuses.map { it.name })
    }

    fun observePendingCount(): Flow<Int> = session.user.flatMapLatest { u ->
        val statuses = u?.let { ApprovalPolicy.inboxStatuses(it.role) }.orEmpty()
        if (statuses.isEmpty()) flowOf(0) else txDao.observePendingCount(statuses.map { it.name })
    }

    fun observeSplitReceivable(): Flow<Long> = session.user.flatMapLatest { u ->
        if (u == null) flowOf(0L) else splitDao.observeReceivable(u.id, session.viewAll)
    }

    /** Detail view; returns an empty flow if the signed-in user may not see the row. */
    fun observeRow(id: Long): Flow<TxRow?> = txDao.observeRow(id).flatMapLatest { row ->
        val u = session.user.value
        if (row == null || u == null) flowOf(null)
        else if (ApprovalPolicy.canView(u.role, u.id, row.tx.createdBy, row.tx.isPersonal)) flowOf(row)
        else flowOf(null)
    }

    fun observePayments(txId: Long) = payDao.observeFor(txId)
    fun observeSplits(txId: Long) = splitDao.observeFor(txId)
    fun observeAttachments(txId: Long) = attDao.observeFor(txId)
    fun observeApprovals(txId: Long) = apprDao.observeFor(txId)

    suspend fun byId(id: Long): TransactionEntity? = withContext(Dispatchers.IO) {
        val t = txDao.byId(id) ?: return@withContext null
        val u = session.current()
        if (ApprovalPolicy.canView(u.role, u.id, t.createdBy, t.isPersonal)) t else null
    }

    suspend fun splitsFor(txId: Long) = withContext(Dispatchers.IO) { splitDao.forTx(txId) }

    /**
     * Creates or updates a transaction. Validates, computes GST, applies the approval policy,
     * records the initial payment, split shares and encrypted attachments, and writes an audit entry.
     */
    suspend fun save(draft: TransactionDraft, newAttachments: List<Uri> = emptyList()): Long = withContext(Dispatchers.IO) {
        val u = session.require(Permission.CREATE_TRANSACTION)
        val todayEnd = DateRanges.endOfDay(LocalDate.now(DateRanges.zone))
        val subParent = draft.subcategoryId?.let { db.categoryDao().byId(it)?.parentId }
        val existing = if (draft.id != 0L) txDao.byId(draft.id) ?: throw IllegalArgumentException("Not found") else null
        val alreadyPaid = existing?.let { payDao.paidFor(it.id) } ?: 0L
        // Authorisation before validation, so a caller learns nothing about records it may not edit.
        if (existing != null && !ApprovalPolicy.canEdit(u.role, u.id, existing.createdBy, existing.isPersonal, existing.status)) {
            throw PermissionDeniedException(Permission.EDIT_ANY_TRANSACTION)
        }
        val errors = TransactionValidator.validate(draft, todayEnd, subParent, alreadyPaid)
        if (errors.isNotEmpty()) throw DraftInvalidException(errors)
        // Import files before the DB transaction (file IO); clean them up if the DB write fails.
        val stored = newAttachments.map { attachments.import(it) }
        val gst = Gst.compute(draft.amount, draft.gstRateBp, draft.gstInclusive)
        val now = clock.now()
        try {
            val id = db.withTransaction {
                val id: Long
                if (existing == null) {
                    val status = ApprovalPolicy.initialStatus(u.role, draft.isPersonal)
                    id = txDao.insert(
                        TransactionEntity(
                            type = draft.type, title = draft.title.trim(), amount = gst.total, taxableAmount = gst.taxable,
                            gstAmount = gst.gst, gstRateBp = draft.gstRateBp, gstInclusive = draft.gstInclusive,
                            date = draft.date, categoryId = draft.categoryId, subcategoryId = draft.subcategoryId,
                            paymentMethodId = draft.paymentMethodId, partyId = draft.partyId, reference = draft.reference.trim(),
                            note = draft.note.trim(), isPersonal = draft.isPersonal, createdBy = u.id, status = status,
                            createdAt = now, updatedAt = now,
                        )
                    )
                    if (draft.paidNow > 0) {
                        payDao.insert(PaymentEntity(transactionId = id, amount = draft.paidNow, date = draft.date, paymentMethodId = draft.paymentMethodId, createdBy = u.id))
                    }
                    if (status != ApprovalStatus.APPROVED) {
                        apprDao.insert(ApprovalEntity(transactionId = id, actorId = u.id, actorName = u.displayName, fromStatus = status, toStatus = status, comment = "Submitted", timestamp = now))
                    }
                    audit.log("CREATE", "transaction", id, "${draft.type} ${Money.format(gst.total)} '${draft.title.trim()}' status=$status")
                } else {
                    id = existing.id
                    val resubmit = !(u.role == Role.OWNER || existing.isPersonal ||
                        (u.id != existing.createdBy && session.has(Permission.EDIT_ANY_TRANSACTION)))
                    val newStatus = if (resubmit) ApprovalPolicy.initialStatus(u.role, existing.isPersonal) else existing.status
                    txDao.update(
                        existing.copy(
                            type = draft.type, title = draft.title.trim(), amount = gst.total, taxableAmount = gst.taxable,
                            gstAmount = gst.gst, gstRateBp = draft.gstRateBp, gstInclusive = draft.gstInclusive, date = draft.date,
                            categoryId = draft.categoryId, subcategoryId = draft.subcategoryId, paymentMethodId = draft.paymentMethodId,
                            partyId = draft.partyId, reference = draft.reference.trim(), note = draft.note.trim(),
                            status = newStatus, updatedAt = now,
                        )
                    )
                    if (newStatus != existing.status) {
                        apprDao.insert(ApprovalEntity(transactionId = id, actorId = u.id, actorName = u.displayName, fromStatus = existing.status, toStatus = newStatus, comment = "Edited and resubmitted", timestamp = now))
                    }
                    audit.log("UPDATE", "transaction", id, "amount ${Money.format(existing.amount)} -> ${Money.format(gst.total)}; status=$newStatus")
                }
                splitDao.deleteFor(id)
                if (draft.splits.isNotEmpty()) {
                    splitDao.insertAll(draft.splits.map { SplitShareEntity(transactionId = id, personName = it.personName.trim(), partyId = it.partyId, shareAmount = it.shareAmount, isSelf = it.isSelf) })
                }
                stored.forEach {
                    attDao.insert(AttachmentEntity(transactionId = id, storedName = it.storedName, originalName = it.originalName, mimeType = it.mimeType, sizeBytes = it.size, createdAt = now))
                }
                id
            }
            id
        } catch (t: Throwable) {
            stored.forEach { attachments.delete(it.storedName) }
            throw t
        }
    }

    private suspend fun requireEditable(id: Long): TransactionEntity {
        val u = session.current()
        val t = txDao.byId(id) ?: throw IllegalArgumentException("Not found")
        if (!ApprovalPolicy.canEdit(u.role, u.id, t.createdBy, t.isPersonal, t.status)) throw PermissionDeniedException(Permission.EDIT_ANY_TRANSACTION)
        return t
    }

    suspend fun softDelete(id: Long) = withContext(Dispatchers.IO) {
        val u = session.current()
        val t = txDao.byId(id) ?: return@withContext
        if (!ApprovalPolicy.canDelete(u.role, u.id, t.createdBy, t.isPersonal, t.status)) throw PermissionDeniedException(Permission.DELETE_TRANSACTION)
        txDao.setDeleted(id, true, clock.now())
        audit.log("DELETE", "transaction", id, "'${t.title}' ${Money.format(t.amount)}")
    }

    suspend fun restore(id: Long) = withContext(Dispatchers.IO) {
        val u = session.current()
        val t = txDao.byId(id) ?: return@withContext
        if (!ApprovalPolicy.canDelete(u.role, u.id, t.createdBy, t.isPersonal, t.status)) throw PermissionDeniedException(Permission.DELETE_TRANSACTION)
        txDao.setDeleted(id, false, clock.now())
        audit.log("RESTORE", "transaction", id, t.title)
    }

    /** Permanently removes a trashed transaction with its payments, splits and encrypted files. */
    suspend fun purge(id: Long) = withContext(Dispatchers.IO) {
        val u = session.current()
        val t = txDao.byId(id) ?: return@withContext
        if (!t.deleted) throw IllegalStateException("Only trashed items can be purged")
        if (!ApprovalPolicy.canDelete(u.role, u.id, t.createdBy, t.isPersonal, t.status)) throw PermissionDeniedException(Permission.DELETE_TRANSACTION)
        val files = attDao.forTx(id)
        db.withTransaction {
            payDao.deleteFor(id); splitDao.deleteFor(id)
            files.forEach { attDao.delete(it) }
            txDao.hardDelete(id)
        }
        files.forEach { attachments.delete(it.storedName) }
        audit.log("PURGE", "transaction", id, t.title)
    }

    /** Creates a copy dated today (unpaid, no attachments). */
    suspend fun duplicate(id: Long): Long {
        val t = byId(id) ?: throw IllegalArgumentException("Not found")
        val splits = splitsFor(id)
        val draft = TransactionDraft(
            type = t.type, title = t.title, amount = if (t.gstInclusive) t.amount else t.taxableAmount,
            gstRateBp = t.gstRateBp, gstInclusive = t.gstInclusive, date = clock.now(), categoryId = t.categoryId,
            subcategoryId = t.subcategoryId, paymentMethodId = t.paymentMethodId, partyId = t.partyId,
            reference = "", note = t.note, isPersonal = t.isPersonal, paidNow = 0,
            splits = splits.map { com.smartexpense.pro.domain.SplitInput(it.personName, it.partyId, it.shareAmount, it.isSelf) },
        )
        return save(draft)
    }

    suspend fun recordPayment(txId: Long, amount: Long, date: Long, methodId: Long?, note: String) = withContext(Dispatchers.IO) {
        val u = session.current()
        val t = txDao.byId(txId) ?: throw IllegalArgumentException("Not found")
        val allowed = session.has(Permission.RECORD_PAYMENTS) || (t.createdBy == u.id && ApprovalPolicy.canView(u.role, u.id, t.createdBy, t.isPersonal))
        if (!allowed) throw PermissionDeniedException(Permission.RECORD_PAYMENTS)
        val due = t.amount - payDao.paidFor(txId)
        if (amount <= 0) throw ValidationException("amount", "Amount must be greater than zero", R.string.v_amount_must_be_greater_than_zero)
        if (amount > due) throw ValidationException("amount", "Amount exceeds the due balance", R.string.v_amount_exceeds_the_due_balance)
        payDao.insert(PaymentEntity(transactionId = txId, amount = amount, date = date, paymentMethodId = methodId, note = note.trim(), createdBy = u.id))
        audit.log("PAYMENT", "transaction", txId, "${Money.format(amount)} recorded, due before ${Money.format(due)}")
    }

    suspend fun deletePayment(p: PaymentEntity) = withContext(Dispatchers.IO) {
        session.require(Permission.RECORD_PAYMENTS)
        payDao.delete(p)
        audit.log("DELETE_PAYMENT", "transaction", p.transactionId, Money.format(p.amount))
    }

    suspend fun setSplitSettled(shareId: Long, txId: Long, settled: Boolean) = withContext(Dispatchers.IO) {
        requireEditable(txId)
        splitDao.setSettled(shareId, settled)
        audit.log(if (settled) "SPLIT_SETTLED" else "SPLIT_UNSETTLED", "transaction", txId, "share $shareId")
    }

    suspend fun addAttachments(txId: Long, uris: List<Uri>) = withContext(Dispatchers.IO) {
        requireEditable(txId)
        uris.forEach { uri ->
            val s = attachments.import(uri)
            attDao.insert(AttachmentEntity(transactionId = txId, storedName = s.storedName, originalName = s.originalName, mimeType = s.mimeType, sizeBytes = s.size, createdAt = clock.now()))
            audit.log("ATTACH", "transaction", txId, s.originalName)
        }
    }

    suspend fun deleteAttachment(a: AttachmentEntity) = withContext(Dispatchers.IO) {
        requireEditable(a.transactionId)
        attDao.delete(a)
        attachments.delete(a.storedName)
        audit.log("DETACH", "transaction", a.transactionId, a.originalName)
    }

    suspend fun decide(txId: Long, decision: Decision, comment: String) = withContext(Dispatchers.IO) {
        val u = session.current()
        val t = txDao.byId(txId) ?: throw IllegalArgumentException("Not found")
        if (!ApprovalPolicy.canAct(u.role, u.id, t.createdBy, t.status)) {
            throw PermissionDeniedException(if (t.status == ApprovalStatus.PENDING_OWNER) Permission.APPROVE_AS_OWNER else Permission.APPROVE_AS_MANAGER)
        }
        if (decision == Decision.REJECT && comment.isBlank()) throw ValidationException("comment", "A reason is required to reject", R.string.v_a_reason_is_required_to_reject)
        val next = ApprovalPolicy.next(t.status, decision, u.role)
        val now = clock.now()
        db.withTransaction {
            txDao.update(t.copy(status = next, updatedAt = now))
            apprDao.insert(ApprovalEntity(transactionId = txId, actorId = u.id, actorName = u.displayName, fromStatus = t.status, toStatus = next, comment = comment.trim(), timestamp = now))
        }
        audit.log(if (decision == Decision.APPROVE) "APPROVE" else "REJECT", "transaction", txId, "${t.status} -> $next ${comment.trim()}")
    }
}
