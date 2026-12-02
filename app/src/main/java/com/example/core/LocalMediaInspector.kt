package com.example.core

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import com.example.data.local.DownloadItemEntity
import com.example.data.model.DownloadStatus
import com.example.data.model.HdrFormat
import com.example.data.model.QualityTier
import com.example.network.VideoStreamExtractor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.UUID

object LocalMediaInspector {

    suspend fun inspectContentUri(context: Context, uri: Uri): DownloadItemEntity? = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        var displayName = "Imported Video"
        var sizeBytes = 0L

        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (nameIdx >= 0) displayName = cursor.getString(nameIdx) ?: displayName
                if (sizeIdx >= 0) sizeBytes = cursor.getLong(sizeIdx)
            }
        }

        val mime = resolver.getType(uri) ?: "video/mp4"
        val ext = displayName.substringAfterLast('.', "").lowercase()
            .ifBlank { VideoStreamExtractor.detectExtension(mime, uri.toString()) }

        var width = 0
        var height = 0
        var fps = 0f
        var bitrate = 0L
        var durationMs = 0L
        var videoMime = MediaFormat.MIMETYPE_VIDEO_AVC
        var audioMime: String? = null
        var hdrFormat = HdrFormat.SDR
        var colorLabel = "SDR (Rec.709)"

        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(context, uri, null)
            for (i in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(i)
                val trackMime = format.getString(MediaFormat.KEY_MIME).orEmpty()
                if (trackMime.startsWith("video/")) {
                    videoMime = trackMime
                    if (format.containsKey(MediaFormat.KEY_WIDTH)) width = format.getInteger(MediaFormat.KEY_WIDTH)
                    if (format.containsKey(MediaFormat.KEY_HEIGHT)) height = format.getInteger(MediaFormat.KEY_HEIGHT)
                    if (format.containsKey(MediaFormat.KEY_FRAME_RATE)) {
                        fps = runCatching { format.getFloat(MediaFormat.KEY_FRAME_RATE) }
                            .getOrElse { format.getInteger(MediaFormat.KEY_FRAME_RATE).toFloat() }
                    }
                    if (format.containsKey(MediaFormat.KEY_BIT_RATE)) {
                        bitrate = format.getInteger(MediaFormat.KEY_BIT_RATE).toLong()
                    }
                    if (format.containsKey(MediaFormat.KEY_DURATION)) {
                        durationMs = format.getLong(MediaFormat.KEY_DURATION) / 1000L
                    }
                    val ct = if (format.containsKey(MediaFormat.KEY_COLOR_TRANSFER)) format.getInteger(MediaFormat.KEY_COLOR_TRANSFER) else -1
                    val cs = if (format.containsKey(MediaFormat.KEY_COLOR_STANDARD)) format.getInteger(MediaFormat.KEY_COLOR_STANDARD) else -1
                    val profile = if (format.containsKey(MediaFormat.KEY_PROFILE)) format.getInteger(MediaFormat.KEY_PROFILE) else -1
                    hdrFormat = VideoStreamExtractor.detectHdrFromFormat(trackMime, ct, cs, profile)
                    colorLabel = VideoStreamExtractor.buildColorSpaceLabel(hdrFormat, cs, ct)
                } else if (trackMime.startsWith("audio/") && audioMime == null) {
                    audioMime = trackMime
                }
            }
        } catch (_: Exception) {
        } finally {
            runCatching { extractor.release() }
        }

        if (width <= 0 || height <= 0 || durationMs <= 0L) {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context, uri)
                if (width <= 0) width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
                if (height <= 0) height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
                if (durationMs <= 0L) durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                if (bitrate <= 0L) bitrate = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)?.toLongOrNull() ?: 0L
                if (fps <= 0f) fps = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_CAPTURE_FRAMERATE)?.toFloatOrNull() ?: 0f
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && !hdrFormat.isHdr) {
                    val ct = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_COLOR_TRANSFER)?.toIntOrNull() ?: -1
                    val cs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_COLOR_STANDARD)?.toIntOrNull() ?: -1
                    val detected = VideoStreamExtractor.detectHdrFromFormat(videoMime, ct, cs, -1)
                    if (detected.isHdr) {
                        hdrFormat = detected
                        colorLabel = VideoStreamExtractor.buildColorSpaceLabel(detected, cs, ct)
                    }
                }
            } catch (_: Exception) {
            } finally {
                runCatching { retriever.release() }
            }
        }

        if (durationMs <= 0L && width <= 0) return@withContext null

        val tier = QualityTier.fromDimensions(width, height)
        val sha = computeUriSha256(context, uri)
        val now = System.currentTimeMillis()
        val itemId = UUID.randomUUID().toString()
        val posterPath = extractAndSavePosterThumbnail(
            context = context,
            id = itemId,
            localFilePath = null,
            contentUri = uri
        )

        DownloadItemEntity(
            id = itemId,
            title = displayName.substringBeforeLast('.').ifBlank { "Device Video" },
            author = "Device Gallery",
            sourcePageUrl = uri.toString(),
            streamUrl = uri.toString(),
            thumbnailUrl = posterPath,
            qualityTierName = tier.name,
            isOriginalSource = true,
            width = width,
            height = height,
            fps = fps,
            hdrFormatName = hdrFormat.name,
            colorSpaceLabel = colorLabel,
            bitDepth = if (hdrFormat.isHdr) 10 else 8,
            videoCodec = VideoStreamExtractor.readableVideoCodec(videoMime, null),
            audioCodec = VideoStreamExtractor.readableAudioCodec(audioMime),
            bitrateBps = bitrate,
            durationMs = durationMs,
            fileExtension = ext,
            mimeType = mime,
            supportsRange = false,
            eTag = null,
            totalBytes = sizeBytes,
            downloadedBytes = sizeBytes,
            speedBytesPerSec = 0L,
            etaSeconds = 0L,
            statusName = DownloadStatus.COMPLETED.name,
            errorMessage = null,
            partFilePath = null,
            localFilePath = null,
            mediaStoreUri = uri.toString(),
            sha256Checksum = sha,
            integrityVerified = sha != null,
            isTrimmedExport = false,
            createdAtMs = now,
            completedAtMs = now
        )
    }

    fun inspectLocalFileMetadata(file: File): Triple<Int, Int, Float> {
        val extractor = MediaExtractor()
        var w = 0
        var h = 0
        var fps = 0f
        try {
            extractor.setDataSource(file.absolutePath)
            for (i in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(i)
                val mime = format.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("video/")) {
                    if (format.containsKey(MediaFormat.KEY_WIDTH)) w = format.getInteger(MediaFormat.KEY_WIDTH)
                    if (format.containsKey(MediaFormat.KEY_HEIGHT)) h = format.getInteger(MediaFormat.KEY_HEIGHT)
                    if (format.containsKey(MediaFormat.KEY_FRAME_RATE)) {
                        fps = runCatching { format.getFloat(MediaFormat.KEY_FRAME_RATE) }
                            .getOrElse { format.getInteger(MediaFormat.KEY_FRAME_RATE).toFloat() }
                    }
                    break
                }
            }
        } catch (_: Exception) {
        } finally {
            runCatching { extractor.release() }
        }
        return Triple(w, h, fps)
    }

    fun computeFileSha256(file: File): String? {
        return runCatching {
            val digest = MessageDigest.getInstance("SHA-256")
            file.inputStream().use { input ->
                val buf = ByteArray(64 * 1024)
                while (true) {
                    val read = input.read(buf)
                    if (read <= 0) break
                    digest.update(buf, 0, read)
                }
            }
            digest.digest().joinToString("") { "%02x".format(it) }
        }.getOrNull()
    }

    fun extractAndSavePosterThumbnail(
        context: Context,
        id: String,
        localFilePath: String?,
        contentUri: Uri?
    ): String? {
        val thumbsDir = File(context.filesDir, "thumbnails").apply { mkdirs() }
        val outFile = File(thumbsDir, "$id.jpg")
        if (outFile.exists() && outFile.length() > 0L) {
            return outFile.absolutePath
        }

        val retriever = MediaMetadataRetriever()
        var bitmap: Bitmap? = null
        try {
            val file = localFilePath?.let { File(it) }?.takeIf { it.exists() && it.length() > 0L }
            when {
                file != null -> retriever.setDataSource(file.absolutePath)
                contentUri != null -> retriever.setDataSource(context, contentUri)
                else -> return null
            }

            val sampleTimes = longArrayOf(1_000_000L, 250_000L, 0L)
            for (timeUs in sampleTimes) {
                bitmap = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                    retriever.getScaledFrameAtTime(
                        timeUs,
                        MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                        720,
                        720
                    )
                } else {
                    retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                }
                if (bitmap != null) break
            }

            val finalBitmap = bitmap ?: return null
            FileOutputStream(outFile).use { fos ->
                finalBitmap.compress(Bitmap.CompressFormat.JPEG, 88, fos)
                fos.flush()
            }
            return outFile.takeIf { it.exists() && it.length() > 0L }?.absolutePath
        } catch (_: Exception) {
            return null
        } finally {
            runCatching { bitmap?.recycle() }
            runCatching { retriever.release() }
        }
    }

    private fun computeUriSha256(context: Context, uri: Uri): String? {
        return runCatching {
            val digest = MessageDigest.getInstance("SHA-256")
            context.contentResolver.openInputStream(uri)?.use { input ->
                val buf = ByteArray(64 * 1024)
                while (true) {
                    val read = input.read(buf)
                    if (read <= 0) break
                    digest.update(buf, 0, read)
                }
            } ?: return null
            digest.digest().joinToString("") { "%02x".format(it) }
        }.getOrNull()
    }
}
