package com.smartexpense.pro.data.security

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

class AttachmentTooLargeException : Exception("Attachment exceeds the 10 MB limit")

/** Stores receipts in app-private storage, encrypted with the Keystore key. */
@Singleton
class AttachmentStore @Inject constructor(
    @ApplicationContext private val context: Context,
    private val keys: KeyManager,
) {
    private val dir: File get() = File(context.filesDir, "attachments").apply { mkdirs() }
    private val shareDir: File get() = File(context.cacheDir, "shared").apply { mkdirs() }

    data class Stored(val storedName: String, val originalName: String, val mimeType: String, val size: Long)

    fun import(uri: Uri): Stored {
        val resolver = context.contentResolver
        val mime = resolver.getType(uri) ?: "application/octet-stream"
        var name = "receipt"
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) name = c.getString(0) ?: name
        }
        val raw = resolver.openInputStream(uri)?.use { it.readBytes() }
            ?: throw IllegalStateException("Cannot read selected file")
        // Large photos are shrunk first, so a 12 MB camera picture still fits and loads fast
        if (raw.size > (if (mime.startsWith("image/")) MAX_IMAGE_INPUT_BYTES else MAX_BYTES)) throw AttachmentTooLargeException()
        val r = ImageShrinker.shrink(raw, mime)
        if (r.bytes.size > MAX_BYTES) throw AttachmentTooLargeException()
        if (r.shrunk && !name.endsWith(".jpg", true) && !name.endsWith(".jpeg", true)) name = name.substringBeforeLast('.') + ".jpg"
        return Stored(writeEncrypted(r.bytes), name, r.mime, r.bytes.size.toLong())
    }

    fun writeEncrypted(plain: ByteArray): String {
        val storedName = UUID.randomUUID().toString() + ".enc"
        File(dir, storedName).writeBytes(keys.encrypt(plain))
        return storedName
    }

    fun read(storedName: String): ByteArray = keys.decrypt(File(dir, storedName).readBytes())

    fun delete(storedName: String) {
        File(dir, storedName).delete()
    }

    fun deleteAll() {
        dir.listFiles()?.forEach { it.delete() }
    }

    /** Decrypts into a short-lived cache file for viewing/sharing via FileProvider. */
    fun exportForViewing(storedName: String, originalName: String): File {
        val safe = originalName.replace(Regex("[^A-Za-z0-9._-]"), "_")
        return File(shareDir, safe).apply { writeBytes(read(storedName)) }
    }

    /**
     * Removes temporary shared files. Files younger than [keepYoungerThanMs] are kept: the app goes to
     * the background exactly when the share sheet opens, and WhatsApp/Gmail read the file after that.
     */
    fun clearShareCache(keepYoungerThanMs: Long = SHARE_KEEP_MS) {
        val cutoff = System.currentTimeMillis() - keepYoungerThanMs
        shareDir.listFiles()?.forEach { if (it.lastModified() < cutoff) it.delete() }
    }

    companion object {
        const val MAX_BYTES = 10 * 1024 * 1024
        const val MAX_IMAGE_INPUT_BYTES = 30 * 1024 * 1024
        const val SHARE_KEEP_MS = 30 * 60_000L
    }
}
