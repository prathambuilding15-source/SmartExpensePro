package com.smartexpense.pro.data.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

private const val TX_ROW_SELECT = """
    SELECT t.*, c.name AS categoryName, c.colorArgb AS categoryColor, c.iconKey AS categoryIcon, sc.name AS subcategoryName,
        pm.name AS paymentMethodName, pm.kind AS paymentKind, p.name AS partyName, p.kind AS partyKind,
        u.displayName AS creatorName,
        COALESCE((SELECT SUM(pay.amount) FROM payments pay WHERE pay.transactionId = t.id), 0) AS paidAmount,
        (SELECT COUNT(*) FROM attachments a WHERE a.transactionId = t.id) AS attachmentCount
    FROM transactions t
    LEFT JOIN categories c ON c.id = t.categoryId
    LEFT JOIN categories sc ON sc.id = t.subcategoryId
    LEFT JOIN payment_methods pm ON pm.id = t.paymentMethodId
    LEFT JOIN parties p ON p.id = t.partyId
    LEFT JOIN users u ON u.id = t.createdBy
"""

/** Row-level security applied in SQL: personal rows only for their creator; others need viewAll. */
private const val VISIBLE = """
    (t.isPersonal = 0 OR t.createdBy = :userId) AND (:viewAll = 1 OR t.createdBy = :userId)
"""

@Dao
interface UserDao {
    @Query("SELECT * FROM users ORDER BY role, displayName")
    fun observeAll(): Flow<List<UserEntity>>

    @Query("SELECT * FROM users WHERE active = 1 ORDER BY displayName")
    fun observeActive(): Flow<List<UserEntity>>

    @Query("SELECT * FROM users WHERE id = :id")
    suspend fun byId(id: Long): UserEntity?

    @Query("SELECT * FROM users WHERE username = :username COLLATE NOCASE LIMIT 1")
    suspend fun byUsername(username: String): UserEntity?

    @Query("SELECT COUNT(*) FROM users")
    suspend fun count(): Int

    @Query("SELECT COUNT(*) FROM users WHERE role = 'OWNER' AND active = 1")
    suspend fun activeOwnerCount(): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(user: UserEntity): Long

    @Update
    suspend fun update(user: UserEntity)

    @Query("SELECT * FROM users")
    suspend fun all(): List<UserEntity>
}

@Dao
interface CategoryDao {
    @Query("SELECT * FROM categories WHERE archived = 0 ORDER BY parentId IS NOT NULL, name")
    fun observeActive(): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM categories ORDER BY name")
    fun observeAll(): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM categories WHERE id = :id")
    suspend fun byId(id: Long): CategoryEntity?

    @Query("SELECT COUNT(*) FROM transactions WHERE (categoryId = :id OR subcategoryId = :id) AND deleted = 0")
    suspend fun usageCount(id: Long): Int

    @Query("SELECT COUNT(*) FROM categories WHERE parentId = :id")
    suspend fun childCount(id: Long): Int

    @Query("UPDATE categories SET colorArgb = :color WHERE id = :id")
    suspend fun setColor(id: Long, color: Long)

    @Upsert
    suspend fun upsert(c: CategoryEntity): Long

    @Insert
    suspend fun insertAll(list: List<CategoryEntity>): List<Long>

    @Delete
    suspend fun delete(c: CategoryEntity)

    @Query("SELECT * FROM categories")
    suspend fun all(): List<CategoryEntity>
}

@Dao
interface PaymentMethodDao {
    @Query("SELECT * FROM payment_methods WHERE archived = 0 ORDER BY kind, name")
    fun observeActive(): Flow<List<PaymentMethodEntity>>

    @Query("SELECT * FROM payment_methods ORDER BY kind, name")
    fun observeAll(): Flow<List<PaymentMethodEntity>>

    @Query("SELECT * FROM payment_methods WHERE id = :id")
    suspend fun byId(id: Long): PaymentMethodEntity?

    @Query("SELECT COUNT(*) FROM transactions WHERE paymentMethodId = :id AND deleted = 0")
    suspend fun usageCount(id: Long): Int

    @Upsert
    suspend fun upsert(m: PaymentMethodEntity): Long

    @Insert
    suspend fun insertAll(list: List<PaymentMethodEntity>): List<Long>

    @Delete
    suspend fun delete(m: PaymentMethodEntity)

    @Query("SELECT * FROM payment_methods")
    suspend fun all(): List<PaymentMethodEntity>
}

@Dao
interface PartyDao {
    @Query("SELECT * FROM parties WHERE archived = 0 ORDER BY kind, name")
    fun observeActive(): Flow<List<PartyEntity>>

    @Query("SELECT * FROM parties ORDER BY kind, name")
    fun observeAll(): Flow<List<PartyEntity>>

    @Query("SELECT * FROM parties WHERE id = :id")
    suspend fun byId(id: Long): PartyEntity?

    @Query("SELECT COUNT(*) FROM transactions WHERE partyId = :id AND deleted = 0")
    suspend fun usageCount(id: Long): Int

    @Upsert
    suspend fun upsert(p: PartyEntity): Long

    @Delete
    suspend fun delete(p: PartyEntity)

    @Query("SELECT * FROM parties")
    suspend fun all(): List<PartyEntity>
}

@Dao
interface TransactionDao {
    @Query("$TX_ROW_SELECT WHERE t.deleted = 0 AND t.date BETWEEN :from AND :to AND $VISIBLE ORDER BY t.date DESC, t.id DESC")
    fun observeRows(from: Long, to: Long, userId: Long, viewAll: Boolean): Flow<List<TxRow>>

    @Query("$TX_ROW_SELECT WHERE t.deleted = 0 AND t.date BETWEEN :from AND :to AND $VISIBLE ORDER BY t.date DESC, t.id DESC")
    suspend fun rows(from: Long, to: Long, userId: Long, viewAll: Boolean): List<TxRow>

    @Query("$TX_ROW_SELECT WHERE t.deleted = 0 AND $VISIBLE ORDER BY t.date DESC, t.id DESC LIMIT :limit")
    fun observeRecent(userId: Long, viewAll: Boolean, limit: Int): Flow<List<TxRow>>

    @Query("$TX_ROW_SELECT WHERE t.deleted = 1 AND $VISIBLE ORDER BY t.updatedAt DESC")
    fun observeDeleted(userId: Long, viewAll: Boolean): Flow<List<TxRow>>

    @Query("$TX_ROW_SELECT WHERE t.id = :id")
    fun observeRow(id: Long): Flow<TxRow?>

    @Query("$TX_ROW_SELECT WHERE t.deleted = 0 AND t.status IN (:statuses) AND t.isPersonal = 0 ORDER BY t.date DESC")
    fun observeByStatus(statuses: List<String>): Flow<List<TxRow>>

    /** Outstanding (unpaid or partially paid) approved rows, all time. */
    @Query("$TX_ROW_SELECT WHERE t.deleted = 0 AND t.status = 'APPROVED' AND $VISIBLE AND t.amount > COALESCE((SELECT SUM(pay.amount) FROM payments pay WHERE pay.transactionId = t.id), 0) ORDER BY t.date")
    fun observeOutstanding(userId: Long, viewAll: Boolean): Flow<List<TxRow>>

    @Query("SELECT * FROM transactions WHERE id = :id")
    suspend fun byId(id: Long): TransactionEntity?

    /** SQL aggregate used by the dashboard; personal rows excluded (business totals). */
    @Query(
        """SELECT COALESCE(SUM(t.amount), 0) FROM transactions t
           WHERE t.deleted = 0 AND t.status = 'APPROVED' AND t.isPersonal = 0 AND t.type = :type
           AND t.date BETWEEN :from AND :to AND (:viewAll = 1 OR t.createdBy = :userId)"""
    )
    suspend fun sumBusiness(type: String, from: Long, to: Long, userId: Long, viewAll: Boolean): Long

    @Query(
        """SELECT t.categoryId AS categoryId, c.name AS name, SUM(t.amount) AS total FROM transactions t
           LEFT JOIN categories c ON c.id = t.categoryId
           WHERE t.deleted = 0 AND t.status = 'APPROVED' AND t.isPersonal = 0 AND t.type = :type
           AND t.date BETWEEN :from AND :to AND (:viewAll = 1 OR t.createdBy = :userId)
           GROUP BY t.categoryId ORDER BY total DESC"""
    )
    suspend fun sumByCategory(type: String, from: Long, to: Long, userId: Long, viewAll: Boolean): List<CategorySum>

    @Query("SELECT COUNT(*) FROM transactions WHERE deleted = 0 AND isPersonal = 0 AND status IN (:statuses)")
    fun observePendingCount(statuses: List<String>): Flow<Int>

    @Insert
    suspend fun insert(t: TransactionEntity): Long

    @Update
    suspend fun update(t: TransactionEntity)

    @Query("UPDATE transactions SET deleted = :deleted, updatedAt = :now WHERE id = :id")
    suspend fun setDeleted(id: Long, deleted: Boolean, now: Long)

    @Query("DELETE FROM transactions WHERE id = :id")
    suspend fun hardDelete(id: Long)

    @Query("SELECT * FROM transactions")
    suspend fun all(): List<TransactionEntity>
}

@Dao
interface PaymentDao {
    @Query("SELECT * FROM payments WHERE transactionId = :txId ORDER BY date")
    fun observeFor(txId: Long): Flow<List<PaymentEntity>>

    @Query("SELECT COALESCE(SUM(amount), 0) FROM payments WHERE transactionId = :txId")
    suspend fun paidFor(txId: Long): Long

    @Query(
        """SELECT pay.*, t.type AS txType, t.isPersonal AS isPersonal, pm.name AS methodName, pm.kind AS methodKind FROM payments pay
           JOIN transactions t ON t.id = pay.transactionId
           LEFT JOIN payment_methods pm ON pm.id = pay.paymentMethodId
           WHERE t.deleted = 0 AND t.status = 'APPROVED' AND pay.date BETWEEN :from AND :to
           AND (t.isPersonal = 0 OR t.createdBy = :userId) AND (:viewAll = 1 OR t.createdBy = :userId)
           ORDER BY pay.date"""
    )
    suspend fun rows(from: Long, to: Long, userId: Long, viewAll: Boolean): List<PaymentRow>

    @Insert
    suspend fun insert(p: PaymentEntity): Long

    @Delete
    suspend fun delete(p: PaymentEntity)

    @Query("DELETE FROM payments WHERE transactionId = :txId")
    suspend fun deleteFor(txId: Long)

    @Query("SELECT * FROM payments")
    suspend fun all(): List<PaymentEntity>
}

@Dao
interface RecurringDao {
    @Query("SELECT * FROM recurring_rules WHERE (isPersonal = 0 OR createdBy = :userId) ORDER BY active DESC, nextDueDate")
    fun observeVisible(userId: Long): Flow<List<RecurringRuleEntity>>

    @Query("SELECT * FROM recurring_rules WHERE active = 1 AND nextDueDate <= :until")
    suspend fun due(until: Long): List<RecurringRuleEntity>

    @Query("SELECT * FROM recurring_rules WHERE id = :id")
    suspend fun byId(id: Long): RecurringRuleEntity?

    @Upsert
    suspend fun upsert(r: RecurringRuleEntity): Long

    @Delete
    suspend fun delete(r: RecurringRuleEntity)

    @Query("SELECT * FROM recurring_rules")
    suspend fun all(): List<RecurringRuleEntity>
}

@Dao
interface SplitDao {
    @Query("SELECT * FROM split_shares WHERE transactionId = :txId ORDER BY isSelf DESC, personName")
    fun observeFor(txId: Long): Flow<List<SplitShareEntity>>

    @Query("SELECT * FROM split_shares WHERE transactionId = :txId")
    suspend fun forTx(txId: Long): List<SplitShareEntity>

    /** Money others owe us from split expenses (unsettled, non-self shares). */
    @Query(
        """SELECT COALESCE(SUM(s.shareAmount), 0) FROM split_shares s JOIN transactions t ON t.id = s.transactionId
           WHERE s.settled = 0 AND s.isSelf = 0 AND t.deleted = 0 AND t.status = 'APPROVED'
           AND (t.isPersonal = 0 OR t.createdBy = :userId) AND (:viewAll = 1 OR t.createdBy = :userId)"""
    )
    fun observeReceivable(userId: Long, viewAll: Boolean): Flow<Long>

    @Insert
    suspend fun insertAll(list: List<SplitShareEntity>)

    @Query("DELETE FROM split_shares WHERE transactionId = :txId")
    suspend fun deleteFor(txId: Long)

    @Query("UPDATE split_shares SET settled = :settled WHERE id = :id")
    suspend fun setSettled(id: Long, settled: Boolean)

    @Query("SELECT * FROM split_shares")
    suspend fun all(): List<SplitShareEntity>
}

@Dao
interface AttachmentDao {
    @Query("SELECT * FROM attachments WHERE transactionId = :txId ORDER BY createdAt")
    fun observeFor(txId: Long): Flow<List<AttachmentEntity>>

    @Query("SELECT * FROM attachments WHERE transactionId = :txId")
    suspend fun forTx(txId: Long): List<AttachmentEntity>

    @Insert
    suspend fun insert(a: AttachmentEntity): Long

    @Delete
    suspend fun delete(a: AttachmentEntity)

    @Query("SELECT * FROM attachments")
    suspend fun all(): List<AttachmentEntity>
}

@Dao
interface ApprovalDao {
    @Query("SELECT * FROM approvals WHERE transactionId = :txId ORDER BY timestamp")
    fun observeFor(txId: Long): Flow<List<ApprovalEntity>>

    @Insert
    suspend fun insert(a: ApprovalEntity): Long

    @Query("SELECT * FROM approvals")
    suspend fun all(): List<ApprovalEntity>
}

@Dao
interface AuditDao {
    @Query("SELECT * FROM audit_logs ORDER BY timestamp DESC LIMIT :limit")
    fun observeLatest(limit: Int): Flow<List<AuditLogEntity>>

    @Insert
    suspend fun insert(a: AuditLogEntity): Long

    @Query("SELECT * FROM audit_logs")
    suspend fun all(): List<AuditLogEntity>
}

@Dao
interface BudgetDao {
    @Query("SELECT * FROM budgets ORDER BY categoryId IS NOT NULL, categoryId")
    fun observeAll(): Flow<List<BudgetEntity>>

    @Upsert
    suspend fun upsert(b: BudgetEntity): Long

    @Delete
    suspend fun delete(b: BudgetEntity)

    @Query("SELECT * FROM budgets")
    suspend fun all(): List<BudgetEntity>
}

@Dao
abstract class MaintenanceDao {
    @Query("DELETE FROM users") abstract suspend fun wipeUsers()
    @Query("DELETE FROM categories") abstract suspend fun wipeCategories()
    @Query("DELETE FROM payment_methods") abstract suspend fun wipeMethods()
    @Query("DELETE FROM parties") abstract suspend fun wipeParties()
    @Query("DELETE FROM transactions") abstract suspend fun wipeTransactions()
    @Query("DELETE FROM payments") abstract suspend fun wipePayments()
    @Query("DELETE FROM recurring_rules") abstract suspend fun wipeRecurring()
    @Query("DELETE FROM split_shares") abstract suspend fun wipeSplits()
    @Query("DELETE FROM attachments") abstract suspend fun wipeAttachments()
    @Query("DELETE FROM approvals") abstract suspend fun wipeApprovals()
    @Query("DELETE FROM audit_logs") abstract suspend fun wipeAudit()
    @Query("DELETE FROM budgets") abstract suspend fun wipeBudgets()

    /** Call only inside a transaction (BackupManager.restore). */
    open suspend fun wipeAll() {
        wipePayments(); wipeSplits(); wipeAttachments(); wipeApprovals(); wipeTransactions()
        wipeRecurring(); wipeBudgets(); wipeCategories(); wipeMethods(); wipeParties(); wipeAudit(); wipeUsers()
    }
}
