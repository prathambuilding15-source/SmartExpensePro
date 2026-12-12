package com.smartexpense.pro.data.repo

import com.smartexpense.pro.core.DateRange
import com.smartexpense.pro.data.db.AppDatabase
import com.smartexpense.pro.data.db.PaymentRow
import com.smartexpense.pro.data.db.TxRow
import com.smartexpense.pro.domain.ApprovalStatus
import com.smartexpense.pro.domain.PartyKind
import com.smartexpense.pro.domain.PaymentKind
import com.smartexpense.pro.domain.PaymentRecord
import com.smartexpense.pro.domain.Permission
import com.smartexpense.pro.domain.TxRecord
import com.smartexpense.pro.domain.TxType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

fun TxRow.toRecord() = TxRecord(
    id = tx.id, type = tx.type, title = tx.title, amount = tx.amount, taxableAmount = tx.taxableAmount,
    gstAmount = tx.gstAmount, gstRateBp = tx.gstRateBp, date = tx.date, categoryId = tx.categoryId,
    categoryName = categoryName, subcategoryName = subcategoryName, paymentMethodId = tx.paymentMethodId,
    paymentMethodName = paymentMethodName, paymentKind = paymentKind?.let { k -> PaymentKind.entries.firstOrNull { it.name == k } },
    partyId = tx.partyId, partyName = partyName, partyKind = partyKind?.let { k -> PartyKind.entries.firstOrNull { it.name == k } },
    paidAmount = paidAmount, status = tx.status, isPersonal = tx.isPersonal, createdBy = tx.createdBy, creatorName = creatorName,
)

fun PaymentRow.toRecord() = PaymentRecord(
    amount = payment.amount, date = payment.date, txType = TxType.valueOf(txType), methodId = payment.paymentMethodId,
    methodName = methodName, methodKind = methodKind?.let { k -> PaymentKind.entries.firstOrNull { it.name == k } },
    isPersonal = isPersonal,
)

/** Loads real Room data for reports; all calculations happen in ReportEngine. */
@Singleton
class ReportRepository @Inject constructor(
    private val db: AppDatabase,
    private val session: SessionManager,
) {
    /** All visible rows (any status) in range. Engine functions filter to APPROVED themselves. */
    suspend fun records(range: DateRange): List<TxRecord> = withContext(Dispatchers.IO) {
        val u = session.require(Permission.VIEW_DASHBOARD)
        db.transactionDao().rows(range.start, range.end, u.id, session.viewAll).map { it.toRecord() }
    }

    suspend fun reportRecords(range: DateRange): List<TxRecord> = withContext(Dispatchers.IO) {
        session.require(Permission.VIEW_REPORTS)
        records(range)
    }

    suspend fun payments(range: DateRange): List<PaymentRecord> = withContext(Dispatchers.IO) {
        val u = session.current()
        db.paymentDao().rows(range.start, range.end, u.id, session.viewAll).map { it.toRecord() }
    }

    suspend fun paymentMethods() = withContext(Dispatchers.IO) { db.paymentMethodDao().all() }

    /** SQL-side aggregate (business, approved). Used by the dashboard and cross-checked in tests. */
    suspend fun sqlTotal(type: TxType, range: DateRange): Long = withContext(Dispatchers.IO) {
        val u = session.current()
        db.transactionDao().sumBusiness(type.name, range.start, range.end, u.id, session.viewAll)
    }

    suspend fun sqlByCategory(type: TxType, range: DateRange) = withContext(Dispatchers.IO) {
        val u = session.current()
        db.transactionDao().sumByCategory(type.name, range.start, range.end, u.id, session.viewAll)
    }

    companion object {
        val COUNTED = setOf(ApprovalStatus.APPROVED)
    }
}
