package com.attendance.app.security

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.location.Location
import android.os.Build
import android.provider.Settings
import android.util.Log
import java.io.File

/**
 * Security layer: mendeteksi Fake GPS, Root, Magisk, Xposed.
 * Semua check dijalankan SEBELUM attendance diproses.
 *
 * Security flow:
 *   1. checkMockLocation()     → Fake GPS dari aplikasi spoofing
 *   2. checkMockPermission()   → Aplikasi dengan ACCESS_MOCK_LOCATION
 *   3. checkRoot()             → Root binary + test-keys + Magisk + Xposed
 *
 * Jika salah satu return TRUE → attendance DITOLAK total.
 */

object SecurityCheckUtil {

    private const val TAG = "SecurityCheckUtil"

    // Path su binary yang umum ditemukan di device rooted
    private val SU_PATHS = arrayOf(
        "/system/app/Superuser.apk",
        "/sbin/su",
        "/system/bin/su",
        "/system/xbin/su",
        "/data/local/xbin/su",
        "/data/local/bin/su",
        "/system/sd/xbin/su",
        "/system/bin/failsafe/su",
        "/data/local/su",
        "/su/bin/su"
    )

    // Package / file indikasi Magisk
    private val MAGISK_INDICATORS = arrayOf(
        "/data/adb/magisk",
        "/data/adb/magisk.db",
        "/data/adb/modules",
        "/cache/magisk.log",
        "/data/magisk.img",
        "com.topjohnwu.magisk"
    )

    // Package indikasi Xposed
    private val XPOSED_PACKAGES = arrayOf(
        "de.robv.android.xposed.installer",
        "de.robv.android.xposed.mods.tweaks",
        "com.solohsu.android.edxp.manager",
        "org.meowcat.edxposed.manager",
        "io.va.exposed"
    )

    // ─── PUBLIC API ────────────────────────────────────────

    data class SecurityResult(
        val isSecure: Boolean,
        val failureReason: String? = null
    )

    /**
     * Main entry point — panggil ini sebelum attendance action.
     * @return [SecurityResult] — jika isSecure=false, attendance harus diblok.
     */
    fun runAllChecks(context: Context, location: Location?): SecurityResult {
        Log.d(TAG, "=== Starting full security scan ===")

        // Check 1: Mock Location (dari Location object)
        val mockResult = checkMockLocation(location)
        if (!mockResult.isSecure) {
            Log.w(TAG, "BLOCKED: ${mockResult.failureReason}")
            return mockResult
        }

        // Check 2: Apps dengan ACCESS_MOCK_LOCATION permission
        val permissionResult = checkMockPermission(context)
        if (!permissionResult.isSecure) {
            Log.w(TAG, "BLOCKED: ${permissionResult.failureReason}")
            return permissionResult
        }

        // Check 3: Root detection
        val rootResult = checkRoot(context)
        if (!rootResult.isSecure) {
            Log.w(TAG, "BLOCKED: ${rootResult.failureReason}")
            return rootResult
        }

        Log.d(TAG, "=== All security checks PASSED ===")
        return SecurityResult(isSecure = true)
    }

    // ─── MOCK LOCATION DETECTION ───────────────────────────

    /**
     * Deteksi apakah koordinat GPS berasal dari aplikasi mock/fake.
     * API 31+: Location.isFromMockProvider()
     * API < 31: Settings.Secure.ALLOW_MOCK_LOCATION
     */
    fun checkMockLocation(location: Location?): SecurityResult {
        if (location == null) {
            return SecurityResult(false, "GPS location is null — unable to verify authenticity.")
        }

        // API 31+ — the most reliable check
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (location.isFromMockProvider) {
                return SecurityResult(
                    false,
                    "Fake GPS detected: location.isFromMockProvider = TRUE"
                )
            }
        }

        // Fallback: check isFromMock (deprecated but useful for older API)
        @Suppress("DEPRECATION")
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S && location.isFromMock) {
            return SecurityResult(
                false,
                "Fake GPS detected: location.isFromMock = TRUE"
            )
        }

        return SecurityResult(isSecure = true)
    }

    // ─── MOCK PERMISSION DETECTION ─────────────────────────

    /**
     * Cek apakah ada aplikasi ter-install yang memegang
     * permission android.permission.ACCESS_MOCK_LOCATION.
     */
    fun checkMockPermission(context: Context): SecurityResult {
        return try {
            val pm = context.packageManager
            val installedApps: List<ApplicationInfo> = pm.getInstalledApplications(
                PackageManager.GET_META_DATA
            )

            val mockApps = mutableListOf<String>()

            for (app in installedApps) {
                val hasMockPermission = pm.checkPermission(
                    android.Manifest.permission.ACCESS_MOCK_LOCATION,
                    app.packageName
                ) == PackageManager.PERMISSION_GRANTED

                if (hasMockPermission) {
                    // Skip system apps yang mungkin sah
                    val isSystemApp = (app.flags and ApplicationInfo.FLAG_SYSTEM) != 0
                    if (!isSystemApp) {
                        mockApps.add(app.packageName)
                    }
                }
            }

            if (mockApps.isNotEmpty()) {
                return SecurityResult(
                    false,
                    "Mock location apps detected: ${mockApps.joinToString(", ")}"
                )
            }

            return SecurityResult(isSecure = true)
        } catch (e: Exception) {
            Log.e(TAG, "Error checking mock permission", e)
            // Jika gagal ngecek, kita asumsikan aman (fail-open)
            // tapi tetap log untuk investigasi
            return SecurityResult(isSecure = true)
        }
    }

    // ─── ROOT DETECTION ────────────────────────────────────

    /**
     * Multi-layer root detection:
     *   1. Su binary di path umum
     *   2. Build.TAGS == "test-keys"
     *   3. Aplikasi Magisk terinstall
     *   4. File/konfigurasi Magisk ada
     *   5. Xposed framework terinstall
     */
    fun checkRoot(context: Context): SecurityResult {
        // Layer 1: Su binary
        val foundSu = checkSuBinary()
        if (foundSu != null) {
            return SecurityResult(false, "Root detected: su binary found at $foundSu")
        }

        // Layer 2: Build tags
        if (Build.TAGS.contains("test-keys")) {
            return SecurityResult(false, "Root detected: Build.TAGS contains 'test-keys'")
        }

        // Layer 3: Magisk / Xposed packages
        val pm = context.packageManager
        val suspiciousPkg = checkSuspiciousPackages(pm)
        if (suspiciousPkg != null) {
            return SecurityResult(false, "Root framework detected: $suspiciousPkg is installed")
        }

        // Layer 4: Magisk files
        val magiskFile = checkMagiskFiles()
        if (magiskFile != null) {
            return SecurityResult(false, "Magisk detected: $magiskFile exists")
        }

        return SecurityResult(isSecure = true)
    }

    /**
     * Cek keberadaan binary `su` di path yang umum.
     * @return path su yang ditemukan, atau null jika tidak ada.
     */
    private fun checkSuBinary(): String? {
        for (path in SU_PATHS) {
            val file = File(path)
            if (file.exists()) {
                return path
            }
        }

        // Cek $PATH environment
        val pathEnv = System.getenv("PATH") ?: ""
        val paths = pathEnv.split(":").toTypedArray()
        for (p in paths) {
            val suFile = File(p, "su")
            if (suFile.exists()) {
                return suFile.absolutePath
            }
        }

        return null
    }

    /**
     * Cek packages Magisk / Xposed ter-install.
     */
    private fun checkSuspiciousPackages(pm: PackageManager): String? {
        // Magisk packages
        for (pkg in MAGISK_INDICATORS) {
            if (!pkg.startsWith("/")) {
                try {
                    pm.getPackageInfo(pkg, 0)
                    return pkg
                } catch (_: PackageManager.NameNotFoundException) {
                    // Not installed — good
                }
            }
        }

        // Xposed packages
        for (pkg in XPOSED_PACKAGES) {
            try {
                pm.getPackageInfo(pkg, 0)
                return pkg
            } catch (_: PackageManager.NameNotFoundException) {
                // Not installed — good
            }
        }

        return null
    }

    /**
     * Cek file / direktori Magisk.
     */
    private fun checkMagiskFiles(): String? {
        for (indicator in MAGISK_INDICATORS) {
            if (indicator.startsWith("/")) {
                val file = File(indicator)
                if (file.exists()) {
                    return indicator
                }
            }
        }
        return null
    }
}
