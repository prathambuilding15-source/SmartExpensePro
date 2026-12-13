package com.smartexpense.pro.data.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        UserEntity::class, CategoryEntity::class, PaymentMethodEntity::class, PartyEntity::class,
        TransactionEntity::class, PaymentEntity::class, RecurringRuleEntity::class, SplitShareEntity::class,
        AttachmentEntity::class, ApprovalEntity::class, AuditLogEntity::class, BudgetEntity::class,
    ],
    version = AppDatabase.VERSION,
    exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun userDao(): UserDao
    abstract fun categoryDao(): CategoryDao
    abstract fun paymentMethodDao(): PaymentMethodDao
    abstract fun partyDao(): PartyDao
    abstract fun transactionDao(): TransactionDao
    abstract fun paymentDao(): PaymentDao
    abstract fun recurringDao(): RecurringDao
    abstract fun splitDao(): SplitDao
    abstract fun attachmentDao(): AttachmentDao
    abstract fun approvalDao(): ApprovalDao
    abstract fun auditDao(): AuditDao
    abstract fun budgetDao(): BudgetDao
    abstract fun maintenanceDao(): MaintenanceDao

    companion object {
        const val VERSION = 3
        const val NAME = "smart_expense_pro.db"
    }
}

/**
 * v1 -> v2: adds monthly budgets. The SQL matches what Room generates for [BudgetEntity]
 * (verified by MigrationTest against the exported schemas/2.json).
 */
val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `budgets` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`categoryId` INTEGER, `monthlyLimit` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL)"
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_budgets_categoryId` ON `budgets` (`categoryId`)")
    }
}

/** v2 -> v3: indexes only (no data change) for faster transaction lists, filters and reports. */
val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        V3_INDEXES.forEach(db::execSQL)
    }
}

/** Exactly what Room generates for the indexes added in v3 (checked by MigrationTest). */
val V3_INDEXES = listOf(
    "CREATE INDEX IF NOT EXISTS `index_transactions_deleted_date` ON `transactions` (`deleted`, `date`)",
    "CREATE INDEX IF NOT EXISTS `index_transactions_paymentMethodId` ON `transactions` (`paymentMethodId`)",
    "CREATE INDEX IF NOT EXISTS `index_transactions_subcategoryId` ON `transactions` (`subcategoryId`)",
    "CREATE INDEX IF NOT EXISTS `index_payments_paymentMethodId` ON `payments` (`paymentMethodId`)",
)
val V3_INDEX_NAMES = setOf("index_transactions_deleted_date", "index_transactions_paymentMethodId", "index_transactions_subcategoryId", "index_payments_paymentMethodId")

val ALL_MIGRATIONS: Array<Migration> = arrayOf(MIGRATION_1_2, MIGRATION_2_3)
