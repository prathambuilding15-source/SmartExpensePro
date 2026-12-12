package com.smartexpense.pro

import com.smartexpense.pro.domain.ApprovalPolicy
import com.smartexpense.pro.domain.ApprovalStatus
import com.smartexpense.pro.domain.Decision
import com.smartexpense.pro.domain.Permission
import com.smartexpense.pro.domain.Role
import com.smartexpense.pro.domain.RolePermissions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/** Access restrictions: role matrix, two-step approval, privacy of personal expenses. */
class AccessControlTest {
    private val owner = 1L; private val admin = 2L; private val manager = 3L; private val accountant = 4L; private val employee = 5L

    @Test fun roleMatrix() {
        assertEquals(Permission.entries.toSet(), RolePermissions.of(Role.OWNER))
        assertFalse(RolePermissions.has(Role.ADMIN, Permission.APPROVE_AS_OWNER))
        assertTrue(RolePermissions.has(Role.ADMIN, Permission.MANAGE_USERS))
        assertTrue(RolePermissions.has(Role.MANAGER, Permission.APPROVE_AS_MANAGER))
        assertFalse(RolePermissions.has(Role.MANAGER, Permission.MANAGE_USERS))
        assertFalse(RolePermissions.has(Role.MANAGER, Permission.BACKUP_RESTORE))
        assertTrue(RolePermissions.has(Role.ACCOUNTANT, Permission.VIEW_REPORTS))
        assertTrue(RolePermissions.has(Role.ACCOUNTANT, Permission.RECORD_PAYMENTS))
        assertFalse(RolePermissions.has(Role.ACCOUNTANT, Permission.DELETE_TRANSACTION))
        assertFalse(RolePermissions.has(Role.ACCOUNTANT, Permission.APPROVE_AS_MANAGER))
        val emp = RolePermissions.of(Role.EMPLOYEE)
        assertEquals(setOf(Permission.VIEW_DASHBOARD, Permission.CREATE_TRANSACTION, Permission.EDIT_OWN_TRANSACTION), emp)
    }

    @Test fun onlyOwnerManagesOwnersAndAdmins() {
        assertTrue(RolePermissions.canManageRole(Role.OWNER, Role.OWNER))
        assertTrue(RolePermissions.canManageRole(Role.OWNER, Role.ADMIN))
        assertFalse(RolePermissions.canManageRole(Role.ADMIN, Role.OWNER))
        assertFalse(RolePermissions.canManageRole(Role.ADMIN, Role.ADMIN))
        assertTrue(RolePermissions.canManageRole(Role.ADMIN, Role.MANAGER))
        Role.entries.forEach { t -> assertFalse(RolePermissions.canManageRole(Role.MANAGER, t)) }
    }

    @Test fun initialStatuses() {
        assertEquals(ApprovalStatus.APPROVED, ApprovalPolicy.initialStatus(Role.OWNER, false))
        assertEquals(ApprovalStatus.PENDING_OWNER, ApprovalPolicy.initialStatus(Role.ADMIN, false))
        assertEquals(ApprovalStatus.PENDING_OWNER, ApprovalPolicy.initialStatus(Role.MANAGER, false))
        assertEquals(ApprovalStatus.PENDING_MANAGER, ApprovalPolicy.initialStatus(Role.ACCOUNTANT, false))
        assertEquals(ApprovalStatus.PENDING_MANAGER, ApprovalPolicy.initialStatus(Role.EMPLOYEE, false))
        Role.entries.forEach { assertEquals(ApprovalStatus.APPROVED, ApprovalPolicy.initialStatus(it, true)) }
    }

    @Test fun managerThenOwnerApprovalFlow() {
        var st = ApprovalPolicy.initialStatus(Role.EMPLOYEE, false)
        // Employee/accountant cannot approve at all
        assertFalse(ApprovalPolicy.canAct(Role.ACCOUNTANT, accountant, employee, st))
        assertFalse(ApprovalPolicy.canAct(Role.EMPLOYEE, 99, employee, st))
        assertTrue(ApprovalPolicy.canAct(Role.MANAGER, manager, employee, st))
        assertTrue(ApprovalPolicy.canAct(Role.ADMIN, admin, employee, st))
        st = ApprovalPolicy.next(st, Decision.APPROVE, Role.MANAGER)
        assertEquals(ApprovalStatus.PENDING_OWNER, st)
        // Manager cannot give final approval
        assertFalse(ApprovalPolicy.canAct(Role.MANAGER, manager, employee, st))
        assertFalse(ApprovalPolicy.canAct(Role.ADMIN, admin, employee, st))
        assertTrue(ApprovalPolicy.canAct(Role.OWNER, owner, employee, st))
        st = ApprovalPolicy.next(st, Decision.APPROVE, Role.OWNER)
        assertEquals(ApprovalStatus.APPROVED, st)
        assertFalse(ApprovalPolicy.canAct(Role.OWNER, owner, employee, st))
        try { ApprovalPolicy.next(st, Decision.APPROVE, Role.OWNER); fail("approved entries cannot be approved again") } catch (e: IllegalStateException) { }
    }

    @Test fun rejectionAtEitherStep() {
        assertEquals(ApprovalStatus.REJECTED, ApprovalPolicy.next(ApprovalStatus.PENDING_MANAGER, Decision.REJECT, Role.MANAGER))
        assertEquals(ApprovalStatus.REJECTED, ApprovalPolicy.next(ApprovalStatus.PENDING_OWNER, Decision.REJECT, Role.OWNER))
    }

    @Test fun ownerApprovalIsAlwaysFinal() {
        assertTrue(ApprovalPolicy.canAct(Role.OWNER, owner, employee, ApprovalStatus.PENDING_MANAGER))
        assertEquals(ApprovalStatus.APPROVED, ApprovalPolicy.next(ApprovalStatus.PENDING_MANAGER, Decision.APPROVE, Role.OWNER))
        assertEquals(ApprovalStatus.PENDING_OWNER, ApprovalPolicy.next(ApprovalStatus.PENDING_MANAGER, Decision.APPROVE, Role.ADMIN))
    }

    @Test fun noSelfApproval() {
        assertFalse(ApprovalPolicy.canAct(Role.MANAGER, manager, manager, ApprovalStatus.PENDING_MANAGER))
        assertFalse(ApprovalPolicy.canAct(Role.ADMIN, admin, admin, ApprovalStatus.PENDING_MANAGER))
    }

    @Test fun inboxes() {
        assertEquals(listOf(ApprovalStatus.PENDING_MANAGER, ApprovalStatus.PENDING_OWNER), ApprovalPolicy.inboxStatuses(Role.OWNER))
        assertEquals(listOf(ApprovalStatus.PENDING_MANAGER), ApprovalPolicy.inboxStatuses(Role.MANAGER))
        assertEquals(listOf(ApprovalStatus.PENDING_MANAGER), ApprovalPolicy.inboxStatuses(Role.ADMIN))
        assertTrue(ApprovalPolicy.inboxStatuses(Role.ACCOUNTANT).isEmpty())
        assertTrue(ApprovalPolicy.inboxStatuses(Role.EMPLOYEE).isEmpty())
    }

    @Test fun personalExpensesArePrivateEvenFromOwner() {
        assertTrue(ApprovalPolicy.canView(Role.EMPLOYEE, employee, employee, isPersonal = true))
        Role.entries.forEach { r -> assertFalse("$r must not see others' personal entries", ApprovalPolicy.canView(r, 77, employee, isPersonal = true)) }
        assertFalse(ApprovalPolicy.canEdit(Role.OWNER, owner, employee, true, ApprovalStatus.APPROVED))
        assertFalse(ApprovalPolicy.canDelete(Role.OWNER, owner, employee, true, ApprovalStatus.APPROVED))
        assertTrue(ApprovalPolicy.canEdit(Role.EMPLOYEE, employee, employee, true, ApprovalStatus.APPROVED))
    }

    @Test fun businessVisibility() {
        assertTrue(ApprovalPolicy.canView(Role.MANAGER, manager, employee, false))
        assertTrue(ApprovalPolicy.canView(Role.ACCOUNTANT, accountant, employee, false))
        assertFalse(ApprovalPolicy.canView(Role.EMPLOYEE, 6, employee, false))
        assertTrue(ApprovalPolicy.canView(Role.EMPLOYEE, employee, employee, false))
    }

    @Test fun editAndDeleteRules() {
        // Employee edits own pending/rejected, not approved
        assertTrue(ApprovalPolicy.canEdit(Role.EMPLOYEE, employee, employee, false, ApprovalStatus.PENDING_MANAGER))
        assertTrue(ApprovalPolicy.canEdit(Role.EMPLOYEE, employee, employee, false, ApprovalStatus.REJECTED))
        assertFalse(ApprovalPolicy.canEdit(Role.EMPLOYEE, employee, employee, false, ApprovalStatus.APPROVED))
        assertFalse(ApprovalPolicy.canEdit(Role.EMPLOYEE, employee, 6, false, ApprovalStatus.PENDING_MANAGER))
        // Accountant cannot edit others' entries
        assertFalse(ApprovalPolicy.canEdit(Role.ACCOUNTANT, accountant, employee, false, ApprovalStatus.APPROVED))
        // Manager/Admin/Owner can edit any business entry
        listOf(Role.MANAGER, Role.ADMIN, Role.OWNER).forEach { assertTrue(ApprovalPolicy.canEdit(it, 50, employee, false, ApprovalStatus.APPROVED)) }
        // Delete
        assertFalse(ApprovalPolicy.canDelete(Role.ACCOUNTANT, accountant, employee, false, ApprovalStatus.APPROVED))
        assertTrue(ApprovalPolicy.canDelete(Role.EMPLOYEE, employee, employee, false, ApprovalStatus.PENDING_MANAGER))
        assertFalse(ApprovalPolicy.canDelete(Role.EMPLOYEE, employee, employee, false, ApprovalStatus.APPROVED))
        assertTrue(ApprovalPolicy.canDelete(Role.MANAGER, manager, employee, false, ApprovalStatus.APPROVED))
    }
}
