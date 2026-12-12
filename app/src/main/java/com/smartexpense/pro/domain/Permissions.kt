package com.smartexpense.pro.domain

enum class Permission {
    VIEW_DASHBOARD,
    VIEW_ALL_TRANSACTIONS,
    CREATE_TRANSACTION,
    EDIT_OWN_TRANSACTION,
    EDIT_ANY_TRANSACTION,
    DELETE_TRANSACTION,
    APPROVE_AS_MANAGER,
    APPROVE_AS_OWNER,
    RECORD_PAYMENTS,
    VIEW_REPORTS,
    EXPORT_REPORTS,
    MANAGE_MASTERS,
    MANAGE_BUDGETS,
    MANAGE_RECURRING,
    MANAGE_USERS,
    VIEW_AUDIT_LOG,
    BACKUP_RESTORE,
}

object RolePermissions {
    private val map: Map<Role, Set<Permission>> = mapOf(
        Role.OWNER to Permission.entries.toSet(),
        Role.ADMIN to (Permission.entries.toSet() - Permission.APPROVE_AS_OWNER),
        Role.MANAGER to setOf(
            Permission.VIEW_DASHBOARD, Permission.VIEW_ALL_TRANSACTIONS, Permission.CREATE_TRANSACTION,
            Permission.EDIT_OWN_TRANSACTION, Permission.EDIT_ANY_TRANSACTION, Permission.DELETE_TRANSACTION,
            Permission.APPROVE_AS_MANAGER, Permission.RECORD_PAYMENTS, Permission.VIEW_REPORTS,
            Permission.EXPORT_REPORTS, Permission.MANAGE_MASTERS, Permission.MANAGE_BUDGETS,
            Permission.MANAGE_RECURRING,
        ),
        Role.ACCOUNTANT to setOf(
            Permission.VIEW_DASHBOARD, Permission.VIEW_ALL_TRANSACTIONS, Permission.CREATE_TRANSACTION,
            Permission.EDIT_OWN_TRANSACTION, Permission.RECORD_PAYMENTS, Permission.VIEW_REPORTS,
            Permission.EXPORT_REPORTS, Permission.VIEW_AUDIT_LOG,
        ),
        Role.EMPLOYEE to setOf(
            Permission.VIEW_DASHBOARD, Permission.CREATE_TRANSACTION, Permission.EDIT_OWN_TRANSACTION,
        ),
    )

    fun of(role: Role): Set<Permission> = map.getValue(role)
    fun has(role: Role, p: Permission): Boolean = p in of(role)

    /** Who may create or edit a user of [target] role. Only the Owner can manage Owners and Admins. */
    fun canManageRole(actor: Role, target: Role): Boolean = when (actor) {
        Role.OWNER -> true
        Role.ADMIN -> target != Role.OWNER && target != Role.ADMIN
        else -> false
    }
}

enum class Decision { APPROVE, REJECT }

/**
 * Two-step approval: an entry from an Employee/Accountant needs Manager (or Admin) approval,
 * then Owner final approval. Manager/Admin entries need only Owner approval. Owner entries and
 * private personal expenses are approved immediately.
 */
object ApprovalPolicy {
    fun initialStatus(role: Role, isPersonal: Boolean): ApprovalStatus = when {
        isPersonal -> ApprovalStatus.APPROVED
        role == Role.OWNER -> ApprovalStatus.APPROVED
        role == Role.ADMIN || role == Role.MANAGER -> ApprovalStatus.PENDING_OWNER
        else -> ApprovalStatus.PENDING_MANAGER
    }

    fun canAct(actorRole: Role, actorId: Long, creatorId: Long, status: ApprovalStatus): Boolean {
        if (actorId == creatorId && actorRole != Role.OWNER) return false // no self-approval
        return when (status) {
            ApprovalStatus.PENDING_MANAGER -> RolePermissions.has(actorRole, Permission.APPROVE_AS_MANAGER)
            ApprovalStatus.PENDING_OWNER -> RolePermissions.has(actorRole, Permission.APPROVE_AS_OWNER)
            else -> false
        }
    }

    /**
     * Manager/Admin approval moves an entry to the Owner; the Owner's approval is always final,
     * so an Owner acting on the manager step approves it outright (no entry gets stuck when a
     * business has no Manager).
     */
    fun next(status: ApprovalStatus, decision: Decision, actorRole: Role): ApprovalStatus {
        if (decision == Decision.REJECT) return ApprovalStatus.REJECTED
        return when (status) {
            ApprovalStatus.PENDING_MANAGER -> if (actorRole == Role.OWNER) ApprovalStatus.APPROVED else ApprovalStatus.PENDING_OWNER
            ApprovalStatus.PENDING_OWNER -> ApprovalStatus.APPROVED
            else -> throw IllegalStateException("Cannot approve a transaction in status $status")
        }
    }

    /** Which pending statuses a role should see in its approval inbox. */
    fun inboxStatuses(role: Role): List<ApprovalStatus> = buildList {
        if (RolePermissions.has(role, Permission.APPROVE_AS_MANAGER)) add(ApprovalStatus.PENDING_MANAGER)
        if (RolePermissions.has(role, Permission.APPROVE_AS_OWNER)) add(ApprovalStatus.PENDING_OWNER)
    }

    /**
     * Edit rules: the Owner can edit anything; holders of EDIT_ANY can edit any business entry;
     * others can edit only their own entries that are not yet fully approved. Private personal
     * entries can only ever be edited by their creator.
     */
    fun canEdit(actorRole: Role, actorId: Long, creatorId: Long, isPersonal: Boolean, status: ApprovalStatus): Boolean {
        if (isPersonal) return actorId == creatorId
        if (RolePermissions.has(actorRole, Permission.EDIT_ANY_TRANSACTION)) return true
        if (actorId != creatorId) return false
        if (!RolePermissions.has(actorRole, Permission.EDIT_OWN_TRANSACTION)) return false
        return status != ApprovalStatus.APPROVED
    }

    fun canDelete(actorRole: Role, actorId: Long, creatorId: Long, isPersonal: Boolean, status: ApprovalStatus): Boolean {
        if (isPersonal) return actorId == creatorId
        if (RolePermissions.has(actorRole, Permission.DELETE_TRANSACTION)) return true
        return actorId == creatorId && status != ApprovalStatus.APPROVED
    }

    /** Can [actorId] see this row at all? Personal rows are private to their creator. */
    fun canView(actorRole: Role, actorId: Long, creatorId: Long, isPersonal: Boolean): Boolean {
        if (isPersonal) return actorId == creatorId
        return actorId == creatorId || RolePermissions.has(actorRole, Permission.VIEW_ALL_TRANSACTIONS)
    }
}
