package com.smartexpense.pro

import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.smartexpense.pro.data.db.AppDatabase
import com.smartexpense.pro.data.db.UserEntity
import com.smartexpense.pro.data.prefs.SettingsStore
import com.smartexpense.pro.data.repo.AuditLogger
import com.smartexpense.pro.data.repo.AuthService
import com.smartexpense.pro.data.repo.Clock
import com.smartexpense.pro.data.repo.MasterRepository
import com.smartexpense.pro.data.repo.RecurringService
import com.smartexpense.pro.data.repo.ReportRepository
import com.smartexpense.pro.data.repo.SessionManager
import com.smartexpense.pro.data.repo.TransactionService
import com.smartexpense.pro.data.security.AttachmentStore
import com.smartexpense.pro.data.security.KeyManager
import com.smartexpense.pro.data.security.PinHasher
import com.smartexpense.pro.domain.Role
import kotlinx.coroutines.runBlocking

/** Real services over an in-memory Room database (no Hilt needed). */
class TestEnv {
    val ctx = InstrumentationRegistry.getInstrumentation().targetContext
    val db: AppDatabase = Room.inMemoryDatabaseBuilder(ctx, AppDatabase::class.java).allowMainThreadQueries().build()
    val session = SessionManager()
    val clock = Clock()
    val audit = AuditLogger(db.auditDao(), session)
    val keys = KeyManager(ctx)
    val store = AttachmentStore(ctx, keys)
    val masters = MasterRepository(ctx, db, session, audit)
    val tx = TransactionService(db, session, audit, store, clock)
    val reports = ReportRepository(db, session)
    val recurring = RecurringService(db, session, audit, clock)
    val auth = AuthService(db, session, audit, SettingsStore(ctx), masters, clock)

    val users: Map<Role, UserEntity> = runBlocking {
        masters.seedDefaultsIfEmpty()
        Role.entries.associateWith { r ->
            val salt = PinHasher.newSalt()
            val u = UserEntity(displayName = r.name, username = r.name.lowercase(), role = r, pinHash = PinHasher.hash("2580", salt, 1000), pinSalt = salt)
            u.copy(id = db.userDao().insert(u))
        }
    }

    fun loginAs(r: Role) = session.start(users.getValue(r))
    fun close() = db.close()
}
