package com.smartexpense.pro.data.repo

import com.smartexpense.pro.R
import androidx.room.withTransaction
import com.smartexpense.pro.data.db.AppDatabase
import com.smartexpense.pro.data.db.UserEntity
import com.smartexpense.pro.data.prefs.SettingsStore
import com.smartexpense.pro.data.security.LockoutPolicy
import com.smartexpense.pro.data.security.PinHasher
import com.smartexpense.pro.domain.Permission
import com.smartexpense.pro.domain.Role
import com.smartexpense.pro.domain.RolePermissions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

sealed interface LoginResult {
    data class Success(val user: UserEntity) : LoginResult
    data class WrongPin(val attemptsLeft: Int) : LoginResult
    data class Locked(val untilMillis: Long) : LoginResult
    data object Inactive : LoginResult
    data object NotFound : LoginResult
}

class ValidationException(val field: String, msg: String, @androidx.annotation.StringRes val resId: Int = 0) : IllegalArgumentException(msg)

@Singleton
class AuthService @Inject constructor(
    private val db: AppDatabase,
    private val session: SessionManager,
    private val audit: AuditLogger,
    private val settings: SettingsStore,
    private val masters: MasterRepository,
    private val clock: Clock,
) {
    private val users = db.userDao()

    fun observeActiveUsers(): Flow<List<UserEntity>> = users.observeActive()
    fun observeAllUsers(): Flow<List<UserEntity>> = users.observeAll()

    suspend fun isSetupDone(): Boolean = users.count() > 0

    suspend fun setupOwner(businessName: String, displayName: String, username: String, pin: String): UserEntity =
        withContext(Dispatchers.IO) {
            check(users.count() == 0) { "Setup already completed" }
            validateUserFields(displayName, username, pin)
            if (businessName.isBlank()) throw ValidationException("business", "Business name is required", R.string.v_business_name_is_required)
            val salt = PinHasher.newSalt()
            val owner = UserEntity(
                displayName = displayName.trim(), username = username.trim().lowercase(), role = Role.OWNER,
                pinHash = PinHasher.hash(pin, salt), pinSalt = salt, createdAt = clock.now(),
            )
            val id = db.withTransaction {
                val newId = users.insert(owner)
                masters.seedDefaultsIfEmpty()
                newId
            }
            settings.setBusinessName(businessName)
            val saved = owner.copy(id = id)
            audit.log("SETUP", "user", id, "Owner account created", actor = saved)
            saved
        }

    suspend fun login(userId: Long, pin: String): LoginResult = withContext(Dispatchers.IO) {
        val u = users.byId(userId) ?: return@withContext LoginResult.NotFound
        if (!u.active) return@withContext LoginResult.Inactive
        val now = clock.now()
        if (u.lockedUntil > now) return@withContext LoginResult.Locked(u.lockedUntil)
        if (PinHasher.verify(pin, u.pinSalt, u.pinHash)) {
            val fresh = u.copy(failedAttempts = 0, lockedUntil = 0)
            users.update(fresh)
            session.start(fresh)
            audit.log("LOGIN", "user", u.id, actor = fresh)
            LoginResult.Success(fresh)
        } else {
            val attempts = u.failedAttempts + 1
            val lock = LockoutPolicy.lockDurationFor(attempts)
            users.update(u.copy(failedAttempts = attempts, lockedUntil = if (lock > 0) now + lock else 0))
            audit.log("LOGIN_FAILED", "user", u.id, "attempt $attempts", actor = u)
            if (lock > 0) LoginResult.Locked(now + lock)
            else LoginResult.WrongPin(LockoutPolicy.FREE_ATTEMPTS - attempts)
        }
    }

    suspend fun logout() {
        session.user.value?.let { audit.log("LOGOUT", "user", it.id) }
        session.end()
    }

    suspend fun changeOwnPin(oldPin: String, newPin: String) = withContext(Dispatchers.IO) {
        val me = users.byId(session.current().id) ?: throw NotLoggedInException()
        if (!PinHasher.verify(oldPin, me.pinSalt, me.pinHash)) throw ValidationException("oldPin", "Current PIN is incorrect", R.string.v_current_pin_is_incorrect)
        if (!PinHasher.isAcceptablePin(newPin)) throw ValidationException("pin", "PIN must be 4-6 digits and not trivial", R.string.v_pin_must_be_4_6_digits_and_not_trivial)
        val salt = PinHasher.newSalt()
        val updated = me.copy(pinHash = PinHasher.hash(newPin, salt), pinSalt = salt)
        users.update(updated)
        session.start(updated)
        audit.log("CHANGE_PIN", "user", me.id)
    }

    // ---- User management (Owner/Admin) ----

    suspend fun createUser(displayName: String, username: String, role: Role, pin: String): Long = withContext(Dispatchers.IO) {
        val actor = session.require(Permission.MANAGE_USERS)
        if (!RolePermissions.canManageRole(actor.role, role)) throw PermissionDeniedException(Permission.MANAGE_USERS)
        validateUserFields(displayName, username, pin)
        if (users.byUsername(username.trim()) != null) throw ValidationException("username", "Username already exists", R.string.v_username_already_exists)
        val salt = PinHasher.newSalt()
        val id = users.insert(
            UserEntity(
                displayName = displayName.trim(), username = username.trim().lowercase(), role = role,
                pinHash = PinHasher.hash(pin, salt), pinSalt = salt, createdAt = clock.now(),
            )
        )
        audit.log("CREATE", "user", id, "${displayName.trim()} as $role")
        id
    }

    suspend fun updateUser(userId: Long, displayName: String, role: Role, active: Boolean, newPin: String?) = withContext(Dispatchers.IO) {
        val actor = session.require(Permission.MANAGE_USERS)
        val target = users.byId(userId) ?: throw IllegalArgumentException("User not found")
        if (!RolePermissions.canManageRole(actor.role, target.role) || !RolePermissions.canManageRole(actor.role, role)) {
            throw PermissionDeniedException(Permission.MANAGE_USERS)
        }
        if (displayName.isBlank()) throw ValidationException("name", "Name is required", R.string.v_name_is_required)
        val losingOwner = target.role == Role.OWNER && target.active && (role != Role.OWNER || !active)
        if (losingOwner && users.activeOwnerCount() <= 1) {
            throw ValidationException("role", "At least one active Owner is required", R.string.v_at_least_one_active_owner_is_required)
        }
        var updated = target.copy(displayName = displayName.trim(), role = role, active = active)
        if (!newPin.isNullOrEmpty()) {
            if (!PinHasher.isAcceptablePin(newPin)) throw ValidationException("pin", "PIN must be 4-6 digits and not trivial", R.string.v_pin_must_be_4_6_digits_and_not_trivial)
            val salt = PinHasher.newSalt()
            updated = updated.copy(pinHash = PinHasher.hash(newPin, salt), pinSalt = salt, failedAttempts = 0, lockedUntil = 0)
        }
        users.update(updated)
        audit.log("UPDATE", "user", userId, "role=${updated.role} active=${updated.active} pinReset=${!newPin.isNullOrEmpty()}")
    }

    suspend fun unlockUser(userId: Long) = withContext(Dispatchers.IO) {
        session.require(Permission.MANAGE_USERS)
        val target = users.byId(userId) ?: return@withContext
        users.update(target.copy(failedAttempts = 0, lockedUntil = 0))
        audit.log("UNLOCK", "user", userId)
    }

    private fun validateUserFields(displayName: String, username: String, pin: String) {
        if (displayName.isBlank()) throw ValidationException("name", "Name is required", R.string.v_name_is_required)
        if (!Regex("^[A-Za-z0-9_.]{3,20}$").matches(username.trim())) {
            throw ValidationException("username", "Username: 3-20 letters, digits, _ or .", R.string.v_username_3_20_letters_digits_or)
        }
        if (!PinHasher.isAcceptablePin(pin)) throw ValidationException("pin", "PIN must be 4-6 digits and not trivial", R.string.v_pin_must_be_4_6_digits_and_not_trivial)
    }
}

/** Injectable clock so time-dependent logic is testable. */
@Singleton
class Clock @Inject constructor() {
    fun now(): Long = System.currentTimeMillis()
}
