package com.smartexpense.pro.data.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import dagger.hilt.android.qualifiers.ApplicationContext
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Hardware-backed (where available) Android Keystore key used to:
 *  - wrap the random SQLCipher database passphrase,
 *  - encrypt receipt attachments at rest.
 * The key never leaves the Keystore.
 */
@Singleton
class KeyManager @Inject constructor(@ApplicationContext private val context: Context) {

    private val prefs = context.getSharedPreferences("se_keys", Context.MODE_PRIVATE)

    private fun masterKey(): SecretKey {
        val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        (ks.getEntry(ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        fun spec(strongBox: Boolean) = KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setRandomizedEncryptionRequired(true)
            .apply { if (strongBox && android.os.Build.VERSION.SDK_INT >= 28) setIsStrongBoxBacked(true) }
            .build()
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        // Prefer the dedicated security chip (StrongBox) where the phone has one.
        return try {
            gen.init(spec(strongBox = true)); gen.generateKey()
        } catch (e: Exception) {
            gen.init(spec(strongBox = false)); gen.generateKey()
        }
    }

    /** Encrypts with the keystore key. Output: iv(12) | ciphertext+tag. */
    fun encrypt(plain: ByteArray): ByteArray {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, masterKey())
        val iv = cipher.iv
        return iv + cipher.doFinal(plain)
    }

    fun decrypt(blob: ByteArray): ByteArray {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, masterKey(), GCMParameterSpec(128, blob, 0, 12))
        return cipher.doFinal(blob, 12, blob.size - 12)
    }

    /** Returns the database passphrase, creating and wrapping a new random one on first use. */
    @Synchronized
    fun databasePassphrase(): ByteArray {
        val stored = prefs.getString(KEY_DB_PASS, null)
        if (stored != null) return decrypt(Base64.decode(stored, Base64.NO_WRAP))
        val pass = ByteArray(32).also { SecureRandom().nextBytes(it) }
        prefs.edit().putString(KEY_DB_PASS, Base64.encodeToString(encrypt(pass), Base64.NO_WRAP)).commit()
        return pass
    }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val ALIAS = "smart_expense_master_v1"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val KEY_DB_PASS = "db_pass_wrapped"
    }
}
