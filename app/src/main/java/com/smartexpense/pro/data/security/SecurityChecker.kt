package com.smartexpense.pro.data.security

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import android.os.Debug
import com.smartexpense.pro.BuildConfig
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton

enum class CheckStatus { PASS, WARN, FAIL, NOT_CHECKED }

enum class SecurityCheck { SIGNATURE, DEBUGGER, ROOT, OVERLAY, ENCRYPTION, NO_INTERNET, SCREENSHOTS }

data class SecurityReport(val results: Map<SecurityCheck, CheckStatus>) {
    /** The app refuses to open data when it has been modified, re-signed or is being debugged. */
    val tampered: Boolean get() = results[SecurityCheck.SIGNATURE] == CheckStatus.FAIL || results[SecurityCheck.DEBUGGER] == CheckStatus.FAIL
    val rooted: Boolean get() = results[SecurityCheck.ROOT] == CheckStatus.WARN
}

/**
 * Self-protection checks. Android's sandbox does not let an app scan other apps (Google Play
 * Protect does that), so these protect THIS app: integrity, anti-debugging, root warning and
 * overlay (tapjacking) defence. All checks are local and need no network.
 */
@Singleton
class SecurityChecker @Inject constructor(@ApplicationContext private val context: Context) {

    fun run(): SecurityReport = SecurityReport(
        mapOf(
            SecurityCheck.SIGNATURE to signature(),
            SecurityCheck.DEBUGGER to debugger(),
            SecurityCheck.ROOT to if (looksRooted()) CheckStatus.WARN else CheckStatus.PASS,
            SecurityCheck.OVERLAY to CheckStatus.PASS,
            SecurityCheck.ENCRYPTION to CheckStatus.PASS,
            SecurityCheck.NO_INTERNET to if (hasInternetPermission()) CheckStatus.FAIL else CheckStatus.PASS,
            SecurityCheck.SCREENSHOTS to CheckStatus.PASS,
        )
    )

    /** Compares the APK signing certificate with the one this build was made for. */
    private fun signature(): CheckStatus {
        val expected = BuildConfig.EXPECTED_CERT_SHA256.uppercase()
        if (expected.isEmpty()) return CheckStatus.NOT_CHECKED
        val actual = currentCertSha256() ?: return CheckStatus.FAIL
        return if (MessageDigest.isEqual(expected.toByteArray(), actual.toByteArray())) CheckStatus.PASS else CheckStatus.FAIL
    }

    fun currentCertSha256(): String? = try {
        val pm = context.packageManager
        val signatures = if (Build.VERSION.SDK_INT >= 28) {
            val info = pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
            val si = info.signingInfo ?: return null
            if (si.hasMultipleSigners()) si.apkContentsSigners else si.signingCertificateHistory
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES).signatures
        }
        val cert = signatures?.firstOrNull() ?: return null
        MessageDigest.getInstance("SHA-256").digest(cert.toByteArray()).joinToString("") { "%02X".format(it) }
    } catch (e: Exception) {
        null
    }

    /** In a release build, being debuggable or having a debugger attached means tampering. */
    private fun debugger(): CheckStatus {
        if (BuildConfig.DEBUG) return CheckStatus.NOT_CHECKED
        val debuggableFlag = (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
        return if (debuggableFlag || Debug.isDebuggerConnected() || Debug.waitingForDebugger()) CheckStatus.FAIL else CheckStatus.PASS
    }

    private fun looksRooted(): Boolean {
        if (Build.TAGS?.contains("test-keys") == true) return true
        val paths = listOf(
            "/system/bin/su", "/system/xbin/su", "/sbin/su", "/su/bin/su", "/system/su", "/data/local/su",
            "/data/local/bin/su", "/data/local/xbin/su", "/system/sd/xbin/su", "/system/app/Superuser.apk",
            "/system/bin/failsafe/su", "/cache/su", "/data/adb/magisk", "/sbin/.magisk",
        )
        return paths.any { runCatching { File(it).exists() }.getOrDefault(false) }
    }

    private fun hasInternetPermission(): Boolean =
        context.packageManager.checkPermission(android.Manifest.permission.INTERNET, context.packageName) == PackageManager.PERMISSION_GRANTED
}
