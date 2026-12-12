package com.smartexpense.pro

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.smartexpense.pro.data.db.CategoryEntity
import com.smartexpense.pro.data.repo.PermissionDeniedException
import com.smartexpense.pro.domain.ApprovalStatus
import com.smartexpense.pro.domain.Decision
import com.smartexpense.pro.domain.Role
import com.smartexpense.pro.domain.TransactionDraft
import com.smartexpense.pro.domain.TxType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith

/** Service-layer enforcement: these calls are rejected even if a UI bug exposed the button. */
@RunWith(AndroidJUnit4::class)
class AccessRestrictionsOnDeviceTest {
    private val env = TestEnv()
    @After fun tearDown() = env.close()

    private fun cat() = runBlocking { env.db.categoryDao().all().first { it.type == TxType.EXPENSE && it.parentId == null }.id }
    private fun draft(personal: Boolean = false) = TransactionDraft(title = "Fuel", amount = 50_000, categoryId = cat(), date = System.currentTimeMillis(), isPersonal = personal, paidNow = 50_000)

    private inline fun denied(block: () -> Unit) {
        try { block(); fail("expected PermissionDeniedException") } catch (e: PermissionDeniedException) { }
    }

    @Test fun employeeToManagerToOwnerApproval() = runBlocking {
        env.loginAs(Role.EMPLOYEE)
        val id = env.tx.save(draft())
        assertEquals(ApprovalStatus.PENDING_MANAGER, env.tx.byId(id)!!.status)
        denied { runBlocking { env.tx.decide(id, Decision.APPROVE, "") } }       // no self approval / no permission

        env.loginAs(Role.ACCOUNTANT)
        denied { runBlocking { env.tx.decide(id, Decision.APPROVE, "") } }

        env.loginAs(Role.MANAGER)
        env.tx.decide(id, Decision.APPROVE, "ok")
        assertEquals(ApprovalStatus.PENDING_OWNER, env.tx.byId(id)!!.status)
        denied { runBlocking { env.tx.decide(id, Decision.APPROVE, "") } }       // manager cannot give final approval

        env.loginAs(Role.OWNER)
        env.tx.decide(id, Decision.APPROVE, "final")
        assertEquals(ApprovalStatus.APPROVED, env.tx.byId(id)!!.status)
        assertEquals(3, env.tx.observeApprovals(id).first().size)               // Submitted, Manager, Owner
    }

    @Test fun employeeCannotEditApprovedOrSeeOthers() = runBlocking {
        env.loginAs(Role.EMPLOYEE)
        val id = env.tx.save(draft())
        env.loginAs(Role.OWNER)
        env.tx.decide(id, Decision.APPROVE, "")
        env.loginAs(Role.EMPLOYEE)
        denied { runBlocking { env.tx.save(draft().copy(id = id, amount = 1)) } }
        denied { runBlocking { env.tx.softDelete(id) } }
        env.loginAs(Role.OWNER)
        val ownerId = env.tx.save(draft())
        env.loginAs(Role.EMPLOYEE)
        assertNull("employee must not read others' entries", env.tx.byId(ownerId))
    }

    @Test fun personalExpenseIsPrivateFromOwner() = runBlocking {
        env.loginAs(Role.EMPLOYEE)
        val id = env.tx.save(draft(personal = true))
        assertEquals(ApprovalStatus.APPROVED, env.tx.byId(id)!!.status)
        env.loginAs(Role.OWNER)
        assertNull(env.tx.byId(id))
        assertNull(env.tx.observeRow(id).first())
        denied { runBlocking { env.tx.softDelete(id) } }
        val range = com.smartexpense.pro.core.DateRanges.forPreset(com.smartexpense.pro.core.PeriodPreset.THIS_MONTH)
        assertTrue(env.reports.records(range).none { it.id == id })
    }

    @Test fun mastersUsersAndBackupRestricted() = runBlocking {
        env.loginAs(Role.ACCOUNTANT)
        denied { runBlocking { env.masters.saveCategory(CategoryEntity(name = "X")) } }
        denied { runBlocking { env.auth.createUser("Z", "zed", Role.EMPLOYEE, "2580") } }
        env.loginAs(Role.ADMIN)
        denied { runBlocking { env.auth.createUser("Boss", "boss2", Role.OWNER, "2580") } }   // only Owner creates Owners
        env.auth.createUser("Ravi", "ravi", Role.EMPLOYEE, "2580")
        env.loginAs(Role.MANAGER)
        denied { env.session.require(com.smartexpense.pro.domain.Permission.BACKUP_RESTORE) }
        env.loginAs(Role.EMPLOYEE)
        denied { runBlocking { env.reports.reportRecords(com.smartexpense.pro.core.DateRanges.forPreset(com.smartexpense.pro.core.PeriodPreset.TODAY)) } }
    }

    @Test fun cannotRemoveLastOwner() = runBlocking {
        env.loginAs(Role.OWNER)
        val owner = env.users.getValue(Role.OWNER)
        try {
            env.auth.updateUser(owner.id, owner.displayName, Role.MANAGER, true, null)
            fail()
        } catch (e: com.smartexpense.pro.data.repo.ValidationException) { }
    }
}
