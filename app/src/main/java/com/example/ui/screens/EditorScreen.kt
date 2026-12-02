package com.example.ui.screens

import android.net.Uri
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.annotation.OptIn
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.example.core.FormatUtils
import com.example.data.local.DownloadItemEntity
import com.example.editor.TrimExportState
import com.example.ui.EditorUiState
import com.example.ui.components.AmoledGlassCard
import com.example.ui.components.HdrBadge
import com.example.ui.components.SpectrumProgressBar
import com.example.ui.components.TelemetryBadge
import com.example.ui.theme.LocalAppColors
import com.example.ui.theme.MonoTelemetryStyle
import kotlinx.coroutines.delay

@OptIn(UnstableApi::class)
@Composable
fun EditorScreen(
    editorState: EditorUiState,
    completedVideos: List<DownloadItemEntity>,
    onPickVideoForEditor: () -> Unit,
    onSelectLibraryVideo: (DownloadItemEntity) -> Unit,
    onUpdateTrimRange: (Long, Long) -> Unit,
    onExportTrim: () -> Unit,
    onPlayExported: (DownloadItemEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    val scheme = MaterialTheme.colorScheme

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(scheme.background)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "Ultra Video Editor",
                    style = MaterialTheme.typography.headlineSmall,
                    color = scheme.onBackground
                )
                Text(
                    text = "Millisecond frame trim • HDR & Original quality preserved",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant
                )
            }
            OutlinedButton(
                onClick = onPickVideoForEditor,
                modifier = Modifier
                    .height(48.dp)
                    .testTag("editor_pick_video_button"),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Pick")
            }
        }

        val sourceUri = editorState.sourceUri
        if (sourceUri == null) {
            AmoledGlassCard {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.MovieCreation,
                        contentDescription = null,
                        tint = scheme.primary,
                        modifier = Modifier.size(44.dp)
                    )
                    Text(
                        text = "Select a Video to Trim",
                        style = MaterialTheme.typography.titleMedium,
                        color = scheme.onSurface
                    )
                    Text(
                        text = "Pick a downloaded clip below or choose any 4K/8K HDR video from your device.",
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant
                    )
                }
            }

            if (completedVideos.isNotEmpty()) {
                Text(
                    text = "From Your Library",
                    style = MaterialTheme.typography.titleMedium,
                    color = scheme.onBackground
                )
                completedVideos.take(6).forEach { item ->
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onSelectLibraryVideo(item) },
                        shape = RoundedCornerShape(14.dp),
                        color = scheme.surfaceVariant
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.title, style = MaterialTheme.typography.titleSmall, color = scheme.onSurface, maxLines = 1)
                                Text(
                                    "${item.width}x${item.height} • ${FormatUtils.formatDuration(item.durationMs)} • ${item.hdrFormat.badge}",
                                    style = MonoTelemetryStyle,
                                    color = scheme.onSurfaceVariant
                                )
                            }
                            Icon(Icons.Default.ContentCut, contentDescription = "Load in editor", tint = scheme.primary)
                        }
                    }
                }
            }
        } else {
            TrimPreviewAndTimeline(
                sourceUri = sourceUri,
                editorState = editorState,
                onUpdateTrimRange = onUpdateTrimRange,
                onExportTrim = onExportTrim,
                onPlayExported = onPlayExported
            )
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun TrimPreviewAndTimeline(
    sourceUri: Uri,
    editorState: EditorUiState,
    onUpdateTrimRange: (Long, Long) -> Unit,
    onExportTrim: () -> Unit,
    onPlayExported: (DownloadItemEntity) -> Unit
) {
    val context = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    val accents = LocalAppColors.current
    var isPlaying by remember { mutableStateOf(false) }
    var currentPosMs by remember { mutableLongStateOf(editorState.startMs) }

    val exoPlayer = remember(sourceUri) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(sourceUri))
            repeatMode = Player.REPEAT_MODE_ONE
            prepare()
        }
    }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }

    LaunchedEffect(editorState.startMs, editorState.endMs, isPlaying) {
        while (true) {
            val pos = exoPlayer.currentPosition
            currentPosMs = pos
            if (isPlaying && editorState.endMs > editorState.startMs && pos >= editorState.endMs) {
                exoPlayer.seekTo(editorState.startMs)
            }
            delay(80L)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(16f / 9f)
            .clip(RoundedCornerShape(20.dp))
            .background(Color.Black)
            .border(1.dp, accents.cardBorder, RoundedCornerShape(20.dp))
    ) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                PlayerView(ctx).apply {
                    useController = false
                    player = exoPlayer
                    layoutParams = FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                }
            },
            update = { it.player = exoPlayer }
        )

        IconButton(
            onClick = {
                if (exoPlayer.isPlaying) {
                    exoPlayer.pause()
                } else {
                    if (exoPlayer.currentPosition < editorState.startMs || exoPlayer.currentPosition >= editorState.endMs) {
                        exoPlayer.seekTo(editorState.startMs)
                    }
                    exoPlayer.play()
                }
            },
            modifier = Modifier
                .align(Alignment.Center)
                .size(56.dp)
                .clip(RoundedCornerShape(28.dp))
                .background(Color(0x99000000))
                .testTag("editor_play_pause_button")
        ) {
            Icon(
                imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                contentDescription = if (isPlaying) "Pause preview" else "Play trim preview",
                tint = Color.White,
                modifier = Modifier.size(32.dp)
            )
        }

        Text(
            text = FormatUtils.formatDuration(currentPosMs, includeMillis = true),
            style = MonoTelemetryStyle,
            color = Color.White,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(10.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(Color(0xAA000000))
                .padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }

    val inspection = editorState.inspection
    if (editorState.isLoadingTimeline) {
        AmoledGlassCard {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp), color = scheme.primary, strokeWidth = 2.dp)
                Text("Extracting frame thumbnails & HDR track metadata...", style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
            }
        }
    } else if (inspection != null && inspection.durationMs > 0L) {
        AmoledGlassCard(highlightAccent = true) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (inspection.width > 0 && inspection.height > 0) {
                    TelemetryBadge("${inspection.width}x${inspection.height}", accents.cyanAccent)
                }
                HdrBadge(inspection.hdrFormat)
                if (inspection.fps > 0f) {
                    TelemetryBadge("${inspection.fps.toInt()} FPS", accents.violetAccent)
                }
                TelemetryBadge("NO WATERMARK", accents.successAccent)
            }

            Spacer(modifier = Modifier.height(14.dp))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(64.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(scheme.surfaceVariant)
                    .border(1.dp, accents.cardBorder, RoundedCornerShape(12.dp))
            ) {
                Row(modifier = Modifier.fillMaxSize()) {
                    inspection.frames.forEach { bmp ->
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "Timeline frame",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        )
                    }
                }

                val dur = inspection.durationMs.coerceAtLeast(1L).toFloat()
                val startFrac = (editorState.startMs / dur).coerceIn(0f, 1f)
                val endFrac = (editorState.endMs / dur).coerceIn(0f, 1f)
                Row(modifier = Modifier.fillMaxSize()) {
                    if (startFrac > 0f) {
                        Box(
                            modifier = Modifier
                                .weight(startFrac)
                                .fillMaxHeight()
                                .background(Color(0xAA000000))
                        )
                    }
                    val activeWeight = (endFrac - startFrac).coerceAtLeast(0.01f)
                    Box(
                        modifier = Modifier
                            .weight(activeWeight)
                            .fillMaxHeight()
                            .border(2.dp, scheme.primary, RoundedCornerShape(4.dp))
                    )
                    val tailWeight = (1f - endFrac).coerceAtLeast(0f)
                    if (tailWeight > 0f) {
                        Box(
                            modifier = Modifier
                                .weight(tailWeight)
                                .fillMaxHeight()
                                .background(Color(0xAA000000))
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            RangeSlider(
                value = editorState.startMs.toFloat()..editorState.endMs.toFloat(),
                onValueChange = { range ->
                    val newStart = range.start.toLong()
                    val newEnd = range.endInclusive.toLong()
                    onUpdateTrimRange(newStart, newEnd)
                    exoPlayer.seekTo(newStart)
                },
                valueRange = 0f..inspection.durationMs.toFloat(),
                colors = SliderDefaults.colors(
                    thumbColor = scheme.primary,
                    activeTrackColor = scheme.primary,
                    inactiveTrackColor = scheme.surfaceVariant
                ),
                modifier = Modifier.testTag("trim_range_slider")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text("START", style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
                    Text(
                        text = FormatUtils.formatDuration(editorState.startMs, includeMillis = true),
                        style = MonoTelemetryStyle,
                        color = scheme.primary
                    )
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("DURATION", style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
                    Text(
                        text = FormatUtils.formatDuration(editorState.endMs - editorState.startMs, includeMillis = true),
                        style = MonoTelemetryStyle,
                        color = scheme.onSurface
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("END", style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
                    Text(
                        text = FormatUtils.formatDuration(editorState.endMs, includeMillis = true),
                        style = MonoTelemetryStyle,
                        color = scheme.secondary
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = { onUpdateTrimRange(editorState.startMs - 100L, editorState.endMs) },
                    modifier = Modifier.weight(1f).height(44.dp),
                    shape = RoundedCornerShape(10.dp)
                ) { Text("-100ms S", style = MonoTelemetryStyle) }

                OutlinedButton(
                    onClick = { onUpdateTrimRange(editorState.startMs + 100L, editorState.endMs) },
                    modifier = Modifier.weight(1f).height(44.dp),
                    shape = RoundedCornerShape(10.dp)
                ) { Text("+100ms S", style = MonoTelemetryStyle) }

                OutlinedButton(
                    onClick = { onUpdateTrimRange(editorState.startMs, editorState.endMs - 100L) },
                    modifier = Modifier.weight(1f).height(44.dp),
                    shape = RoundedCornerShape(10.dp)
                ) { Text("-100ms E", style = MonoTelemetryStyle) }

                OutlinedButton(
                    onClick = { onUpdateTrimRange(editorState.startMs, editorState.endMs + 100L) },
                    modifier = Modifier.weight(1f).height(44.dp),
                    shape = RoundedCornerShape(10.dp)
                ) { Text("+100ms E", style = MonoTelemetryStyle) }
            }

            Spacer(modifier = Modifier.height(14.dp))

            when (val exportState = editorState.exportState) {
                is TrimExportState.Exporting -> {
                    Text(exportState.statusText, style = MonoTelemetryStyle, color = scheme.primary)
                    Spacer(modifier = Modifier.height(8.dp))
                    SpectrumProgressBar(progress = exportState.progress)
                }
                is TrimExportState.Completed -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = accents.successAccent)
                            Text("Exported cleanly!", style = MaterialTheme.typography.titleSmall, color = accents.successAccent)
                        }
                        Button(
                            onClick = { onPlayExported(exportState.exportedItem) },
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = scheme.primary, contentColor = scheme.onPrimary)
                        ) {
                            Text("Play Clip")
                        }
                    }
                }
                is TrimExportState.Error -> {
                    Text(exportState.message, style = MaterialTheme.typography.bodySmall, color = accents.errorAccent)
                    Spacer(modifier = Modifier.height(8.dp))
                    Button(
                        onClick = onExportTrim,
                        modifier = Modifier.fillMaxWidth().height(50.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = scheme.primary, contentColor = scheme.onPrimary)
                    ) {
                        Text("Retry Export", fontWeight = FontWeight.Bold)
                    }
                }
                TrimExportState.Idle -> {
                    Button(
                        onClick = onExportTrim,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("export_trimmed_button"),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = scheme.primary, contentColor = scheme.onPrimary)
                    ) {
                        Icon(Icons.Default.ContentCut, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Export Original Quality (No Watermark)", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
