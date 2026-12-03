package com.example.core

import android.app.RecoverableSecurityException
import android.content.ContentValues
import android.content.Context
import android.content.IntentSender
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

sealed class MediaDeleteResult {
    data object Deleted : MediaDeleteResult()
    data class RequiresUserConsent(val intentSender: IntentSender) : MediaDeleteResult()
    data class Error(val message: String) : MediaDeleteResult()
}

object MediaStoreExporter {

    suspend fun exportVideoToGallery(
        context: Context,
        sourceFile: File,
        displayName: String,
        mimeType: String
    ): Uri? = withContext(Dispatchers.IO) {
        if (!sourceFile.exists() || sourceFile.length() == 0L) return@withContext null

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, displayName)
                put(MediaStore.Video.Media.MIME_TYPE, mimeType.ifBlank { "video/mp4" })
                put(
                    MediaStore.Video.Media.RELATIVE_PATH,
                    "${Environment.DIRECTORY_MOVIES}/FacebookDownloaderPro"
                )
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
            val collection = MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            val uri = resolver.insert(collection, values) ?: return@withContext null
            val copied = runCatching {
                resolver.openOutputStream(uri)?.use { out ->
                    sourceFile.inputStream().use { input ->
                        input.copyTo(out, bufferSize = 64 * 1024)
                    }
                } ?: error("Cannot open MediaStore output stream")
            }
            if (copied.isFailure) {
                runCatching { resolver.delete(uri, null, null) }
                return@withContext null
            }
            val finalizeValues = ContentValues().apply {
                put(MediaStore.Video.Media.IS_PENDING, 0)
            }
            resolver.update(uri, finalizeValues, null, null)
            uri
        } else {
            runCatching {
                FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    sourceFile
                )
            }.getOrNull()
        }
    }

    /**
     * Permanently deletes a video from internal app storage, cached poster thumbnails,
     * and Android's shared Gallery MediaStore so the user never has to delete twice.
     */
    suspend fun deleteMediaFromDevice(
        context: Context,
        itemId: String,
        localFilePath: String?,
        partFilePath: String?,
        mediaStoreUri: String?
    ): MediaDeleteResult = withContext(Dispatchers.IO) {
        // 1. Delete internal cached files and poster thumbnail first.
        partFilePath?.let { path ->
            runCatching { File(path).takeIf { it.exists() }?.delete() }
        }
        localFilePath?.let { path ->
            runCatching { File(path).takeIf { it.exists() }?.delete() }
        }
        runCatching {
            val thumb = File(File(context.filesDir, "thumbnails"), "$itemId.jpg")
            if (thumb.exists()) thumb.delete()
        }

        // 2. Delete the shared MediaStore Gallery entry if it belongs to MediaStore.
        val rawUri = mediaStoreUri?.takeIf { it.isNotBlank() } ?: return@withContext MediaDeleteResult.Deleted
        val parsedUri = runCatching { Uri.parse(rawUri) }.getOrNull() ?: return@withContext MediaDeleteResult.Deleted

        if (parsedUri.scheme != "content") {
            return@withContext MediaDeleteResult.Deleted
        }

        // Android Photo Picker temporary grants cannot be deleted directly via ContentResolver.
        val uriString = parsedUri.toString()
        if (uriString.contains("media/picker", ignoreCase = true)) {
            return@withContext MediaDeleteResult.Deleted
        }

        val resolver = context.contentResolver
        return@withContext try {
            resolver.delete(parsedUri, null, null)
            MediaDeleteResult.Deleted
        } catch (sec: SecurityException) {
            val consentSender: IntentSender? = when {
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.R -> {
                    runCatching {
                        MediaStore.createDeleteRequest(resolver, listOf(parsedUri)).intentSender
                    }.getOrNull()
                }
                Build.VERSION.SDK_INT == Build.VERSION_CODES.Q -> {
                    (sec as? RecoverableSecurityException)?.userAction?.actionIntent?.intentSender
                }
                else -> null
            }
            if (consentSender != null) {
                MediaDeleteResult.RequiresUserConsent(consentSender)
            } else {
                MediaDeleteResult.Error(sec.localizedMessage ?: "Permission required to delete Gallery file")
            }
        } catch (_: IllegalArgumentException) {
            // Entry was already removed outside the app.
            MediaDeleteResult.Deleted
        } catch (err: Exception) {
            MediaDeleteResult.Error(err.localizedMessage ?: "Failed to remove Gallery file")
        }
    }
}
