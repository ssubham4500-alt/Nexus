package com.example.auth

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import java.security.MessageDigest

data class OrbitAppInfo(
    val name: String,
    val packageName: String,
    val description: String,
    val iconName: String,
    val allowedSignaturesSha256: List<String>
)

data class CallerVerificationResult(
    val isVerified: Boolean,
    val appInfo: OrbitAppInfo?,
    val detectedPackageName: String?,
    val detectedFingerprint: String?,
    val failureReason: String? = null
)

object OrbitAppRegistry {

    // Registered companion applications in the Orbit Connect ecosystem
    val REGISTERED_COMPANIONS = listOf(
        OrbitAppInfo(
            name = "Dino Intelligence",
            packageName = "com.orbitconnect.dino",
            description = "AI chat, vision, and natural voice assistant",
            iconName = "ic_dino",
            allowedSignaturesSha256 = listOf(
                "C4:12:49:1E:34:8C:56:2C:F6:B1:4D:DE:B4:FF:85:55:35:17:32:FB:2C:09:4B:29:16:8C:F8:08:72:55:46:2F"
            )
        ),
        OrbitAppInfo(
            name = "Prime Browser",
            packageName = "com.orbitconnect.primebrowser",
            description = "High-speed privacy web client and bookmark vault",
            iconName = "ic_prime",
            allowedSignaturesSha256 = listOf(
                "C4:12:49:1E:34:8C:56:2C:F6:B1:4D:DE:B4:FF:85:55:35:17:32:FB:2C:09:4B:29:16:8C:F8:08:72:55:46:2F"
            )
        ),
        OrbitAppInfo(
            name = "My Lab",
            packageName = "com.orbitconnect.mylab",
            description = "Personal research notes, knowledge vault & synthesis",
            iconName = "ic_mylab",
            allowedSignaturesSha256 = listOf(
                "C4:12:49:1E:34:8C:56:2C:F6:B1:4D:DE:B4:FF:85:55:35:17:32:FB:2C:09:4B:29:16:8C:F8:08:72:55:46:2F"
            )
        ),
        OrbitAppInfo(
            name = "NEXUS Test Client",
            packageName = "com.shivonex.shivonexsearch",
            description = "NEXUS self-test authentication loop",
            iconName = "ic_nexus",
            allowedSignaturesSha256 = listOf(
                "C4:12:49:1E:34:8C:56:2C:F6:B1:4D:DE:B4:FF:85:55:35:17:32:FB:2C:09:4B:29:16:8C:F8:08:72:55:46:2F"
            )
        )
    )

    /**
     * Cryptographically verifies the calling application using Android PackageManager signing certificates.
     */
    fun verifyCaller(context: Context, callingPackage: String?): CallerVerificationResult {
        if (callingPackage.isNullOrBlank()) {
            return CallerVerificationResult(
                isVerified = false,
                appInfo = null,
                detectedPackageName = null,
                detectedFingerprint = null,
                failureReason = "No calling package detected. Requests must originate via explicit startActivityForResult."
            )
        }

        val registeredApp = REGISTERED_COMPANIONS.find { it.packageName == callingPackage }
            ?: return CallerVerificationResult(
                isVerified = false,
                appInfo = null,
                detectedPackageName = callingPackage,
                detectedFingerprint = null,
                failureReason = "Unregistered application: '$callingPackage' is not an approved Orbit Connect app."
            )

        try {
            val pm = context.packageManager
            val certFingerprint = getSha256Fingerprint(pm, callingPackage)

            val isMatch = registeredApp.allowedSignaturesSha256.any { it.equals(certFingerprint, ignoreCase = true) }

            return if (isMatch) {
                CallerVerificationResult(
                    isVerified = true,
                    appInfo = registeredApp,
                    detectedPackageName = callingPackage,
                    detectedFingerprint = certFingerprint
                )
            } else {
                CallerVerificationResult(
                    isVerified = false,
                    appInfo = registeredApp,
                    detectedPackageName = callingPackage,
                    detectedFingerprint = certFingerprint,
                    failureReason = "Certificate signature mismatch. Security violation: App may be tampered."
                )
            }
        } catch (e: Exception) {
            return CallerVerificationResult(
                isVerified = false,
                appInfo = registeredApp,
                detectedPackageName = callingPackage,
                detectedFingerprint = null,
                failureReason = "Failed to inspect package certificate: ${e.message}"
            )
        }
    }

    private fun getSha256Fingerprint(pm: PackageManager, packageName: String): String {
        val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val info = pm.getPackageInfo(packageName, PackageManager.GET_SIGNING_CERTIFICATES)
            info.signingInfo?.apkContentsSigners
        } else {
            @Suppress("DEPRECATION")
            val info = pm.getPackageInfo(packageName, PackageManager.GET_SIGNATURES)
            @Suppress("DEPRECATION")
            info.signatures
        }

        if (signatures.isNullOrEmpty()) {
            throw IllegalStateException("No signing certificates found for package $packageName")
        }

        val md = MessageDigest.getInstance("SHA-256")
        val digest = md.digest(signatures[0].toByteArray())
        return digest.joinToString(":") { "%02X".format(it) }
    }
}
