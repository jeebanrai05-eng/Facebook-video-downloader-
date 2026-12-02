package com.example.core

import android.content.Context
import android.hardware.display.DisplayManager
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaFormat
import android.os.Build
import android.view.Display
import com.example.data.model.HdrFormat
import kotlin.math.roundToInt

data class CodecCapabilitySummary(
    val mimeType: String,
    val displayName: String,
    val decoderName: String,
    val isHardwareAccelerated: Boolean,
    val maxWidth: Int,
    val maxHeight: Int,
    val maxFpsAt4k: Int,
    val supports10BitHdr: Boolean
)

data class DeviceMediaCapabilities(
    val displayHdrTypes: Set<HdrFormat>,
    val maxLuminanceNits: Float,
    val minLuminanceNits: Float,
    val maxRefreshRateHz: Int,
    val supportedRefreshRatesHz: List<Int>,
    val supports120Hz: Boolean,
    val codecSummaries: List<CodecCapabilitySummary>,
    val supports4kHardwareDecode: Boolean,
    val supports8kHardwareDecode: Boolean
) {
    fun canHardwareDecode(
        mimeType: String,
        width: Int,
        height: Int,
        hdrFormat: HdrFormat
    ): Pair<Boolean, String> {
        val matching = codecSummaries.filter { it.mimeType.equals(mimeType, ignoreCase = true) }
        if (matching.isEmpty()) {
            return if (hdrFormat == HdrFormat.DOLBY_VISION) {
                false to "No Dolby Vision decoder reported on device"
            } else {
                true to "Standard container playback"
            }
        }
        val hwDecoders = matching.filter { it.isHardwareAccelerated }
        val targetPool = hwDecoders.ifEmpty { matching }
        val maxW = targetPool.maxOf { it.maxWidth }
        val maxH = targetPool.maxOf { it.maxHeight }
        val reqLong = maxOf(width, height)
        val reqShort = minOf(width, height)
        val capLong = maxOf(maxW, maxH)
        val capShort = minOf(maxW, maxH)

        if (width > 0 && height > 0 && (reqLong > capLong || reqShort > capShort)) {
            return false to "Exceeds device decoder limit (${maxW}x${maxH})"
        }
        if (hdrFormat.isHdr && displayHdrTypes.none { it == hdrFormat || it == HdrFormat.HDR10 }) {
            return (hwDecoders.isNotEmpty()) to "Hardware decode OK • Display will tone-map to SDR"
        }
        if (hwDecoders.isNotEmpty()) {
            return true to "Hardware accelerated (${hwDecoders.first().decoderName})"
        }
        return false to "Software decode only"
    }
}

object DeviceCapabilitiesInspector {

    @Suppress("DEPRECATION")
    fun inspect(context: Context): DeviceMediaCapabilities {
        val displayManager = context.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager
        val display = displayManager?.getDisplay(Display.DEFAULT_DISPLAY)

        val hdrTypes = linkedSetOf<HdrFormat>()
        var maxLuminance = 0f
        var minLuminance = 0f
        var refreshRates = listOf(60)

        if (display != null) {
            val hdrCaps = display.hdrCapabilities
            if (hdrCaps != null) {
                maxLuminance = hdrCaps.desiredMaxLuminance
                minLuminance = hdrCaps.desiredMinLuminance
                hdrCaps.supportedHdrTypes.forEach { type ->
                    when (type) {
                        Display.HdrCapabilities.HDR_TYPE_HDR10 -> hdrTypes.add(HdrFormat.HDR10)
                        Display.HdrCapabilities.HDR_TYPE_HLG -> hdrTypes.add(HdrFormat.HLG)
                        Display.HdrCapabilities.HDR_TYPE_DOLBY_VISION -> hdrTypes.add(HdrFormat.DOLBY_VISION)
                        else -> {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                                type == Display.HdrCapabilities.HDR_TYPE_HDR10_PLUS
                            ) {
                                hdrTypes.add(HdrFormat.HDR10_PLUS)
                            }
                        }
                    }
                }
            }
            refreshRates = display.supportedModes
                .map { it.refreshRate.roundToInt() }
                .filter { it > 0 }
                .distinct()
                .sorted()
                .ifEmpty { listOf(display.refreshRate.roundToInt().coerceAtLeast(60)) }
        }

        val maxRefresh = refreshRates.maxOrNull() ?: 60
        val codecList = MediaCodecList(MediaCodecList.ALL_CODECS)
        val trackedMimes = listOf(
            MediaFormat.MIMETYPE_VIDEO_HEVC to "H.265 / HEVC",
            MediaFormat.MIMETYPE_VIDEO_AV1 to "AV1",
            MediaFormat.MIMETYPE_VIDEO_VP9 to "VP9",
            MediaFormat.MIMETYPE_VIDEO_DOLBY_VISION to "Dolby Vision",
            MediaFormat.MIMETYPE_VIDEO_AVC to "H.264 / AVC"
        )

        val summaries = mutableListOf<CodecCapabilitySummary>()
        for ((mime, label) in trackedMimes) {
            val decoders = codecList.codecInfos.filter { info ->
                !info.isEncoder && info.supportedTypes.any { it.equals(mime, ignoreCase = true) }
            }
            if (decoders.isEmpty()) continue

            val preferred = decoders.sortedByDescending { isHardwareCodec(it) }.first()
            val caps = runCatching { preferred.getCapabilitiesForType(mime) }.getOrNull() ?: continue
            val videoCaps = caps.videoCapabilities ?: continue

            val maxW = videoCaps.supportedWidths.upper
            val maxH = videoCaps.supportedHeights.upper
            val fps4k = runCatching {
                if (videoCaps.isSizeSupported(3840, 2160)) {
                    videoCaps.getSupportedFrameRatesFor(3840, 2160).upper.toDouble().roundToInt()
                } else {
                    videoCaps.supportedFrameRates.upper.toDouble().roundToInt()
                }
            }.getOrDefault(60)

            val supports10Bit = caps.profileLevels.any { pl ->
                when (mime) {
                    MediaFormat.MIMETYPE_VIDEO_HEVC -> {
                        pl.profile == MediaCodecInfo.CodecProfileLevel.HEVCProfileMain10 ||
                            pl.profile == MediaCodecInfo.CodecProfileLevel.HEVCProfileMain10HDR10 ||
                            (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                                pl.profile == MediaCodecInfo.CodecProfileLevel.HEVCProfileMain10HDR10Plus)
                    }
                    MediaFormat.MIMETYPE_VIDEO_AV1 -> {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            pl.profile == MediaCodecInfo.CodecProfileLevel.AV1ProfileMain10 ||
                                pl.profile == MediaCodecInfo.CodecProfileLevel.AV1ProfileMain10HDR10 ||
                                pl.profile == MediaCodecInfo.CodecProfileLevel.AV1ProfileMain10HDR10Plus
                        } else false
                    }
                    MediaFormat.MIMETYPE_VIDEO_VP9 -> {
                        pl.profile == MediaCodecInfo.CodecProfileLevel.VP9Profile2 ||
                            pl.profile == MediaCodecInfo.CodecProfileLevel.VP9Profile2HDR ||
                            (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                                pl.profile == MediaCodecInfo.CodecProfileLevel.VP9Profile2HDR10Plus)
                    }
                    MediaFormat.MIMETYPE_VIDEO_DOLBY_VISION -> true
                    else -> false
                }
            }

            summaries += CodecCapabilitySummary(
                mimeType = mime,
                displayName = label,
                decoderName = preferred.name,
                isHardwareAccelerated = isHardwareCodec(preferred),
                maxWidth = maxW,
                maxHeight = maxH,
                maxFpsAt4k = fps4k,
                supports10BitHdr = supports10Bit
            )
        }

        val supports4k = summaries.any { it.isHardwareAccelerated && maxOf(it.maxWidth, it.maxHeight) >= 3840 }
        val supports8k = summaries.any { it.isHardwareAccelerated && maxOf(it.maxWidth, it.maxHeight) >= 7680 }

        return DeviceMediaCapabilities(
            displayHdrTypes = hdrTypes,
            maxLuminanceNits = maxLuminance,
            minLuminanceNits = minLuminance,
            maxRefreshRateHz = maxRefresh,
            supportedRefreshRatesHz = refreshRates,
            supports120Hz = maxRefresh >= 119,
            codecSummaries = summaries,
            supports4kHardwareDecode = supports4k,
            supports8kHardwareDecode = supports8k
        )
    }

    private fun isHardwareCodec(info: MediaCodecInfo): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            info.isHardwareAccelerated && !info.isSoftwareOnly
        } else {
            val lower = info.name.lowercase()
            !lower.startsWith("omx.google.") && !lower.startsWith("c2.android.") && !lower.contains(".sw.")
        }
    }
}
