package com.example.core

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.content.FileProvider
import com.example.data.local.DownloadItemEntity
import java.io.File

enum class SocialShareTarget(
    val displayName: String,
    val packages: List<String>
) {
    FACEBOOK(
        displayName = "Facebook",
        packages = listOf("com.facebook.katana", "com.facebook.lite")
    ),
    TIKTOK(
        displayName = "TikTok",
        packages = listOf(
            "com.zhiliaoapp.musically",
            "com.ss.android.ugc.trill",
            "com.zhiliaoapp.musically.go"
        )
    )
}

sealed class SocialShareOutcome {
    data class LaunchedDirect(val appName: String) : SocialShareOutcome()
    data class LaunchedChooserFallback(val missingAppName: String) : SocialShareOutcome()
    data class Failed(val reason: String) : SocialShareOutcome()
}

object SocialShareHelper {

    fun resolveShareUri(context: Context, item: DownloadItemEntity): Uri? {
        item.localFilePath?.let { path ->
            val file = File(path)
            if (file.exists() && file.length() > 0L) {
                runCatching {
                    FileProvider.getUriForFile(
                        context,
                        "${context.packageName}.fileprovider",
                        file
                    )
                }.getOrNull()?.let { return it }
            }
        }
        return item.mediaStoreUri?.takeIf { it.isNotBlank() }?.let { raw ->
            runCatching { Uri.parse(raw) }.getOrNull()
        }
    }

    fun shareToTargetApp(
        context: Context,
        item: DownloadItemEntity,
        target: SocialShareTarget
    ): SocialShareOutcome {
        val shareUri = resolveShareUri(context, item)
            ?: return SocialShareOutcome.Failed("Video file is no longer available on device.")
        val mime = item.mimeType.ifBlank { "video/mp4" }

        val installedPkg = findInstalledPackage(context, target.packages)
        if (installedPkg != null) {
            val directIntent = buildVideoSendIntent(shareUri, mime, item.title).apply {
                setPackage(installedPkg)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val launched = runCatching {
                context.startActivity(directIntent)
            }.isSuccess
            if (launched) {
                return SocialShareOutcome.LaunchedDirect(target.displayName)
            }
        }

        // Graceful fallback to Android Share Sheet if target app is not installed
        val fallbackChooser = Intent.createChooser(
            buildVideoSendIntent(shareUri, mime, item.title),
            "Post video to ${target.displayName}"
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(fallbackChooser)
            SocialShareOutcome.LaunchedChooserFallback(target.displayName)
        }.getOrElse { err ->
            SocialShareOutcome.Failed(err.localizedMessage ?: "Unable to share video")
        }
    }

    fun shareViaSystemSheet(context: Context, item: DownloadItemEntity): SocialShareOutcome {
        val shareUri = resolveShareUri(context, item)
            ?: return SocialShareOutcome.Failed("Video file is no longer available on device.")
        val mime = item.mimeType.ifBlank { "video/mp4" }
        val chooser = Intent.createChooser(
            buildVideoSendIntent(shareUri, mime, item.title),
            "Share Video"
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(chooser)
            SocialShareOutcome.LaunchedDirect("Share Sheet")
        }.getOrElse { err ->
            SocialShareOutcome.Failed(err.localizedMessage ?: "Unable to open Share Sheet")
        }
    }

    private fun buildVideoSendIntent(uri: Uri, mime: String, title: String): Intent {
        return Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            if (title.isNotBlank()) {
                putExtra(Intent.EXTRA_SUBJECT, title)
            }
            clipData = ClipData.newRawUri("", uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    private fun findInstalledPackage(context: Context, candidates: List<String>): String? {
        val pm = context.packageManager
        for (pkg in candidates) {
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "video/mp4"
                setPackage(pkg)
            }
            val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.resolveActivity(intent, PackageManager.ResolveInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION")
                pm.resolveActivity(intent, 0)
            }
            if (resolved != null) return pkg
        }
        return null
    }
}
