package com.smartexpense.pro.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.smartexpense.pro.domain.ApprovalStatus
import com.smartexpense.pro.domain.Frequency
import com.smartexpense.pro.domain.PartyKind
import com.smartexpense.pro.domain.PaymentKind
import com.smartexpense.pro.domain.Role
import com.smartexpense.pro.domain.TxType
import kotlinx.serialization.Serializable

@Serializable
@Entity(tableName = "users", indices = [Index(value = ["username"], unique = true)])
data class UserEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val displayName: String,
    val username: String,
    val role: Role,
    val pinHash: String,
    val pinSalt: String,
    val active: Boolean = true,
    val failedAttempts: Int = 0,
    val lockedUntil: Long = 0,
    val createdAt: Long = System.currentTimeMillis(),
)

@Serializable
@Entity(tableName = "categories", indices = [Index("parentId")])
data class CategoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    /** null for a top-level category; otherwise this row is a subcategory. */
    val parentId: Long? = null,
    val type: TxType = TxType.EXPENSE,
    val colorArgb: Long = 0xFF0B5D4B,
    val iconKey: String = "category",
    val archived: Boolean = false,
)

@Serializable
@Entity(tableName = "payment_methods")
data class PaymentMethodEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val kind: PaymentKind,
    /** Bank account / UPI ID / last 4 digits etc. */
    val details: String = "",
    val openingBalance: Long = 0,
    val archived: Boolean = false,
)

@Serializable
@Entity(tableName = "parties", indices = [Index("kind")])
data class PartyEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val kind: PartyKind,
    val phone: String = "",
    val gstin: String = "",
    val notes: String = "",
    val archived: Boolean = false,
)

@Serializable
@Entity(
    tableName = "transactions",
    indices = [
        Index("date"), Index("categoryId"), Index("partyId"), Index("createdBy"), Index("status"),
        // v3: faster lists/reports (deleted + date range), payment-mode and sub-category filters
        Index(value = ["deleted", "date"]), Index("paymentMethodId"), Index("subcategoryId"),
    ],
)
data class TransactionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: TxType,
    val title: String,
    /** Gross amount including GST, in paise. */
    val amount: Long,
    val taxableAmount: Long,
    val gstAmount: Long = 0,
    /** Basis points: 1800 = 18%. */
    val gstRateBp: Int = 0,
    val gstInclusive: Boolean = true,
    val date: Long,
    val categoryId: Long? = null,
    val subcategoryId: Long? = null,
    val paymentMethodId: Long? = null,
    val partyId: Long? = null,
    val reference: String = "",
    val note: String = "",
    val isPersonal: Boolean = false,
    val createdBy: Long,
    val status: ApprovalStatus = ApprovalStatus.APPROVED,
    val recurringRuleId: Long? = null,
    val deleted: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
)

/** Money actually paid (expense) or received (income) against a transaction. Supports partial payments. */
@Serializable
@Entity(tableName = "payments", indices = [Index("transactionId"), Index("date"), Index("paymentMethodId")])
data class PaymentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val transactionId: Long,
    val amount: Long,
    val date: Long,
    val paymentMethodId: Long? = null,
    val note: String = "",
    val createdBy: Long,
)

@Serializable
@Entity(tableName = "recurring_rules")
data class RecurringRuleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val type: TxType,
    val amount: Long,
    val gstRateBp: Int = 0,
    val categoryId: Long? = null,
    val subcategoryId: Long? = null,
    val paymentMethodId: Long? = null,
    val partyId: Long? = null,
    val note: String = "",
    val frequency: Frequency,
    val interval: Int = 1,
    val startDate: Long,
    val endDate: Long? = null,
    val nextDueDate: Long,
    val autoMarkPaid: Boolean = false,
    val isPersonal: Boolean = false,
    val active: Boolean = true,
    val createdBy: Long,
)

@Serializable
@Entity(tableName = "split_shares", indices = [Index("transactionId")])
data class SplitShareEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val transactionId: Long,
    val personName: String,
    val partyId: Long? = null,
    val shareAmount: Long,
    /** true for the current business/user's own share */
    val isSelf: Boolean = false,
    val settled: Boolean = false,
)

@Serializable
@Entity(tableName = "attachments", indices = [Index("transactionId")])
data class AttachmentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val transactionId: Long,
    /** Name of the AES-GCM encrypted file inside app-private storage. */
    val storedName: String,
    val originalName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val createdAt: Long = System.currentTimeMillis(),
)

@Serializable
@Entity(tableName = "approvals", indices = [Index("transactionId")])
data class ApprovalEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val transactionId: Long,
    val actorId: Long,
    val actorName: String,
    val fromStatus: ApprovalStatus,
    val toStatus: ApprovalStatus,
    val comment: String = "",
    val timestamp: Long = System.currentTimeMillis(),
)

@Serializable
@Entity(tableName = "audit_logs", indices = [Index("timestamp")])
data class AuditLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val userId: Long?,
    val userName: String,
    val action: String,
    val entityType: String,
    val entityId: Long? = null,
    val details: String = "",
    val timestamp: Long = System.currentTimeMillis(),
)

/** Added in schema version 2 (see MIGRATION_1_2). categoryId null = overall monthly budget. */
@Serializable
@Entity(tableName = "budgets", indices = [Index("categoryId")])
data class BudgetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val categoryId: Long? = null,
    val monthlyLimit: Long,
    val createdAt: Long = System.currentTimeMillis(),
)
