package com.smartexpense.pro

import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.smartexpense.pro.data.db.ALL_MIGRATIONS
import com.smartexpense.pro.data.db.AppDatabase
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Builds a genuine v1 database from the exported v2 schema minus the tables/indices that
 * MIGRATION_1_2 adds, then lets Room migrate and validate it. Room throws if the migrated
 * schema differs from the entities in any column, type, nullability or index.
 */
@RunWith(AndroidJUnit4::class)
class MigrationTest {
    private val ctx = InstrumentationRegistry.getInstrumentation().targetContext
    private val dbName = "migration-test.db"

    @Test
    fun migrate1To3KeepsDataAndMatchesSchema() {
        ctx.deleteDatabase(dbName)
        val schemaJson = InstrumentationRegistry.getInstrumentation().context.assets
            .open("com.smartexpense.pro.data.db.AppDatabase/${AppDatabase.VERSION}.json").bufferedReader().readText()
        val entities = JSONObject(schemaJson).getJSONObject("database").getJSONArray("entities")

        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(ctx).name(dbName).callback(object : SupportSQLiteOpenHelper.Callback(1) {
                override fun onCreate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                    for (i in 0 until entities.length()) {
                        val e = entities.getJSONObject(i)
                        val table = e.getString("tableName")
                        if (table == "budgets") continue // added in v2
                        db.execSQL(e.getString("createSql").replace("\${TABLE_NAME}", table))
                        val idx = e.optJSONArray("indices") ?: continue
                        for (j in 0 until idx.length()) {
                            val ix = idx.getJSONObject(j)
                            if (ix.getString("name") in com.smartexpense.pro.data.db.V3_INDEX_NAMES) continue // added in v3
                            db.execSQL(ix.getString("createSql").replace("\${TABLE_NAME}", table))
                        }
                    }
                    db.execSQL("INSERT INTO users (displayName, username, role, pinHash, pinSalt, active, failedAttempts, lockedUntil, createdAt) VALUES ('Asha','asha','OWNER','h','s',1,0,0,0)")
                    db.execSQL("INSERT INTO transactions (type,title,amount,taxableAmount,gstAmount,gstRateBp,gstInclusive,date,isPersonal,createdBy,status,deleted,createdAt,updatedAt,reference,note) VALUES ('EXPENSE','Rent',100000,100000,0,0,1,1,0,1,'APPROVED',0,0,0,'','')")
                }
                override fun onUpgrade(db: androidx.sqlite.db.SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {}
            }).build()
        )
        helper.writableDatabase.close()

        val db = Room.databaseBuilder(ctx, AppDatabase::class.java, dbName).addMigrations(*ALL_MIGRATIONS).build()
        runBlocking {
            assertEquals(1, db.userDao().count())
            assertEquals(100_000L, db.transactionDao().all().single().amount)
            assertEquals(0, db.budgetDao().all().size) // new table exists and is usable
        }
        db.close()
        ctx.deleteDatabase(dbName)
    }
}
