package com.smartexpense.pro.data.security

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

/**
 * Makes receipt photos small (max 1600 px side, JPEG quality 82) so entries open, back up and
 * share faster. Text on a receipt stays sharp at this size. Non-images and already-small images
 * are left exactly as they are; the original is kept whenever shrinking would not help.
 */
object ImageShrinker {
    const val MAX_SIDE = 1600
    private const val QUALITY = 82
    private const val SKIP_BELOW_BYTES = 350 * 1024

    data class Result(val bytes: ByteArray, val mime: String, val shrunk: Boolean)

    fun shrink(bytes: ByteArray, mime: String): Result {
        if (!mime.startsWith("image/") || mime == "image/gif" || mime == "image/svg+xml" || bytes.size < SKIP_BELOW_BYTES) return Result(bytes, mime, false)
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return Result(bytes, mime, false)
            var sample = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= MAX_SIDE) sample *= 2
            val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
                ?: return Result(bytes, mime, false)
            val scale = MAX_SIDE.toFloat() / maxOf(decoded.width, decoded.height)
            val m = Matrix()
            if (scale < 1f) m.postScale(scale, scale)
            // Camera photos are often stored sideways with an EXIF hint: bake the rotation in
            val rotation = runCatching {
                when (ExifInterface(ByteArrayInputStream(bytes)).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                    ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                    ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                    else -> 0f
                }
            }.getOrDefault(0f)
            if (rotation != 0f) m.postRotate(rotation)
            val out = if (m.isIdentity) decoded else Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, m, true)
            val buf = ByteArrayOutputStream()
            out.compress(Bitmap.CompressFormat.JPEG, QUALITY, buf)
            if (out !== decoded) out.recycle()
            decoded.recycle()
            val small = buf.toByteArray()
            if (small.size < bytes.size) Result(small, "image/jpeg", true) else Result(bytes, mime, false)
        }.getOrDefault(Result(bytes, mime, false))
    }
}
