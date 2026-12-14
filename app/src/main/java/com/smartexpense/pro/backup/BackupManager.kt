package com.smartexpense.pro.backup

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import com.smartexpense.pro.data.db.AppDatabase
import com.smartexpense.pro.data.db.ApprovalEntity
import com.smartexpense.pro.data.db.AttachmentEntity
import com.smartexpense.pro.data.db.AuditLogEntity
import com.smartexpense.pro.data.db.BudgetEntity
import com.smartexpense.pro.data.db.CategoryEntity
import com.smartexpense.pro.data.db.PartyEntity
import com.smartexpense.pro.data.db.PaymentEntity
import com.smartexpense.pro.data.db.PaymentMethodEntity
import com.smartexpense.pro.data.db.RecurringRuleEntity
import com.smartexpense.pro.data.db.SplitShareEntity
import com.smartexpense.pro.data.db.TransactionEntity
import com.smartexpense.pro.data.db.UserEntity
import com.smartexpense.pro.data.prefs.SettingsStore
import com.smartexpense.pro.data.repo.AuditLogger
import com.smartexpense.pro.data.repo.SessionManager
import com.smartexpense.pro.data.security.AttachmentStore
import com.smartexpense.pro.data.security.CryptoBox
import com.smartexpense.pro.data.security.InvalidBackupException
import com.smartexpense.pro.domain.Permission
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
data class BackupPayload(
    val formatVersion: Int = FORMAT_VERSION,
    val schemaVersion: Int,
    val createdAt: Long,
    val businessName: String,
    val users: List<UserEntity>,
    val categories: List<CategoryEntity>,
    val paymentMethods: List<PaymentMethodEntity>,
    val parties: List<PartyEntity>,
    val transactions: List<TransactionEntity>,
    val payments: List<PaymentEntity>,
    val recurring: List<RecurringRuleEntity>,
    val splits: List<SplitShareEntity>,
    val attachments: List<AttachmentEntity>,
    val approvals: List<ApprovalEntity>,
    val audit: List<AuditLogEntity>,
    val budgets: List<BudgetEntity>,
) {
    companion object { const val FORMAT_VERSION = 1 }
}

data class BackupInfo(val transactions: Int, val attachments: Int, val users: Int, val createdAt: Long)

/** Pure packing logic (zip + JSON), separated for JVM unit tests. */
object BackupCodec {
    val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private const val DATA = "data.json"
    private const val ATT_DIR = "attachments/"

    fun pack(payload: BackupPayload, files: Map<String, ByteArray>): ByteArray {
        val bos = ByteArrayOutputStream()
        ZipOutputStream(bos).use { zip ->
            zip.putNextEntry(ZipEntry(DATA))
            zip.write(json.encodeToString(BackupPayload.serializer(), payload).toByteArray(Charsets.UTF_8))
            zip.closeEntry()
            files.forEach { (name, bytes) ->
                zip.putNextEntry(ZipEntry(ATT_DIR + name))
                zip.write(bytes)
                zip.closeEntry()
            }
        }
        return bos.toByteArray()
    }

    fun unpack(zipBytes: ByteArray): Pair<BackupPayload, Map<String, ByteArray>> {
        var payload: BackupPayload? = null
        val files = mutableMapOf<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(zipBytes)).use { zin ->
            while (true) {
                val e = zin.nextEntry ?: break
                val name = e.name
                if (name.contains("..")) throw InvalidBackupException("Unsafe entry in backup") // zip-slip guard
                when {
                    name == DATA -> payload = json.decodeFromString(BackupPayload.serializer(), zin.readBytes().toString(Charsets.UTF_8))
                    name.startsWith(ATT_DIR) -> files[name.removePrefix(ATT_DIR)] = zin.readBytes()
                }
                zin.closeEntry()
            }
        }
        val p = payload ?: throw InvalidBackupException("Backup has no data")
        if (p.formatVersion > BackupPayload.FORMAT_VERSION) throw InvalidBackupException("Backup was made by a newer app version")
        if (p.users.none { it.role == com.smartexpense.pro.domain.Role.OWNER && it.active }) throw InvalidBackupException("Backup has no active owner")
        return p to files
    }
}

@Singleton
class BackupManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val db: AppDatabase,
    private val session: SessionManager,
    private val audit: AuditLogger,
    private val attachments: AttachmentStore,
    private val settings: SettingsStore,
) {
    suspend fun createBackup(target: Uri, password: CharArray): BackupInfo = withContext(Dispatchers.IO) {
        session.require(Permission.BACKUP_RESTORE)
        writeBackup(target, password)
    }

    /**
     * Writes a full encrypted backup to [target] (a file the user chose, e.g. on Google Drive).
     * Used by the automatic Drive backup, which runs whoever is signed in: it only ever writes the
     * encrypted file to the destination the Owner/Admin connected.
     */
    suspend fun writeBackup(target: Uri, password: CharArray): BackupInfo = withContext(Dispatchers.IO) {
        require(password.size >= 8) { "Password must be at least 8 characters" }
        val atts = db.attachmentDao().all()
        val payload = BackupPayload(
            schemaVersion = AppDatabase.VERSION, createdAt = System.currentTimeMillis(),
            businessName = settings.businessName.first(),
            users = db.userDao().all(), categories = db.categoryDao().all(), paymentMethods = db.paymentMethodDao().all(),
            parties = db.partyDao().all(), transactions = db.transactionDao().all(), payments = db.paymentDao().all(),
            recurring = db.recurringDao().all(), splits = db.splitDao().all(), attachments = atts,
            approvals = db.approvalDao().all(), audit = db.auditDao().all(), budgets = db.budgetDao().all(),
        )
        val files = atts.associate { a ->
            a.storedName to runCatching { attachments.read(a.storedName) }.getOrDefault(ByteArray(0))
        }
        val encrypted = CryptoBox.encrypt(BackupCodec.pack(payload, files), password)
        writeReplacing(target, encrypted)
        audit.log("BACKUP", "database", null, "${payload.transactions.size} transactions, ${atts.size} attachments")
        BackupInfo(payload.transactions.size, atts.size, payload.users.size, payload.createdAt)
    }

    /**
     * Replaces the file's content. "wt" (write + truncate) is preferred; some cloud providers, Google
     * Drive among them on certain versions, accept only "w" (which replaces the whole file for them).
     */
    private fun writeReplacing(target: Uri, bytes: ByteArray) {
        val cr = context.contentResolver
        var lastError: Exception? = null
        for (mode in arrayOf("wt", "w")) {
            try {
                val out = cr.openOutputStream(target, mode) ?: continue
                out.use { it.write(bytes); it.flush() }
                return
            } catch (e: SecurityException) {
                throw e
            } catch (e: Exception) {
                lastError = e
            }
        }
        throw IllegalStateException("Cannot write the backup file. Check that the Google Drive app is signed in, then try again.", lastError)
    }

    /** Reads and decrypts a backup without changing anything (preview before restore). */
    suspend fun inspect(source: Uri, password: CharArray): BackupInfo = withContext(Dispatchers.IO) {
        session.require(Permission.BACKUP_RESTORE)
        val (p, files) = BackupCodec.unpack(CryptoBox.decrypt(readAll(source), password))
        BackupInfo(p.transactions.size, files.size, p.users.size, p.createdAt)
    }

    /**
     * Replaces ALL local data with the backup. Attachments are re-encrypted with this device's key.
     * Runs inside one DB transaction; on failure nothing in the database changes.
     */
    suspend fun restore(source: Uri, password: CharArray): BackupInfo = withContext(Dispatchers.IO) {
        session.require(Permission.BACKUP_RESTORE)
        doRestore(source, password)
    }

    /**
     * Restore on a brand-new install (setup screen). Allowed only while the app holds no users at
     * all, so it can never overwrite existing data without an Owner/Admin signed in.
     */
    suspend fun restoreFirstRun(source: Uri, password: CharArray): BackupInfo = withContext(Dispatchers.IO) {
        if (db.userDao().count() > 0) throw SecurityException("Restore on setup is only allowed before any account exists")
        doRestore(source, password)
    }

    private suspend fun doRestore(source: Uri, password: CharArray): BackupInfo {
        val (p, files) = BackupCodec.unpack(CryptoBox.decrypt(readAll(source), password))
        // Write new encrypted attachment files first, keyed by their backup name
        val renamed = files.mapValues { (_, bytes) -> attachments.writeEncrypted(bytes) }
        try {
            db.withTransaction {
                db.maintenanceDao().wipeAll()
                p.users.forEach { db.userDao().insert(it) }
                db.categoryDao().insertAll(p.categories)
                db.paymentMethodDao().insertAll(p.paymentMethods)
                p.parties.forEach { db.partyDao().upsert(it) }
                p.transactions.forEach { db.transactionDao().insert(it) }
                p.payments.forEach { db.paymentDao().insert(it) }
                p.recurring.forEach { db.recurringDao().upsert(it) }
                db.splitDao().insertAll(p.splits)
                p.attachments.forEach { a -> renamed[a.storedName]?.let { db.attachmentDao().insert(a.copy(storedName = it)) } }
                p.approvals.forEach { db.approvalDao().insert(it) }
                p.audit.forEach { db.auditDao().insert(it) }
                p.budgets.forEach { db.budgetDao().upsert(it) }
            }
        } catch (t: Throwable) {
            renamed.values.forEach { attachments.delete(it) }
            throw t
        }
        // Remove encrypted files that no longer belong to any attachment row
        val keep = renamed.values.toSet()
        java.io.File(context.filesDir, "attachments").listFiles()?.forEach { if (it.name !in keep) it.delete() }
        if (p.businessName.isNotBlank()) settings.setBusinessName(p.businessName)
        audit.log("RESTORE", "database", null, "Restored backup from ${p.createdAt}")
        // Restored data may carry old default category colours: re-check them at the next sign-in
        com.smartexpense.pro.data.repo.MasterRepository.resetCategoryPalette(context)
        return BackupInfo(p.transactions.size, renamed.size, p.users.size, p.createdAt)
    }

    private fun readAll(uri: Uri): ByteArray =
        context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: throw IllegalStateException("Cannot open backup file")
}
