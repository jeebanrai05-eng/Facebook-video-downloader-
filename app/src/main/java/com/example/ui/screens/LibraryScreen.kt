package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import coil.compose.AsyncImage
import com.example.core.FormatUtils
import com.example.data.local.DownloadItemEntity
import com.example.data.model.DownloadStatus
import com.example.ui.components.AmoledGlassCard
import com.example.ui.components.HdrBadge
import com.example.ui.components.SpectrumProgressBar
import com.example.ui.components.TelemetryBadge
import com.example.ui.theme.LocalAppColors
import com.example.ui.theme.MonoTelemetryStyle
import java.io.File

@Composable
fun LibraryScreen(
    activeQueue: List<DownloadItemEntity>,
    completedVideos: List<DownloadItemEntity>,
    isNetworkConnected: Boolean,
    onPause: (String) -> Unit,
    onResume: (String) -> Unit,
    onRetry: (String) -> Unit,
    onDelete: (String) -> Unit,
    onPlay: (DownloadItemEntity) -> Unit,
    onTrim: (DownloadItemEntity) -> Unit,
    onPickDeviceVideo: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    val accents = LocalAppColors.current
    var inspectingItem by remember { mutableStateOf<DownloadItemEntity?>(null) }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(scheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (!isNetworkConnected) {
            item {
                AmoledGlassCard {
                    Text(
                        text = "Network Offline • Auto-Recovery Armed",
                        style = MaterialTheme.typography.titleSmall,
                        color = accents.warningAccent
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Active range-capable downloads will automatically resume when connectivity returns.",
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant
                    )
                }
            }
        }

        if (activeQueue.isNotEmpty()) {
            item {
                Text(
                    text = "Active & Queued (${activeQueue.size})",
                    style = MaterialTheme.typography.titleLarge,
                    color = scheme.onBackground
                )
            }
            items(activeQueue, key = { it.id }) { item ->
                QueueItemCard(
                    item = item,
                    onPause = { onPause(item.id) },
                    onResume = { onResume(item.id) },
                    onRetry = { onRetry(item.id) },
                    onCancel = { onDelete(item.id) }
                )
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Verified Library (${completedVideos.size})",
                    style = MaterialTheme.typography.titleLarge,
                    color = scheme.onBackground
                )
                OutlinedButton(
                    onClick = onPickDeviceVideo,
                    modifier = Modifier
                        .height(44.dp)
                        .testTag("library_import_button"),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Import")
                }
            }
        }

        if (completedVideos.isEmpty() && activeQueue.isEmpty()) {
            item {
                AmoledGlassCard {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.VideoLibrary,
                            contentDescription = null,
                            tint = scheme.primary,
                            modifier = Modifier.size(44.dp)
                        )
                        Text(
                            text = "No Downloaded or Imported Videos Yet",
                            style = MaterialTheme.typography.titleMedium,
                            color = scheme.onSurface
                        )
                        Text(
                            text = "Analyze a video URL on the Downloader tab or import a local clip via Android Photo Picker to inspect, play in HDR, or trim without watermarks.",
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        items(completedVideos, key = { it.id }) { item ->
            CompletedVideoCard(
                item = item,
                onPlay = { onPlay(item) },
                onTrim = { onTrim(item) },
                onInspect = { inspectingItem = item },
                onShare = {
                    val shareUri = item.localFilePath?.let { path ->
                        val f = File(path)
                        if (f.exists()) {
                            runCatching {
                                FileProvider.getUriForFile(
                                    context,
                                    "${context.packageName}.fileprovider",
                                    f
                                )
                            }.getOrNull()
                        } else null
                    } ?: item.mediaStoreUri?.let { Uri.parse(it) }

                    if (shareUri != null) {
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            type = item.mimeType.ifBlank { "video/mp4" }
                            putExtra(Intent.EXTRA_STREAM, shareUri)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        context.startActivity(Intent.createChooser(intent, "Share Video"))
                    }
                },
                onDelete = { onDelete(item.id) }
            )
        }
    }

    inspectingItem?.let { item ->
        AlertDialog(
            onDismissRequest = { inspectingItem = null },
            containerColor = scheme.surface,
            titleContentColor = scheme.onSurface,
            textContentColor = scheme.onSurfaceVariant,
            title = { Text(item.title, maxLines = 2, overflow = TextOverflow.Ellipsis) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Resolution: ${item.width}x${item.height} (${item.qualityTier.displayName})", style = MonoTelemetryStyle)
                    Text("Frame Rate: ${if (item.fps > 0f) "${item.fps} FPS" else "Native"}", style = MonoTelemetryStyle)
                    Text("Color / HDR: ${item.colorSpaceLabel} (${item.bitDepth}-bit)", style = MonoTelemetryStyle)
                    Text("Video Codec: ${item.videoCodec}", style = MonoTelemetryStyle)
                    Text("Audio Codec: ${item.audioCodec}", style = MonoTelemetryStyle)
                    Text("Bitrate: ${FormatUtils.formatBitrate(item.bitrateBps)}", style = MonoTelemetryStyle)
                    Text("Size: ${FormatUtils.formatBytes(item.totalBytes)}", style = MonoTelemetryStyle)
                    Text("Container: ${item.fileExtension.uppercase()}", style = MonoTelemetryStyle)
                    Text(
                        "Integrity: ${if (item.integrityVerified) "SHA-256 & Track Verified" else "Local File"}",
                        style = MonoTelemetryStyle,
                        color = if (item.integrityVerified) accents.successAccent else scheme.onSurfaceVariant
                    )
                    item.sha256Checksum?.let { sha ->
                        Text("SHA-256: ${sha.take(24)}…", style = MonoTelemetryStyle, color = scheme.primary)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { inspectingItem = null }) {
                    Text("Close", color = scheme.primary)
                }
            }
        )
    }
}

@Composable
private fun QueueItemCard(
    item: DownloadItemEntity,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onRetry: () -> Unit,
    onCancel: () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val accents = LocalAppColors.current

    AmoledGlassCard(
        modifier = Modifier.testTag("queue_item_${item.id}"),
        highlightAccent = item.status == DownloadStatus.DOWNLOADING
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = scheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "${item.qualityTier.displayName} • ${item.hdrFormat.badge} • ${item.fileExtension.uppercase()}",
                    style = MonoTelemetryStyle,
                    color = scheme.onSurfaceVariant
                )
            }
            TelemetryBadge(
                text = item.status.label,
                accentColor = when (item.status) {
                    DownloadStatus.DOWNLOADING -> accents.cyanAccent
                    DownloadStatus.VERIFYING -> accents.successAccent
                    DownloadStatus.PAUSED -> accents.warningAccent
                    DownloadStatus.FAILED -> accents.errorAccent
                    else -> accents.cobaltAccent
                }
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        SpectrumProgressBar(
            progress = item.progressFraction,
            indeterminate = (item.status == DownloadStatus.DOWNLOADING && item.totalBytes <= 0L) ||
                item.status == DownloadStatus.VERIFYING
        )

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            val sizeText = if (item.totalBytes > 0L) {
                "${FormatUtils.formatBytes(item.downloadedBytes)} / ${FormatUtils.formatBytes(item.totalBytes)}"
            } else {
                FormatUtils.formatBytes(item.downloadedBytes)
            }
            Text(text = sizeText, style = MonoTelemetryStyle, color = scheme.onSurfaceVariant)
            val telemetry = if (item.status == DownloadStatus.DOWNLOADING) {
                "${FormatUtils.formatSpeedMbPerSec(item.speedBytesPerSec)} • ETA ${FormatUtils.formatEta(item.etaSeconds)}"
            } else {
                "${(item.progressFraction * 100f).toInt()}%"
            }
            Text(text = telemetry, style = MonoTelemetryStyle, color = scheme.primary)
        }

        if (!item.errorMessage.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = item.errorMessage,
                style = MaterialTheme.typography.bodySmall,
                color = accents.errorAccent
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            when (item.status) {
                DownloadStatus.DOWNLOADING, DownloadStatus.QUEUED -> {
                    OutlinedButton(
                        onClick = onPause,
                        modifier = Modifier.height(44.dp),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Default.Pause, contentDescription = "Pause download", modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Pause")
                    }
                }
                DownloadStatus.PAUSED -> {
                    Button(
                        onClick = onResume,
                        modifier = Modifier.height(44.dp),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = scheme.primary, contentColor = scheme.onPrimary)
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = "Resume download", modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Resume")
                    }
                }
                DownloadStatus.FAILED, DownloadStatus.CANCELLED -> {
                    Button(
                        onClick = onRetry,
                        modifier = Modifier.height(44.dp),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = scheme.secondary, contentColor = scheme.onSecondary)
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = "Retry download", modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Retry")
                    }
                }
                else -> {}
            }

            OutlinedButton(
                onClick = onCancel,
                modifier = Modifier.height(44.dp),
                shape = RoundedCornerShape(10.dp)
            ) {
                Icon(Icons.Default.Cancel, contentDescription = "Cancel download", tint = accents.errorAccent, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Remove", color = accents.errorAccent)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CompletedVideoCard(
    item: DownloadItemEntity,
    onPlay: () -> Unit,
    onTrim: () -> Unit,
    onInspect: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val accents = LocalAppColors.current

    AmoledGlassCard(modifier = Modifier.testTag("completed_item_${item.id}")) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(width = 96.dp, height = 64.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(scheme.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                val thumbModel = item.localFilePath?.let { File(it) }?.takeIf { it.exists() }
                    ?: item.mediaStoreUri
                    ?: item.thumbnailUrl
                if (thumbModel != null) {
                    AsyncImage(
                        model = thumbModel,
                        contentDescription = "Thumbnail for ${item.title}",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(Icons.Default.VideoLibrary, contentDescription = null, tint = scheme.primary)
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = scheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "${if (item.width > 0) "${item.width}x${item.height}" else item.qualityTier.displayName} • ${FormatUtils.formatDuration(item.durationMs)} • ${FormatUtils.formatBytes(item.totalBytes)}",
                    style = MonoTelemetryStyle,
                    color = scheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(6.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    HdrBadge(hdrFormat = item.hdrFormat)
                    if (item.fps > 0f) {
                        TelemetryBadge("${item.fps.toInt()} FPS", accents.violetAccent)
                    }
                    if (item.integrityVerified) {
                        TelemetryBadge("VERIFIED", accents.successAccent)
                    }
                    if (item.isTrimmedExport) {
                        TelemetryBadge("TRIMMED", accents.cobaltAccent)
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Button(
                onClick = onPlay,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("play_video_button_${item.id}"),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = scheme.primary, contentColor = scheme.onPrimary)
            ) {
                Icon(Icons.Default.PlayArrow, contentDescription = "Play video", modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Play", fontWeight = FontWeight.Bold)
            }

            OutlinedButton(
                onClick = onTrim,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("trim_video_button_${item.id}"),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Default.ContentCut, contentDescription = "Trim video", modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Trim")
            }

            IconButton(onClick = onInspect, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Default.Info, contentDescription = "Video metadata details", tint = scheme.onSurfaceVariant)
            }
            IconButton(onClick = onShare, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Default.Share, contentDescription = "Share video", tint = scheme.onSurfaceVariant)
            }
            IconButton(onClick = onDelete, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Default.DeleteOutline, contentDescription = "Delete video", tint = accents.errorAccent)
            }
        }
    }
}
