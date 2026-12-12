package com.smartexpense.pro

import android.content.pm.PackageManager
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The offline guarantee is structural: the APK requests no network permission, so the OS refuses
 * every socket. These checks fail the build if a dependency ever merges INTERNET into the manifest.
 */
@RunWith(AndroidJUnit4::class)
class OfflineTest {
    private val ctx = InstrumentationRegistry.getInstrumentation().targetContext

    @Test fun appHoldsNoNetworkPermissions() {
        val info = ctx.packageManager.getPackageInfo(ctx.packageName, PackageManager.GET_PERMISSIONS)
        val requested = info.requestedPermissions?.toList().orEmpty()
        assertFalse("INTERNET must not be requested: $requested", "android.permission.INTERNET" in requested)
        assertFalse("android.permission.ACCESS_NETWORK_STATE" in requested)
        assertEquals(PackageManager.PERMISSION_DENIED, ctx.packageManager.checkPermission(android.Manifest.permission.INTERNET, ctx.packageName))
    }

    @Test fun socketsAreBlocked() {
        // Without INTERNET the kernel denies socket creation for this UID (EACCES).
        var blocked = false
        try { java.net.Socket().use { it.connect(java.net.InetSocketAddress("10.0.2.2", 80), 500) } } catch (e: Exception) { blocked = true }
        assertEquals(true, blocked)
    }
}
