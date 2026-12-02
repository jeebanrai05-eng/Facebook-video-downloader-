package com.example.data.model

import kotlin.math.min

enum class QualityTier(val displayName: String, val sortWeight: Int) {
    ORIGINAL("Original Quality", 100),
    UHD_8K("8K UHD", 90),
    UHD_4K("4K UHD", 80),
    QHD_2K("2K QHD", 70),
    FHD_1080P("1080p Full HD", 60),
    HD_720P("720p HD", 50),
    SD_480P("480p", 40),
    SD_360P("360p", 30),
    SD_240P("240p", 20),
    SD_144P("144p", 10);

    companion object {
        /**
         * Strictly classifies quality from actual decoded pixel dimensions (short edge).
         * Never upscales or fakes a higher tier.
         */
        fun fromDimensions(width: Int, height: Int): QualityTier {
            if (width <= 0 || height <= 0) return ORIGINAL
            val shortEdge = min(width, height)
            val longEdge = maxOf(width, height)
            return when {
                shortEdge >= 4320 || longEdge >= 7680 -> UHD_8K
                shortEdge >= 2160 || longEdge >= 3840 -> UHD_4K
                shortEdge >= 1440 || longEdge >= 2560 -> QHD_2K
                shortEdge >= 1080 || longEdge >= 1920 -> FHD_1080P
                shortEdge >= 720 || longEdge >= 1280 -> HD_720P
                shortEdge >= 480 || longEdge >= 854 -> SD_480P
                shortEdge >= 360 || longEdge >= 640 -> SD_360P
                shortEdge >= 240 || longEdge >= 426 -> SD_240P
                else -> SD_144P
            }
        }
    }
}

enum class HdrFormat(val badge: String, val detailLabel: String) {
    SDR("SDR", "SDR (Rec.709)"),
    HDR10("HDR10", "HDR10 (ST2084 / BT.2020)"),
    HDR10_PLUS("HDR10+", "HDR10+ Dynamic (ST2084)"),
    HLG("HLG", "HLG (Hybrid Log-Gamma)"),
    DOLBY_VISION("DOLBY VISION", "Dolby Vision (DV)");

    val isHdr: Boolean get() = this != SDR
}

data class VideoStreamInfo(
    val id: String,
    val url: String,
    val qualityTier: QualityTier,
    val isOriginalSource: Boolean,
    val width: Int,
    val height: Int,
    val fps: Float,
    val hdrFormat: HdrFormat,
    val colorSpaceLabel: String,
    val bitDepth: Int,
    val videoCodec: String,
    val audioCodec: String,
    val bitrateBps: Long,
    val fileSizeBytes: Long,
    val fileExtension: String,
    val mimeType: String,
    val supportsRange: Boolean,
    val eTag: String?,
    val durationMs: Long,
    val isHardwareSupported: Boolean,
    val hardwareNote: String
) {
    val resolutionLabel: String
        get() = if (width > 0 && height > 0) "${width}x${height}" else "Source Stream"

    val fpsLabel: String
        get() = if (fps > 0f) {
            val rounded = kotlin.math.round(fps * 10f) / 10f
            if (rounded % 1f == 0f) "${rounded.toInt()} FPS" else "$rounded FPS"
        } else {
            "Native FPS"
        }

    val tierLabel: String
        get() = if (isOriginalSource && width > 0 && height > 0) {
            "Original (${qualityTier.displayName})"
        } else {
            qualityTier.displayName
        }
}

data class InspectedMedia(
    val sourceUrl: String,
    val canonicalUrl: String,
    val title: String,
    val author: String,
    val thumbnailUrl: String?,
    val durationMs: Long,
    val streams: List<VideoStreamInfo>,
    val extractionSource: String,
    val extractedAtMs: Long = System.currentTimeMillis()
)

enum class DownloadStatus(val label: String) {
    QUEUED("Queued"),
    DOWNLOADING("Downloading"),
    PAUSED("Paused"),
    VERIFYING("Verifying"),
    COMPLETED("Verified"),
    FAILED("Failed"),
    CANCELLED("Cancelled")
}
