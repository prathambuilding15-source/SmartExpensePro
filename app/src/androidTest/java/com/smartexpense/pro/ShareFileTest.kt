package com.smartexpense.pro

import androidx.core.content.FileProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.smartexpense.pro.export.Cell
import com.smartexpense.pro.export.PdfExporter
import com.smartexpense.pro.export.ReportTable
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** The shared report must still exist and be readable after the app goes to the background (share sheet open). */
@RunWith(AndroidJUnit4::class)
class ShareFileTest {
    private val env = TestEnv()
    @After fun tearDown() = env.close()

    @Test fun sharedReportSurvivesBackgroundAndIsReadable() {
        val dir = File(env.ctx.cacheDir, "shared").apply { mkdirs() }
        val f = File(dir, "SmartExpense_test.pdf")
        f.outputStream().use { PdfExporter.write(ReportTable("Test", "Today", listOf("A", "B"), listOf(listOf(Cell.Text("x"), Cell.Text("1")))), "Biz", "Generated", it) }
        val old = File(dir, "old_receipt.jpg").apply { writeBytes(ByteArray(10)); setLastModified(System.currentTimeMillis() - 2 * 60 * 60_000L) }

        env.store.clearShareCache() // what happens in onStop when the share sheet opens

        assertTrue("fresh shared file must be kept", f.exists())
        assertFalse("old decrypted files are still cleaned up", old.exists())
        val uri = FileProvider.getUriForFile(env.ctx, env.ctx.packageName + ".fileprovider", f)
        val bytes = env.ctx.contentResolver.openInputStream(uri)!!.use { it.readBytes() }
        assertTrue("PDF readable through the share link", bytes.size > 500 && String(bytes, 0, 4) == "%PDF")
    }
}
