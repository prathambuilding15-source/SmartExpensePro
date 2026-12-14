package com.smartexpense.pro

import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.smartexpense.pro.backup.BackupManager
import com.smartexpense.pro.backup.DriveBackupService
import com.smartexpense.pro.data.prefs.SettingsStore
import com.smartexpense.pro.data.security.WrongPasswordException
import com.smartexpense.pro.domain.Role
import com.smartexpense.pro.domain.TransactionDraft
import com.smartexpense.pro.domain.TxType
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** Connect a backup destination, back up, simulate a new phone (everything wiped) and restore. */
@RunWith(AndroidJUnit4::class)
class DriveBackupTest {
    private val env = TestEnv()
    @After fun tearDown() = env.close()

    @Test fun backupToDriveAndRestoreOnNewPhone() = runBlocking {
        env.loginAs(Role.OWNER)
        val cat = env.db.categoryDao().all().first { it.type == TxType.EXPENSE }.id
        env.tx.save(TransactionDraft(title = "Rent", amount = 2_000_000, categoryId = cat, date = System.currentTimeMillis(), paidNow = 2_000_000))
        // An old-version default colour on the category (as in a backup from an older app)
        env.db.categoryDao().setColor(cat, 0xFF1D4ED8)
        env.tx.save(TransactionDraft(title = "Fuel", amount = 150_000, categoryId = cat, date = System.currentTimeMillis(), paidNow = 0))
        val backup = BackupManager(env.ctx, env.db, env.session, env.audit, env.store, SettingsStore(env.ctx))
        val drive = DriveBackupService(env.ctx, backup, env.keys, env.clock)
        val file = File(env.ctx.cacheDir, "drive_test.sepbak").apply { delete() }
        val uri = Uri.fromFile(file)

        // Step 1: folder picked (kept even if the app locks); Step 2: password -> first backup
        drive.setPendingLocation(uri)
        assertTrue(drive.status.value.pendingName != null && !drive.status.value.connected)
        drive.finishConnect("secret-pass-1".toCharArray()).getOrThrow()
        assertEquals(null, drive.status.value.pendingName)
        assertTrue("backup file written", file.length() > 100)
        assertTrue(drive.status.value.connected && drive.status.value.lastOk)
        drive.backupNow().getOrThrow() // automatic backups reuse the stored password

        // "New phone": no users or data at all
        env.session.end()
        env.db.maintenanceDao().wipeAll()
        assertEquals(0, env.db.userDao().count())

        try { backup.restoreFirstRun(uri, "wrong-password".toCharArray()); fail("wrong password must fail") } catch (e: WrongPasswordException) { }
        val info = backup.restoreFirstRun(uri, "secret-pass-1".toCharArray())
        assertEquals(Role.entries.size, info.users)
        assertEquals(2, env.db.transactionDao().all().size)
        assertEquals(Role.entries.size, env.db.userDao().count())

        // Restored old default colour is switched to the new category palette at the next check
        env.masters.applyCategoryPaletteOnce()
        val restoredColor = env.db.categoryDao().all().first { it.id == cat }.colorArgb
        assertTrue("old colour replaced: ${java.lang.Long.toHexString(restoredColor)}", restoredColor in com.smartexpense.pro.data.repo.CATEGORY_COLORS)

        // Once accounts exist, setup-screen restore is refused (cannot overwrite data without signing in)
        try { backup.restoreFirstRun(uri, "secret-pass-1".toCharArray()); fail("must refuse") } catch (e: SecurityException) { }
        drive.disconnect()
        assertTrue(!drive.status.value.connected)
    }
}
