package com.smartexpense.pro

import com.smartexpense.pro.data.security.CryptoBox
import com.smartexpense.pro.data.security.InvalidBackupException
import com.smartexpense.pro.data.security.LockoutPolicy
import com.smartexpense.pro.data.security.PinHasher
import com.smartexpense.pro.data.security.WrongPasswordException
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class SecurityTest {
    @Test fun pinHashVerifiesAndIsSalted() {
        val s1 = PinHasher.newSalt(); val s2 = PinHasher.newSalt()
        assertNotEquals(s1, s2)
        val h1 = PinHasher.hash("2580", s1)
        assertNotEquals(h1, PinHasher.hash("2580", s2))
        assertTrue(PinHasher.verify("2580", s1, h1))
        assertFalse(PinHasher.verify("2581", s1, h1))
        assertFalse(h1.contains("2580"))
    }

    @Test fun trivialPinsRejected() {
        listOf("1111", "1234", "4321", "0123456", "12a4", "123", "9876").forEach { assertFalse(it, PinHasher.isAcceptablePin(it)) }
        listOf("2580", "1357", "246810".take(6), "7391").forEach { assertTrue(it, PinHasher.isAcceptablePin(it)) }
    }

    @Test fun lockoutEscalates() {
        assertEquals(0L, LockoutPolicy.lockDurationFor(4))
        assertEquals(60_000L, LockoutPolicy.lockDurationFor(5))
        assertEquals(120_000L, LockoutPolicy.lockDurationFor(6))
        assertEquals(3_600_000L, LockoutPolicy.lockDurationFor(50))
    }

    @Test fun backupEncryptionRoundTrip() {
        val data = "ગુજરાતી हिन्दी English ₹1,00,000".toByteArray()
        val blob = CryptoBox.encrypt(data, "correct horse".toCharArray(), iterations = 20_000)
        assertFalse(String(blob, Charsets.ISO_8859_1).contains("English"))
        assertArrayEquals(data, CryptoBox.decrypt(blob, "correct horse".toCharArray()))
    }

    @Test fun wrongPasswordAndTamperingDetected() {
        val blob = CryptoBox.encrypt(ByteArray(1000) { it.toByte() }, "password1".toCharArray(), iterations = 20_000)
        try { CryptoBox.decrypt(blob, "password2".toCharArray()); fail() } catch (e: WrongPasswordException) { }
        val tampered = blob.copyOf().also { it[it.size - 5] = (it[it.size - 5].toInt() xor 1).toByte() }
        try { CryptoBox.decrypt(tampered, "password1".toCharArray()); fail() } catch (e: WrongPasswordException) { }
        try { CryptoBox.decrypt("not a backup at all, definitely".toByteArray(), "x".toCharArray()); fail() } catch (e: InvalidBackupException) { }
    }
}
