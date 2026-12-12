package com.smartexpense.pro

import com.smartexpense.pro.backup.BackupCodec
import com.smartexpense.pro.backup.BackupPayload
import com.smartexpense.pro.data.db.CategoryEntity
import com.smartexpense.pro.data.db.TransactionEntity
import com.smartexpense.pro.data.db.UserEntity
import com.smartexpense.pro.data.security.CryptoBox
import com.smartexpense.pro.data.security.InvalidBackupException
import com.smartexpense.pro.domain.ApprovalStatus
import com.smartexpense.pro.domain.Role
import com.smartexpense.pro.domain.TxType
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Test

class BackupCodecTest {
    private fun payload(owner: Boolean = true) = BackupPayload(
        schemaVersion = 2, createdAt = 1L, businessName = "શ્રી ગણેશ ટ્રેડર્સ",
        users = listOf(UserEntity(id = 1, displayName = "Asha", username = "asha", role = if (owner) Role.OWNER else Role.EMPLOYEE, pinHash = "h", pinSalt = "s")),
        categories = listOf(CategoryEntity(id = 1, name = "ભાડું")),
        paymentMethods = emptyList(), parties = emptyList(),
        transactions = listOf(TransactionEntity(id = 7, type = TxType.EXPENSE, title = "Rent", amount = 100_000, taxableAmount = 100_000, date = 5, createdBy = 1, status = ApprovalStatus.PENDING_OWNER, categoryId = 1)),
        payments = emptyList(), recurring = emptyList(), splits = emptyList(), attachments = emptyList(), approvals = emptyList(), audit = emptyList(), budgets = emptyList(),
    )

    @Test fun packUnpackRoundTripIncludingFiles() {
        val files = mapOf("a.enc" to byteArrayOf(1, 2, 3))
        val zip = BackupCodec.pack(payload(), files)
        val (p, f) = BackupCodec.unpack(CryptoBox.decrypt(CryptoBox.encrypt(zip, "pass1234".toCharArray(), 20_000), "pass1234".toCharArray()))
        assertEquals("શ્રી ગણેશ ટ્રેડર્સ", p.businessName)
        assertEquals(ApprovalStatus.PENDING_OWNER, p.transactions.single().status)
        assertEquals(100_000L, p.transactions.single().amount)
        assertArrayEquals(byteArrayOf(1, 2, 3), f.getValue("a.enc"))
    }

    @Test fun rejectsBackupWithoutOwner() {
        try { BackupCodec.unpack(BackupCodec.pack(payload(owner = false), emptyMap())); fail() } catch (e: InvalidBackupException) { }
    }
}
