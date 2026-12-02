package com.example.editor

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import com.example.core.FormatUtils
import com.example.core.LocalMediaInspector
import com.example.core.MediaStoreExporter
import com.example.data.local.DownloadItemEntity
import com.example.data.model.DownloadStatus
import com.example.data.model.HdrFormat
import com.example.data.model.QualityTier
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import kotlin.coroutines.resume

data class VideoTimelineInspection(
    val durationMs: Long,
    val width: Int,
    val height: Int,
    val fps: Float,
    val hdrFormat: HdrFormat,
    val frames: List<Bitmap>
)

sealed class TrimExportState {
    data object Idle : TrimExportState()
    data class Exporting(val progress: Float, val statusText: String) : TrimExportState()
    data class Completed(val exportedItem: DownloadItemEntity) : TrimExportState()
    data class Error(val message: String) : TrimExportState()
}

class VideoTrimEngine(private val context: Context) {

    suspend fun extractTimelineFrames(
        uri: Uri,
        frameCount: Int = 10
    ): VideoTimelineInspection = withContext(Dispatchers.IO) {
        val retriever = MediaMetadataRetriever()
        val frames = mutableListOf<Bitmap>()
        var durationMs = 0L
        var width = 0
        var height = 0
        var fps = 0f
        var hdrFormat = HdrFormat.SDR

        try {
            retriever.setDataSource(context, uri)
            durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
            fps = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_CAPTURE_FRAMERATE)?.toFloatOrNull() ?: 0f

            val inspected = LocalMediaInspector.inspectContentUri(context, uri)
            if (inspected != null) {
                hdrFormat = inspected.hdrFormat
                if (width <= 0) width = inspected.width
                if (height <= 0) height = inspected.height
                if (fps <= 0f) fps = inspected.fps
                if (durationMs <= 0L) durationMs = inspected.durationMs
            }

            if (durationMs > 0L) {
                val safeCount = frameCount.coerceIn(4, 16)
                for (i in 0 until safeCount) {
                    val timeUs = (durationMs * 1000L * i) / safeCount
                    val rawFrame = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O_MR1) {
                        retriever.getScaledFrameAtTime(
                            timeUs,
                            MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                            160,
                            96
                        )
                    } else {
                        retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)?.let { bmp ->
                            Bitmap.createScaledBitmap(bmp, 160, 96, true).also {
                                if (it != bmp) bmp.recycle()
                            }
                        }
                    }
                    if (rawFrame != null) {
                        frames += rawFrame
                    }
                }
            }
        } catch (_: Exception) {
        } finally {
            runCatching { retriever.release() }
        }

        VideoTimelineInspection(
            durationMs = durationMs,
            width = width,
            height = height,
            fps = fps,
            hdrFormat = hdrFormat,
            frames = frames
        )
    }

    @OptIn(UnstableApi::class)
    suspend fun trimAndExport(
        sourceUri: Uri,
        sourceTitle: String,
        sourceWidth: Int,
        sourceHeight: Int,
        sourceFps: Float,
        sourceHdr: HdrFormat,
        sourceVideoCodec: String,
        sourceAudioCodec: String,
        startMs: Long,
        endMs: Long,
        onProgress: (Float) -> Unit
    ): Result<DownloadItemEntity> {
        if (endMs <= startMs + 100L) {
            return Result.failure(IllegalArgumentException("Trim selection must be at least 100ms long."))
        }

        val exportsDir = File(context.filesDir, "exports").apply { mkdirs() }
        val exportId = UUID.randomUUID().toString()
        val safeName = "${FormatUtils.sanitizeFileName(sourceTitle)}_trim_${exportId.take(6)}.mp4"
        val outputFile = File(exportsDir, safeName)
        if (outputFile.exists()) outputFile.delete()

        val exportResult: Result<Unit> = withContext(Dispatchers.Main.immediate) {
            suspendCancellableCoroutine { cont ->
                var activeTransformer: Transformer? = null
                val listener = object : Transformer.Listener {
                    override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                        if (cont.isActive) cont.resume(Result.success(Unit))
                    }

                    override fun onError(
                        composition: Composition,
                        exportResult: ExportResult,
                        exportException: ExportException
                    ) {
                        if (cont.isActive) cont.resume(Result.failure(exportException))
                    }
                }

                val transformer = Transformer.Builder(context)
                    .setLooper(Looper.getMainLooper())
                    .addListener(listener)
                    .build()
                activeTransformer = transformer

                val clippedMediaItem = MediaItem.Builder()
                    .setUri(sourceUri)
                    .setClippingConfiguration(
                        MediaItem.ClippingConfiguration.Builder()
                            .setStartPositionMs(startMs)
                            .setEndPositionMs(endMs)
                            .build()
                    )
                    .build()

                val editedItem = EditedMediaItem.Builder(clippedMediaItem).build()
                val composition = Composition.Builder(EditedMediaItemSequence(editedItem))
                    .setHdrMode(Composition.HDR_MODE_KEEP_HDR)
                    .build()

                transformer.start(composition, outputFile.absolutePath)

                // Poll progress smoothly on main looper while coroutine is active
                val handler = android.os.Handler(Looper.getMainLooper())
                val holder = ProgressHolder()
                val poller = object : Runnable {
                    override fun run() {
                        if (!cont.isActive) return
                        val state = activeTransformer?.getProgress(holder)
                        if (state == Transformer.PROGRESS_STATE_AVAILABLE) {
                            onProgress((holder.progress / 100f).coerceIn(0f, 0.99f))
                        }
                        handler.postDelayed(this, 100L)
                    }
                }
                handler.postDelayed(poller, 100L)

                cont.invokeOnCancellation {
                    handler.removeCallbacks(poller)
                    activeTransformer?.cancel()
                    runCatching { outputFile.delete() }
                }
            }
        }

        if (exportResult.isFailure) {
            return Result.failure(exportResult.exceptionOrNull() ?: IllegalStateException("Trim export failed"))
        }

        return withContext(Dispatchers.IO) {
            val (outW, outH, outFps) = LocalMediaInspector.inspectLocalFileMetadata(outputFile)
            val finalW = if (outW > 0) outW else sourceWidth
            val finalH = if (outH > 0) outH else sourceHeight
            val finalFps = if (outFps > 0f) outFps else sourceFps
            val sha = LocalMediaInspector.computeFileSha256(outputFile)
            val galleryUri = MediaStoreExporter.exportVideoToGallery(
                context = context,
                sourceFile = outputFile,
                displayName = safeName,
                mimeType = "video/mp4"
            )
            val posterPath = LocalMediaInspector.extractAndSavePosterThumbnail(
                context = context,
                id = exportId,
                localFilePath = outputFile.absolutePath,
                contentUri = galleryUri
            )
            val now = System.currentTimeMillis()
            val trimmedDuration = (endMs - startMs).coerceAtLeast(0L)
            val fileSize = outputFile.length()

            Result.success(
                DownloadItemEntity(
                    id = exportId,
                    title = "$sourceTitle (Trimmed)",
                    author = "Lossless Trim • No Watermark",
                    sourcePageUrl = sourceUri.toString(),
                    streamUrl = sourceUri.toString(),
                    thumbnailUrl = posterPath,
                    qualityTierName = QualityTier.fromDimensions(finalW, finalH).name,
                    isOriginalSource = true,
                    width = finalW,
                    height = finalH,
                    fps = finalFps,
                    hdrFormatName = sourceHdr.name,
                    colorSpaceLabel = sourceHdr.detailLabel,
                    bitDepth = if (sourceHdr.isHdr) 10 else 8,
                    videoCodec = sourceVideoCodec,
                    audioCodec = sourceAudioCodec,
                    bitrateBps = if (trimmedDuration > 0L) (fileSize * 8L * 1000L) / trimmedDuration else 0L,
                    durationMs = trimmedDuration,
                    fileExtension = "mp4",
                    mimeType = "video/mp4",
                    supportsRange = false,
                    eTag = null,
                    totalBytes = fileSize,
                    downloadedBytes = fileSize,
                    speedBytesPerSec = 0L,
                    etaSeconds = 0L,
                    statusName = DownloadStatus.COMPLETED.name,
                    errorMessage = null,
                    partFilePath = null,
                    localFilePath = outputFile.absolutePath,
                    mediaStoreUri = galleryUri?.toString(),
                    sha256Checksum = sha,
                    integrityVerified = sha != null && fileSize > 0L,
                    isTrimmedExport = true,
                    createdAtMs = now,
                    completedAtMs = now
                )
            )
        }
    }
}
