package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.data.model.DownloadStatus
import com.example.data.model.HdrFormat
import com.example.data.model.QualityTier

@Entity(tableName = "downloads")
data class DownloadItemEntity(
    @PrimaryKey val id: String,
    val title: String,
    val author: String,
    val sourcePageUrl: String,
    val streamUrl: String,
    val thumbnailUrl: String?,
    val qualityTierName: String,
    val isOriginalSource: Boolean,
    val width: Int,
    val height: Int,
    val fps: Float,
    val hdrFormatName: String,
    val colorSpaceLabel: String,
    val bitDepth: Int,
    val videoCodec: String,
    val audioCodec: String,
    val bitrateBps: Long,
    val durationMs: Long,
    val fileExtension: String,
    val mimeType: String,
    val supportsRange: Boolean,
    val eTag: String?,
    val totalBytes: Long,
    val downloadedBytes: Long,
    val speedBytesPerSec: Long,
    val etaSeconds: Long,
    val statusName: String,
    val errorMessage: String?,
    val partFilePath: String?,
    val localFilePath: String?,
    val mediaStoreUri: String?,
    val sha256Checksum: String?,
    val integrityVerified: Boolean,
    val isTrimmedExport: Boolean,
    val createdAtMs: Long,
    val completedAtMs: Long?
) {
    val status: DownloadStatus
        get() = runCatching { DownloadStatus.valueOf(statusName) }.getOrDefault(DownloadStatus.QUEUED)

    val qualityTier: QualityTier
        get() = runCatching { QualityTier.valueOf(qualityTierName) }.getOrDefault(QualityTier.ORIGINAL)

    val hdrFormat: HdrFormat
        get() = runCatching { HdrFormat.valueOf(hdrFormatName) }.getOrDefault(HdrFormat.SDR)

    val progressFraction: Float
        get() = when {
            status == DownloadStatus.COMPLETED -> 1f
            totalBytes > 0L -> (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
            else -> 0f
        }
}
