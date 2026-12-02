package com.example.core

import java.util.Locale
import kotlin.math.roundToInt

object FormatUtils {

    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return "Unknown"
        val kb = 1024.0
        val mb = kb * 1024.0
        val gb = mb * 1024.0
        return when {
            bytes >= gb -> String.format(Locale.US, "%.2f GB", bytes / gb)
            bytes >= mb -> String.format(Locale.US, "%.1f MB", bytes / mb)
            bytes >= kb -> String.format(Locale.US, "%.0f KB", bytes / kb)
            else -> "$bytes B"
        }
    }

    fun formatSpeedMbPerSec(bytesPerSec: Long): String {
        if (bytesPerSec <= 0L) return "0.00 MB/s"
        val mbPerSec = bytesPerSec / 1_000_000.0
        return if (mbPerSec >= 10.0) {
            String.format(Locale.US, "%.1f MB/s", mbPerSec)
        } else {
            String.format(Locale.US, "%.2f MB/s", mbPerSec)
        }
    }

    fun formatEta(seconds: Long): String {
        if (seconds < 0L) return "--:--"
        val hrs = seconds / 3600
        val mins = (seconds % 3600) / 60
        val secs = seconds % 60
        return if (hrs > 0) {
            String.format(Locale.US, "%d:%02d:%02d", hrs, mins, secs)
        } else {
            String.format(Locale.US, "%02d:%02d", mins, secs)
        }
    }

    fun formatBitrate(bps: Long): String {
        if (bps <= 0L) return "Variable"
        val mbps = bps / 1_000_000.0
        return if (mbps >= 1.0) {
            String.format(Locale.US, "%.1f Mbps", mbps)
        } else {
            "${(bps / 1_000.0).roundToInt()} kbps"
        }
    }

    fun formatDuration(durationMs: Long, includeMillis: Boolean = false): String {
        if (durationMs <= 0L) return if (includeMillis) "00:00.000" else "00:00"
        val totalSeconds = durationMs / 1000
        val hours = totalSeconds / 3600
        val minutes = (totalSeconds % 3600) / 60
        val seconds = totalSeconds % 60
        val millis = (durationMs % 1000)
        return when {
            hours > 0 && includeMillis -> String.format(Locale.US, "%d:%02d:%02d.%03d", hours, minutes, seconds, millis)
            hours > 0 -> String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
            includeMillis -> String.format(Locale.US, "%02d:%02d.%03d", minutes, seconds, millis)
            else -> String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }
    }

    fun sanitizeFileName(raw: String): String {
        val cleaned = raw
            .replace(Regex("[^a-zA-Z0-9._\\- ]"), "_")
            .trim()
            .replace(Regex("\\s+"), "_")
            .take(64)
        return cleaned.ifBlank { "fb_video_${System.currentTimeMillis()}" }
    }
}
