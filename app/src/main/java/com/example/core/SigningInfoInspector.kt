package com.example.core

import android.content.Context
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.os.Build
import java.security.MessageDigest

data class AppSigningInfo(
    val sha256Fingerprint: String,
    val sha1Fingerprint: String,
    val isDebugSigned: Boolean
)

object SigningInfoInspector {

    @Suppress("DEPRECATION")
    fun inspect(context: Context): AppSigningInfo {
        val signatures: Array<Signature> = runCatching {
            val pm = context.packageManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val info = pm.getPackageInfo(
                    context.packageName,
                    PackageManager.GET_SIGNING_CERTIFICATES
                )
                val signingInfo = info.signingInfo
                if (signingInfo == null) emptyArray()
                else if (signingInfo.hasMultipleSigners()) signingInfo.apkContentsSigners
                else signingInfo.signingCertificateHistory
            } else {
                pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES).signatures
                    ?: emptyArray()
            }
        }.getOrDefault(emptyArray())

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
