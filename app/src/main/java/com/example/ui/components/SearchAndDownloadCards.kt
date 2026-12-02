package com.example.ui.components

import android.net.Uri
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.core.FormatUtils
import com.example.data.local.DownloadItemEntity
import com.example.data.model.DownloadStatus
import com.example.ui.theme.LocalAppColors
import com.example.ui.theme.MonoTelemetryStyle
import kotlinx.coroutines.delay
import java.io.File

@Composable
fun VideoSearchingPanel(
    targetUrl: String,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scheme = MaterialTheme.colorScheme
    val accents = LocalAppColors.current
    var activeStageIndex by remember(targetUrl) { mutableIntStateOf(0) }

    LaunchedEffect(targetUrl) {
        activeStageIndex = 0
        delay(450L)
        activeStageIndex = 1
        delay(650L)
        activeStageIndex = 2
        delay(750L)
        activeStageIndex = 3
    }

    val stages = listOf(
        "Resolving URL & CDN response headers",
        "Probing MP4 / DASH adaptive streams",
        "Reading real FPS, HDR10/HLG & bit depth",
        "Matching MediaCodec hardware decoder"
    )

    val hostLabel = remember(targetUrl) {
        runCatching { Uri.parse(targetUrl).host?.removePrefix("www.") }.getOrNull()
            ?.takeIf { it.isNotBlank() } ?: "Media Endpoint"
    }

    val transition = rememberInfiniteTransition(label = "search_radar")
    val pulse by transition.animateFloat(
        initialValue = 0.25f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1300),
            repeatMode = RepeatMode.Restart
        ),
        label = "radar_pulse"
    )
    val sweepAngle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "radar_sweep"
    )

    AmoledGlassCard(
        modifier = modifier.testTag("video_searching_panel"),
        highlightAccent = true
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(modifier = Modifier.size(62.dp), contentAlignment = Alignment.Center) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val maxRadius = size.minDimension / 2f
                    drawCircle(
                        color = accents.cyanAccent.copy(alpha = (1f - pulse) * 0.45f),
                        radius = maxRadius * pulse
                    )
                    drawArc(
                        color = accents.cyanAccent,
                        startAngle = sweepAngle,
                        sweepAngle = 100f,
                        useCenter = false,
                        style = Stroke(width = 3.dp.toPx())
                    )
                    drawArc(
                        color = accents.cobaltAccent.copy(alpha = 0.55f),
                        startAngle = sweepAngle + 180f,
                        sweepAngle = 70f,
                        useCenter = false,
                        style = Stroke(width = 2.dp.toPx())
                    )
                }
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(scheme.primary.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = "Searching video streams",
                        tint = scheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Inspecting Stream",
                        style = MaterialTheme.typography.titleMedium,
                        color = scheme.onSurface,
                        fontWeight = FontWeight.Bold
                    )
                    TelemetryBadge(hostLabel, accents.cyanAccent)
                }
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = targetUrl,
                    style = MonoTelemetryStyle,
                    color = accents.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))
        SpectrumProgressBar(progress = 0f, indeterminate = true)
        Spacer(modifier = Modifier.height(14.dp))

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(scheme.surfaceVariant)
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            stages.forEachIndexed { index, label ->
                val done = index < activeStageIndex
                val active = index == activeStageIndex
                val dotColor = when {
                    done -> accents.successAccent
                    active -> scheme.primary
                    else -> accents.textMuted.copy(alpha = 0.45f)
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (done) {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = null,
                            tint = accents.successAccent,
                            modifier = Modifier.size(16.dp)
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(16.dp)
                                .padding(3.dp)
                                .clip(CircleShape)
                                .background(dotColor)
                        )
                    }
                    Text(
                        text = label,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (active || done) scheme.onSurface else accents.textMuted
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextButton(
                onClick = onCancel,
                modifier = Modifier.testTag("cancel_analysis_button")
            ) {
                Icon(Icons.Default.Cancel, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Cancel Search")
            }
        }
    }
}

@Composable
fun ActiveDownloadCard(
    item: DownloadItemEntity,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onRetry: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scheme = MaterialTheme.colorScheme
    val accents = LocalAppColors.current
    val isDownloading = item.status == DownloadStatus.DOWNLOADING
    val isVerifying = item.status == DownloadStatus.VERIFYING
    val isIndeterminate = (isDownloading && item.totalBytes <= 0L) || isVerifying
    val statusColor = when (item.status) {
        DownloadStatus.DOWNLOADING -> accents.cyanAccent
        DownloadStatus.VERIFYING -> accents.successAccent
        DownloadStatus.PAUSED -> accents.warningAccent
        DownloadStatus.FAILED -> accents.errorAccent
        else -> accents.cobaltAccent
    }

    AmoledGlassCard(
        modifier = modifier.testTag("queue_item_${item.id}"),
        highlightAccent = isDownloading || isVerifying
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            RadialProgressGauge(
                progress = item.progressFraction,
                indeterminate = isIndeterminate,
                accentColor = statusColor
            )

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = scheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(3.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    TelemetryBadge(item.qualityTier.displayName, accents.cobaltAccent)
                    HdrBadge(item.hdrFormat)
                    TelemetryBadge(item.status.label, statusColor)
                }
            }

            val thumbModel = item.localFilePath?.let { File(it) }?.takeIf { it.exists() } ?: item.thumbnailUrl
            if (thumbModel != null) {
                AsyncImage(
                    model = thumbModel,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(width = 56.dp, height = 42.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(scheme.surfaceVariant)
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        SpectrumProgressBar(
            progress = item.progressFraction,
            indeterminate = isIndeterminate
        )

        Spacer(modifier = Modifier.height(10.dp))

        // 3-Column Live Telemetry Strip
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            DownloadMetricChip(
                icon = Icons.Default.Speed,
                label = "Speed",
                value = if (isDownloading) FormatUtils.formatSpeedMbPerSec(item.speedBytesPerSec) else item.status.label,
                modifier = Modifier.weight(1f)
            )
            DownloadMetricChip(
                icon = Icons.Default.Storage,
                label = "Size",
                value = if (item.totalBytes > 0L) {
                    "${FormatUtils.formatBytes(item.downloadedBytes)} / ${FormatUtils.formatBytes(item.totalBytes)}"
                } else {
                    FormatUtils.formatBytes(item.downloadedBytes)
                },
                modifier = Modifier.weight(1.25f)
            )
            DownloadMetricChip(
                icon = Icons.Default.Timer,
                label = "ETA",
                value = if (isDownloading) FormatUtils.formatEta(item.etaSeconds) else "${(item.progressFraction * 100).toInt()}%",
                modifier = Modifier.weight(0.85f)
            )
        }

        // Pipeline Stepper
        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(scheme.surfaceVariant)
                .padding(horizontal = 10.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            PipelinePill("1. Bitstream", active = isDownloading, done = isVerifying)
            PipelinePill("2. SHA-256 Check", active = isVerifying, done = false)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Icon(Icons.Default.Shield, contentDescription = null, tint = accents.successAccent, modifier = Modifier.size(13.dp))
                Text("Zero Watermark", style = MaterialTheme.typography.labelSmall, color = accents.successAccent)
            }
        }

        if (!item.errorMessage.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = item.errorMessage,
                style = MaterialTheme.typography.bodySmall,
                color = accents.errorAccent
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            when (item.status) {
                DownloadStatus.DOWNLOADING, DownloadStatus.QUEUED -> {
                    OutlinedButton(
                        onClick = onPause,
                        modifier = Modifier.weight(1f).height(46.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.Pause, contentDescription = "Pause download", modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Pause")
                    }
                }
                DownloadStatus.PAUSED -> {
                    Button(
                        onClick = onResume,
                        modifier = Modifier.weight(1f).height(46.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = scheme.primary, contentColor = scheme.onPrimary)
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = "Resume download", modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Resume")
                    }
                }
                DownloadStatus.FAILED, DownloadStatus.CANCELLED -> {
                    Button(
                        onClick = onRetry,
                        modifier = Modifier.weight(1f).height(46.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = scheme.secondary, contentColor = scheme.onSecondary)
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = "Retry download", modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Retry")
                    }
                }
                else -> {}
            }

            OutlinedButton(
                onClick = onCancel,
                modifier = Modifier.height(46.dp),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Default.Cancel, contentDescription = "Cancel download", tint = accents.errorAccent, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Remove", color = accents.errorAccent)
            }
        }
    }
}

@Composable
private fun DownloadMetricChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    val scheme = MaterialTheme.colorScheme
    val accents = LocalAppColors.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(scheme.surfaceVariant)
            .padding(horizontal = 8.dp, vertical = 6.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Icon(icon, contentDescription = null, tint = accents.textMuted, modifier = Modifier.size(12.dp))
            Text(label, style = MaterialTheme.typography.labelSmall, color = accents.textMuted, maxLines = 1)
        }
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = value,
            style = MonoTelemetryStyle,
            fontWeight = FontWeight.SemiBold,
            color = scheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun PipelinePill(
    label: String,
    active: Boolean,
    done: Boolean
) {
    val accents = LocalAppColors.current
    val color = when {
        done -> accents.successAccent
        active -> MaterialTheme.colorScheme.primary
        else -> accents.textMuted
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Icon(
            imageVector = if (done) Icons.Default.Verified else Icons.Default.Radar,
            contentDescription = null,
            tint = color,
            modifier = Modifier.size(13.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (active || done) FontWeight.SemiBold else FontWeight.Normal,
            color = color
        )
    }
}
