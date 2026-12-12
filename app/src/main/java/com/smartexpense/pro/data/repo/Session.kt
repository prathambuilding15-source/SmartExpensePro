package com.smartexpense.pro.data.repo

import com.smartexpense.pro.data.db.AuditDao
import com.smartexpense.pro.data.db.AuditLogEntity
import com.smartexpense.pro.data.db.UserEntity
import com.smartexpense.pro.domain.Permission
import com.smartexpense.pro.domain.RolePermissions
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

class NotLoggedInException : SecurityException("No user is signed in")
class PermissionDeniedException(p: Permission) : SecurityException("Permission denied: $p")

@Singleton
class SessionManager @Inject constructor() {
    private val _user = MutableStateFlow<UserEntity?>(null)
    val user: StateFlow<UserEntity?> = _user.asStateFlow()

    fun start(user: UserEntity) { _user.value = user }
    fun end() { _user.value = null }

    fun current(): UserEntity = _user.value ?: throw NotLoggedInException()
    fun has(p: Permission): Boolean = _user.value?.let { RolePermissions.has(it.role, p) } ?: false

    /** Service-layer guard: every mutating operation calls this, not only the UI. */
    fun require(p: Permission): UserEntity {
        val u = current()
        if (!RolePermissions.has(u.role, p)) throw PermissionDeniedException(p)
        return u
    }

    val viewAll: Boolean get() = has(Permission.VIEW_ALL_TRANSACTIONS)
}

@Singleton
class AuditLogger @Inject constructor(
    private val dao: AuditDao,
    private val session: SessionManager,
) {
    suspend fun log(action: String, entityType: String, entityId: Long? = null, details: String = "", actor: UserEntity? = null) {
        val u = actor ?: session.user.value
        dao.insert(
            AuditLogEntity(
                userId = u?.id, userName = u?.displayName ?: "system",
                action = action, entityType = entityType, entityId = entityId, details = details.take(500),
            )
        )
    }
}
