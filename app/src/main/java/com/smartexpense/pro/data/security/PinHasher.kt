package com.smartexpense.pro.data.security

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/** PBKDF2-HMAC-SHA256 PIN hashing with per-user random salt and constant-time compare. */
object PinHasher {
    const val ITERATIONS = 120_000
    private const val KEY_BITS = 256

    fun newSalt(): String = ByteArray(16).also { SecureRandom().nextBytes(it) }.let(Base64.getEncoder()::encodeToString)

    fun hash(pin: String, salt: String, iterations: Int = ITERATIONS): String {
        val spec = PBEKeySpec(pin.toCharArray(), Base64.getDecoder().decode(salt), iterations, KEY_BITS)
        try {
            val bytes = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
            return Base64.getEncoder().encodeToString(bytes)
        } finally {
            spec.clearPassword()
        }
    }

    fun verify(pin: String, salt: String, expectedHash: String): Boolean =
        MessageDigest.isEqual(hash(pin, salt).toByteArray(), expectedHash.toByteArray())

    /** 4-6 digits, not all the same digit, not a simple ascending/descending run. */
    fun isAcceptablePin(pin: String): Boolean {
        if (pin.length !in 4..6 || !pin.all { it.isDigit() }) return false
        if (pin.toSet().size == 1) return false
        val asc = "0123456789"
        val desc = asc.reversed()
        if (asc.contains(pin) || desc.contains(pin)) return false
        return true
    }
}

/** Lockout policy: after 5 failures, lock for 1 min, doubling per further failure, max 1 hour. */
object LockoutPolicy {
    const val FREE_ATTEMPTS = 5
    private const val BASE_LOCK_MS = 60_000L
    private const val MAX_LOCK_MS = 3_600_000L

    fun lockDurationFor(failedAttempts: Int): Long {
        if (failedAttempts < FREE_ATTEMPTS) return 0
        val exp = (failedAttempts - FREE_ATTEMPTS).coerceAtMost(6)
        return (BASE_LOCK_MS shl exp).coerceAtMost(MAX_LOCK_MS)
    }
}
