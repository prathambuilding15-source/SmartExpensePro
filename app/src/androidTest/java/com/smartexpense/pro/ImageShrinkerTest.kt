package com.smartexpense.pro

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.smartexpense.pro.data.security.ImageShrinker
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream
import kotlin.random.Random

@RunWith(AndroidJUnit4::class)
class ImageShrinkerTest {
    private fun photo(w: Int, h: Int): ByteArray {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp); val p = Paint()
        val rnd = Random(7)
        repeat(4000) { p.color = Color.rgb(rnd.nextInt(256), rnd.nextInt(256), rnd.nextInt(256)); c.drawCircle(rnd.nextFloat() * w, rnd.nextFloat() * h, 20f + rnd.nextFloat() * 60f, p) }
        return ByteArrayOutputStream().also { bmp.compress(Bitmap.CompressFormat.JPEG, 98, it) }.toByteArray()
    }

    @Test fun bigPhotoIsShrunkAndStillAnImage() {
        val big = photo(4000, 3000)
        val r = ImageShrinker.shrink(big, "image/jpeg")
        assertTrue(r.shrunk)
        assertTrue("smaller: ${big.size} -> ${r.bytes.size}", r.bytes.size < big.size / 2)
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(r.bytes, 0, r.bytes.size, o)
        assertEquals(ImageShrinker.MAX_SIDE, maxOf(o.outWidth, o.outHeight))
        assertEquals(4f / 3f, o.outWidth.toFloat() / o.outHeight, 0.01f) // shape kept
    }

    @Test fun pdfAndSmallFilesUntouched() {
        val pdf = "%PDF-1.4 receipt".toByteArray() + ByteArray(500_000)
        assertArrayEquals(pdf, ImageShrinker.shrink(pdf, "application/pdf").bytes)
        val small = photo(300, 200)
        assertArrayEquals(small, ImageShrinker.shrink(small, "image/jpeg").bytes)
    }
}
