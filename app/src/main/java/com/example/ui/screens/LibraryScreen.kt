package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.HdrOn
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
import com.example.data.model.QualityTier
import com.example.ui.components.ActiveDownloadCard
import com.example.ui.components.AmoledGlassCard
import com.example.ui.components.HdrBadge
import com.example.ui.components.OverlayMediaPill
import com.example.ui.components.SpecMetricTile
import com.example.ui.components.TelemetryBadge
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.HdrGold
import com.example.ui.theme.LocalAppColors
import com.example.ui.theme.MonoTelemetryStyle
import com.example.ui.theme.SpectrumViolet
import java.io.File

private enum class LibraryFilter(val label: String) {
    ALL("All"),
    UHD("4K / 8K"),
    HDR("HDR+"),
    HIGH_FPS("60+ FPS"),
    TRIMMED("Trimmed")
}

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
    var searchQuery by remember { mutableStateOf("") }
    var selectedFilter by remember { mutableStateOf(LibraryFilter.ALL) }

    val filteredCompleted = remember(completedVideos, searchQuery, selectedFilter) {
        completedVideos.filter { item ->
            val matchesQuery = searchQuery.isBlank() ||
                item.title.contains(searchQuery, ignoreCase = true) ||
                item.videoCodec.contains(searchQuery, ignoreCase = true)
            val matchesFilter = when (selectedFilter) {
                LibraryFilter.ALL -> true
                LibraryFilter.UHD -> item.qualityTier == QualityTier.UHD_4K || item.qualityTier == QualityTier.UHD_8K || item.height >= 2160 || item.width >= 3840
                LibraryFilter.HDR -> item.hdrFormat.isHdr
                LibraryFilter.HIGH_FPS -> item.fps >= 55f
                LibraryFilter.TRIMMED -> item.isTrimmedExport
            }
            matchesQuery && matchesFilter
        }
    }

    val totalBytes = remember(completedVideos) { completedVideos.sumOf { it.totalBytes.coerceAtLeast(0L) } }
    val hdrCount = remember(completedVideos) { completedVideos.count { it.hdrFormat.isHdr } }
    val uhdCount = remember(completedVideos) {
        completedVideos.count { it.qualityTier == QualityTier.UHD_4K || it.qualityTier == QualityTier.UHD_8K || it.height >= 2160 }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(scheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Modern Library Studio Header
        item {
            AmoledGlassCard(highlightAccent = true) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Media Studio Library",
                            style = MaterialTheme.typography.headlineSmall,
                            color = scheme.onSurface
                        )
                        Text(
                            text = "Verified lossless downloads, HDR clips & zero-watermark exports",
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Button(
                        onClick = onPickDeviceVideo,
                        modifier = Modifier
                            .height(44.dp)
                            .testTag("library_import_button"),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = scheme.primary, contentColor = scheme.onPrimary)
                    ) {
                        Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Import", fontWeight = FontWeight.Bold)
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    LibraryStatTile(label = "Clips", value = "${completedVideos.size}", accent = accents.cyanAccent, modifier = Modifier.weight(1f))
                    LibraryStatTile(label = "4K / 8K", value = "$uhdCount", accent = accents.cobaltAccent, modifier = Modifier.weight(1f))
                    LibraryStatTile(label = "HDR+", value = "$hdrCount", accent = accents.hdrAccent, modifier = Modifier.weight(1f))
                    LibraryStatTile(label = "Storage", value = FormatUtils.formatBytes(totalBytes), accent = accents.successAccent, modifier = Modifier.weight(1.25f))
                }
            }
        }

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
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Active & Queued (${activeQueue.size})",
                        style = MaterialTheme.typography.titleLarge,
                        color = scheme.onBackground
                    )
                    TelemetryBadge("LIVE ENGINE", accents.cyanAccent)
                }
            }
            items(activeQueue, key = { it.id }) { item ->
                ActiveDownloadCard(
                    item = item,
                    onPause = { onPause(item.id) },
                    onResume = { onResume(item.id) },
                    onRetry = { onRetry(item.id) },
                    onCancel = { onDelete(item.id) }
                )
            }
        }

        if (completedVideos.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Filter by title or codec...", color = accents.textMuted) },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = scheme.primary) },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(Icons.Default.Clear, contentDescription = "Clear filter", tint = accents.textMuted)
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = scheme.primary,
                            unfocusedBorderColor = accents.cardBorder,
                            focusedContainerColor = scheme.surface,
                            unfocusedContainerColor = scheme.surface
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        LibraryFilter.entries.forEach { filter ->
                            val selected = selectedFilter == filter
                            FilterChip(
                                selected = selected,
                                onClick = { selectedFilter = filter },
                                label = { Text(filter.label) },
                                shape = RoundedCornerShape(10.dp),
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = scheme.primary.copy(alpha = 0.16f),
                                    selectedLabelColor = scheme.primary,
                                    containerColor = scheme.surface,
                                    labelColor = scheme.onSurfaceVariant
                                )
                            )
                        }
                    }
                }
            }
        }

        if (completedVideos.isEmpty() && activeQueue.isEmpty()) {
            item {
                AmoledGlassCard {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 28.dp, horizontal = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(68.dp)
                                .clip(CircleShape)
                                .background(scheme.primary.copy(alpha = 0.12f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.VideoLibrary,
                                contentDescription = null,
                                tint = scheme.primary,
                                modifier = Modifier.size(34.dp)
                            )
                        }
                        Text(
                            text = "Your Verified Library is Empty",
                            style = MaterialTheme.typography.titleMedium,
                            color = scheme.onSurface
                        )
                        Text(
                            text = "Download a stream from the Downloader tab or import a local 4K/HDR video to play or trim cleanly.",
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant
                        )
                        OutlinedButton(
                            onClick = onPickDeviceVideo,
                            modifier = Modifier.height(46.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Import Device Video")
                        }
                    }
                }
            }
        } else if (filteredCompleted.isEmpty() && completedVideos.isNotEmpty()) {
            item {
                AmoledGlassCard {
                    Text(
                        text = "No videos match the current search/filter.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.onSurfaceVariant
                    )
                }
            }
        }

        items(filteredCompleted, key = { it.id }) { item ->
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
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SpecMetricTile(Icons.Default.HighQuality, "Resolution", "${item.width}x${item.height}", Modifier.weight(1f))
                        SpecMetricTile(Icons.Default.Speed, "Frame Rate", if (item.fps > 0f) "${item.fps.toInt()} FPS" else "Native", Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SpecMetricTile(Icons.Default.HdrOn, "Color", "${item.hdrFormat.badge} ${item.bitDepth}b", Modifier.weight(1f))
                        SpecMetricTile(Icons.Default.Storage, "Size", FormatUtils.formatBytes(item.totalBytes), Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SpecMetricTile(Icons.Default.Memory, "Video", item.videoCodec, Modifier.weight(1f))
                        SpecMetricTile(Icons.Default.GraphicEq, "Audio", item.audioCodec, Modifier.weight(1f))
                    }
                    Text(
                        text = "Bitrate: ${FormatUtils.formatBitrate(item.bitrateBps)} • Container: ${item.fileExtension.uppercase()}",
                        style = MonoTelemetryStyle,
                        color = scheme.onSurfaceVariant
                    )
                    Text(
                        text = "Integrity: ${if (item.integrityVerified) "SHA-256 & Track Verified" else "Local Media"}",
                        style = MonoTelemetryStyle,
                        color = if (item.integrityVerified) accents.successAccent else scheme.onSurfaceVariant
                    )
                    item.sha256Checksum?.let { sha ->
                        Text("SHA-256: ${sha.take(28)}…", style = MonoTelemetryStyle, color = scheme.primary)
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
private fun LibraryStatTile(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(scheme.surfaceVariant)
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant, maxLines = 1)
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = value,
            style = MonoTelemetryStyle,
            fontWeight = FontWeight.Bold,
            color = accent,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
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
        // Cinema Media Preview Banner
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(16.dp))
                .background(scheme.surfaceVariant)
                .clickable(onClick = onPlay),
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
                Icon(Icons.Default.VideoLibrary, contentDescription = null, tint = scheme.primary, modifier = Modifier.size(42.dp))
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color(0x28000000), Color(0xBB060912))
                        )
                    )
                    .padding(10.dp)
            ) {
                Row(
                    modifier = Modifier.align(Alignment.TopStart),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OverlayMediaPill(
                        text = if (item.width > 0) "${item.width}x${item.height}" else item.qualityTier.displayName,
                        accentColor = ElectricCyan
                    )
                    if (item.hdrFormat.isHdr) {
                        OverlayMediaPill(item.hdrFormat.badge, HdrGold)
                    }
                    if (item.fps > 0f) {
                        OverlayMediaPill("${item.fps.toInt()} FPS", SpectrumViolet)
                    }
                }

                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(52.dp)
                        .clip(CircleShape)
                        .background(Color(0xA6070B14))
                        .border(1.dp, ElectricCyan.copy(alpha = 0.7f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = "Play ${item.title}",
                        tint = Color.White,
                        modifier = Modifier.size(30.dp)
                    )
                }

                if (item.durationMs > 0L) {
                    OverlayMediaPill(
                        text = FormatUtils.formatDuration(item.durationMs),
                        accentColor = Color.White,
                        modifier = Modifier.align(Alignment.BottomEnd)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Text(
            text = item.title,
            style = MaterialTheme.typography.titleMedium,
            color = scheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )

        Spacer(modifier = Modifier.height(6.dp))

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            HdrBadge(hdrFormat = item.hdrFormat)
            TelemetryBadge(FormatUtils.formatBytes(item.totalBytes), accents.cobaltAccent)
            TelemetryBadge(item.videoCodec, scheme.onSurfaceVariant)
            if (item.integrityVerified) {
                TelemetryBadge("VERIFIED", accents.successAccent)
            }
            if (item.isTrimmedExport) {
                TelemetryBadge("TRIMMED", accents.violetAccent)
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
