package com.example.core

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.os.Build
import java.security.MessageDigest

data class AppSigningInfo(
    val sha256Fingerprint: String,
    val sha1Fingerprint: String,
    val isDebugSigned: Boolean
)

data class ArchiveCompatibilityResult(
    val packageMatches: Boolean,
    val signingMatches: Boolean,
    val isInstalledDebugSigned: Boolean,
    val errorReason: String? = null
)

object SigningInfoInspector {

    @Suppress("DEPRECATION")
    fun inspect(context: Context): AppSigningInfo {
        val signatures: Array<Signature> = runCatching {
            val pm = context.packageManager
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
            } else {
                pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES)
            }
            extractSignatures(info)
        }.getOrDefault(emptyArray())

        return buildInfo(signatures)
    }

    @Suppress("DEPRECATION")
    fun verifyArchiveCompatibility(context: Context, apkPath: String): ArchiveCompatibilityResult {
        val installed = inspect(context)
        val pm = context.packageManager
        val archiveInfo: PackageInfo? = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                pm.getPackageArchiveInfo(apkPath, PackageManager.GET_SIGNING_CERTIFICATES)
            } else {
                pm.getPackageArchiveInfo(apkPath, PackageManager.GET_SIGNATURES)
            }
        }.getOrNull()

        if (archiveInfo == null) {
            return ArchiveCompatibilityResult(
                packageMatches = false,
                signingMatches = false,
                isInstalledDebugSigned = installed.isDebugSigned,
                errorReason = "Could not read Android package metadata from the downloaded APK."
            )
        }

        val packageMatches = archiveInfo.packageName == context.packageName
        if (!packageMatches) {
            return ArchiveCompatibilityResult(
                packageMatches = false,
                signingMatches = false,
                isInstalledDebugSigned = installed.isDebugSigned,
                errorReason = "Downloaded APK belongs to a different application ID."
            )
        }

        val archiveInfoFull = buildInfo(extractSignatures(archiveInfo))
        val signingMatches = installed.sha256Fingerprint != "Unavailable" &&
            archiveInfoFull.sha256Fingerprint != "Unavailable" &&
            installed.sha256Fingerprint.equals(archiveInfoFull.sha256Fingerprint, ignoreCase = true)

        return ArchiveCompatibilityResult(
            packageMatches = true,
            signingMatches = signingMatches,
            isInstalledDebugSigned = installed.isDebugSigned
        )
    }

    @Suppress("DEPRECATION")
    private fun extractSignatures(info: PackageInfo?): Array<Signature> {
        if (info == null) return emptyArray()
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val signingInfo = info.signingInfo
            if (signingInfo == null) emptyArray()
            else if (signingInfo.hasMultipleSigners()) signingInfo.apkContentsSigners
            else signingInfo.signingCertificateHistory
        } else {
            info.signatures ?: emptyArray()
        }
    }

    private fun buildInfo(signatures: Array<Signature>): AppSigningInfo {
        val certBytes = signatures.firstOrNull()?.toByteArray()
        if (certBytes == null) {
            return AppSigningInfo(
                sha256Fingerprint = "Unavailable",
                sha1Fingerprint = "Unavailable",
                isDebugSigned = false
            )
        }

        val sha256 = fingerprint(certBytes, "SHA-256")
        val sha1 = fingerprint(certBytes, "SHA-1")
        val subjectHint = runCatching {
            val factory = java.security.cert.CertificateFactory.getInstance("X.509")
            val cert = factory.generateCertificate(certBytes.inputStream()) as? java.security.cert.X509Certificate
            cert?.subjectX500Principal?.name.orEmpty()
        }.getOrDefault("")

        return AppSigningInfo(
            sha256Fingerprint = sha256,
            sha1Fingerprint = sha1,
            isDebugSigned = subjectHint.contains("Android Debug", ignoreCase = true)
        )
    }

    private fun fingerprint(bytes: ByteArray, algorithm: String): String {
        val digest = MessageDigest.getInstance(algorithm).digest(bytes)
        return digest.joinToString(":") { "%02X".format(it) }
    }
}
