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
        const val VERSION = 2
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

val ALL_MIGRATIONS: Array<Migration> = arrayOf(MIGRATION_1_2)
