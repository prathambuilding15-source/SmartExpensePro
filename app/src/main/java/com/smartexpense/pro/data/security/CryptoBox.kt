package com.smartexpense.pro.data.security

import java.io.ByteArrayOutputStream
import java.security.SecureRandom
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

class WrongPasswordException : Exception("Wrong password or corrupted backup")
class InvalidBackupException(msg: String) : Exception(msg)

/**
 * Password-based AES-256-GCM used for portable backup files.
 * Layout: MAGIC(6) | version(1) | iterations(4) | salt(16) | iv(12) | ciphertext+tag
 */
object CryptoBox {
    private val MAGIC = "SEPBAK".toByteArray(Charsets.US_ASCII)
    private const val VERSION: Byte = 1
    const val ITERATIONS = 210_000
    private const val TAG_BITS = 128

    fun deriveKey(password: CharArray, salt: ByteArray, iterations: Int): SecretKey {
        val spec = PBEKeySpec(password, salt, iterations, 256)
        try {
            val raw = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
            return SecretKeySpec(raw, "AES")
        } finally {
            spec.clearPassword()
        }
    }

    fun encrypt(plain: ByteArray, password: CharArray, iterations: Int = ITERATIONS): ByteArray {
        val rnd = SecureRandom()
        val salt = ByteArray(16).also(rnd::nextBytes)
        val iv = ByteArray(12).also(rnd::nextBytes)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, deriveKey(password, salt, iterations), GCMParameterSpec(TAG_BITS, iv))
        cipher.updateAAD(MAGIC)
        val ct = cipher.doFinal(plain)
        return ByteArrayOutputStream().apply {
            write(MAGIC)
            write(VERSION.toInt())
            write(intToBytes(iterations))
            write(salt)
            write(iv)
            write(ct)
        }.toByteArray()
    }

    fun decrypt(blob: ByteArray, password: CharArray): ByteArray {
        val headerLen = MAGIC.size + 1 + 4 + 16 + 12
        if (blob.size <= headerLen || !blob.copyOfRange(0, MAGIC.size).contentEquals(MAGIC)) {
            throw InvalidBackupException("Not a SMART EXPENSE PRO backup file")
        }
        var pos = MAGIC.size
        val version = blob[pos++]
        if (version != VERSION) throw InvalidBackupException("Unsupported backup version $version")
        val iterations = bytesToInt(blob, pos); pos += 4
        if (iterations < 10_000 || iterations > 5_000_000) throw InvalidBackupException("Corrupted header")
        val salt = blob.copyOfRange(pos, pos + 16); pos += 16
        val iv = blob.copyOfRange(pos, pos + 12); pos += 12
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, deriveKey(password, salt, iterations), GCMParameterSpec(TAG_BITS, iv))
        cipher.updateAAD(MAGIC)
        return try {
            cipher.doFinal(blob, pos, blob.size - pos)
        } catch (e: AEADBadTagException) {
            throw WrongPasswordException()
        }
    }

    private fun intToBytes(v: Int) = byteArrayOf((v ushr 24).toByte(), (v ushr 16).toByte(), (v ushr 8).toByte(), v.toByte())
    private fun bytesToInt(b: ByteArray, o: Int) =
        ((b[o].toInt() and 0xFF) shl 24) or ((b[o + 1].toInt() and 0xFF) shl 16) or
            ((b[o + 2].toInt() and 0xFF) shl 8) or (b[o + 3].toInt() and 0xFF)
}
