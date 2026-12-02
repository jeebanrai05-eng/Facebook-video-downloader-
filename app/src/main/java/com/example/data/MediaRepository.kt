package com.example.data

import com.example.data.local.DownloadDao
import com.example.data.local.DownloadItemEntity
import com.example.data.model.DownloadStatus
import com.example.data.model.InspectedMedia
import com.example.data.model.VideoStreamInfo
import kotlinx.coroutines.flow.Flow
import java.util.UUID

class MediaRepository(private val downloadDao: DownloadDao) {

    val allDownloads: Flow<List<DownloadItemEntity>> = downloadDao.observeAll()
    val activeQueue: Flow<List<DownloadItemEntity>> = downloadDao.observeActiveQueue()
    val completedVideos: Flow<List<DownloadItemEntity>> = downloadDao.observeCompleted()

    suspend fun getById(id: String): DownloadItemEntity? = downloadDao.getById(id)

    suspend fun getPendingItems(): List<DownloadItemEntity> = downloadDao.getPendingItems()

    suspend fun enqueueDownload(
        media: InspectedMedia,
        stream: VideoStreamInfo
    ): DownloadItemEntity {
        val entity = DownloadItemEntity(
            id = UUID.randomUUID().toString(),
            title = media.title,
            author = media.author,
            sourcePageUrl = media.canonicalUrl,
            streamUrl = stream.url,
            thumbnailUrl = media.thumbnailUrl,
            qualityTierName = stream.qualityTier.name,
            isOriginalSource = stream.isOriginalSource,
            width = stream.width,
            height = stream.height,
            fps = stream.fps,
            hdrFormatName = stream.hdrFormat.name,
            colorSpaceLabel = stream.colorSpaceLabel,
            bitDepth = stream.bitDepth,
            videoCodec = stream.videoCodec,
            audioCodec = stream.audioCodec,
            bitrateBps = stream.bitrateBps,
            durationMs = if (stream.durationMs > 0L) stream.durationMs else media.durationMs,
            fileExtension = stream.fileExtension,
            mimeType = stream.mimeType,
            supportsRange = stream.supportsRange,
            eTag = stream.eTag,
            totalBytes = stream.fileSizeBytes,
            downloadedBytes = 0L,
            speedBytesPerSec = 0L,
            etaSeconds = -1L,
            statusName = DownloadStatus.QUEUED.name,
            errorMessage = null,
            partFilePath = null,
            localFilePath = null,
            mediaStoreUri = null,
            sha256Checksum = null,
            integrityVerified = false,
            isTrimmedExport = false,
            createdAtMs = System.currentTimeMillis(),
            completedAtMs = null
        )
        downloadDao.upsert(entity)
        return entity
    }

    suspend fun upsert(entity: DownloadItemEntity) = downloadDao.upsert(entity)

    suspend fun updateProgress(
        id: String,
        downloadedBytes: Long,
        totalBytes: Long,
        speedBytesPerSec: Long,
        etaSeconds: Long,
        status: DownloadStatus
    ) {
        downloadDao.updateProgress(
            id = id,
            downloadedBytes = downloadedBytes,
            totalBytes = totalBytes,
            speedBytesPerSec = speedBytesPerSec,
            etaSeconds = etaSeconds,
            statusName = status.name
        )
    }

    suspend fun updateStatus(id: String, status: DownloadStatus, errorMessage: String? = null) {
        downloadDao.updateStatus(id, status.name, errorMessage)
    }

    suspend fun deleteById(id: String) = downloadDao.deleteById(id)
}
