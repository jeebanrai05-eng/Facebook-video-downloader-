package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.HdrOn
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.core.FormatUtils
import com.example.data.model.HdrFormat
import com.example.data.model.InspectedMedia
import com.example.data.model.QualityTier
import com.example.ui.theme.LocalAppColors
import com.example.ui.theme.MonoTelemetryStyle

@Composable
fun AmoledGlassCard(
    modifier: Modifier = Modifier,
    highlightAccent: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    val accents = LocalAppColors.current
    val scheme = MaterialTheme.colorScheme
    val borderBrush = if (highlightAccent) {
        Brush.linearGradient(
            listOf(
                accents.cyanAccent.copy(alpha = 0.65f),
                accents.cobaltAccent.copy(alpha = 0.45f),
                accents.violetAccent.copy(alpha = 0.55f)
            )
        )
    } else {
        Brush.linearGradient(listOf(accents.cardBorder, accents.cardBorder.copy(alpha = 0.5f)))
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, borderBrush, RoundedCornerShape(20.dp)),
        shape = RoundedCornerShape(20.dp),
        color = accents.glassSurface,
        tonalElevation = if (accents.isDark) 0.dp else 2.dp,
        shadowElevation = if (accents.isDark) 0.dp else 2.dp
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            content = content
        )
    }
}

@Composable
fun TelemetryBadge(
    text: String,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(accentColor.copy(alpha = 0.13f))
            .border(0.75.dp, accentColor.copy(alpha = 0.42f), RoundedCornerShape(8.dp))
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = accentColor,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

@Composable
fun HdrBadge(hdrFormat: HdrFormat, modifier: Modifier = Modifier) {
    val accents = LocalAppColors.current
    val color = when (hdrFormat) {
        HdrFormat.HDR10_PLUS -> accents.hdrAccent
        HdrFormat.HDR10 -> accents.hdrAccent
        HdrFormat.HLG -> accents.cyanAccent
        HdrFormat.DOLBY_VISION -> accents.dolbyAccent
        HdrFormat.SDR -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    TelemetryBadge(text = hdrFormat.badge, accentColor = color, modifier = modifier)
}

@Composable
fun SpectrumProgressBar(
    progress: Float,
    indeterminate: Boolean = false,
    modifier: Modifier = Modifier
) {
    val accents = LocalAppColors.current
    val animatedProgress by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = spring(dampingRatio = 0.85f, stiffness = 320f),
        label = "download_progress"
    )
    val transition = rememberInfiniteTransition(label = "shimmer")
    val shimmerOffset by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "shimmer_float"
    )

    val barBrush = Brush.horizontalGradient(
        colors = listOf(accents.cyanAccent, accents.cobaltAccent, accents.violetAccent)
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(8.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
    ) {
        if (indeterminate) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.35f + (shimmerOffset * 0.45f))
                    .height(8.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(barBrush)
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxWidth(animatedProgress)
                    .height(8.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(barBrush)
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun QualityInfoPanel(
    media: InspectedMedia,
    selectedStreamId: String,
    onSelectStream: (String) -> Unit,
    onDownloadClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accents = LocalAppColors.current
    val scheme = MaterialTheme.colorScheme
    val selected = media.streams.firstOrNull { it.id == selectedStreamId } ?: media.streams.firstOrNull()
    if (selected == null) return

    AmoledGlassCard(
        modifier = modifier.testTag("quality_info_panel"),
        highlightAccent = true
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (!media.thumbnailUrl.isNullOrBlank()) {
                AsyncImage(
                    model = media.thumbnailUrl,
                    contentDescription = "Video thumbnail",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(width = 96.dp, height = 64.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(scheme.surfaceVariant)
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(width = 96.dp, height = 64.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(scheme.surfaceVariant),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.HighQuality,
                        contentDescription = null,
                        tint = accents.cyanAccent
                    )
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = media.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = scheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "${media.author} • ${FormatUtils.formatDuration(media.durationMs)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = media.extractionSource,
                    style = MaterialTheme.typography.labelSmall,
                    color = accents.cyanAccent
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            TelemetryBadge(
                text = selected.tierLabel,
                accentColor = when (selected.qualityTier) {
                    QualityTier.UHD_8K, QualityTier.UHD_4K -> accents.cyanAccent
                    QualityTier.QHD_2K, QualityTier.FHD_1080P -> accents.cobaltAccent
                    else -> scheme.onSurfaceVariant
                }
            )
            HdrBadge(hdrFormat = selected.hdrFormat)
            TelemetryBadge(text = selected.fpsLabel, accentColor = accents.violetAccent)
            TelemetryBadge(text = selected.fileExtension.uppercase(), accentColor = accents.successAccent)
        }

        Spacer(modifier = Modifier.height(14.dp))

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(scheme.surfaceVariant)
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SpecRow(Icons.Default.HighQuality, "Resolution", "${selected.resolutionLabel} (${selected.qualityTier.displayName})")
            SpecRow(Icons.Default.Speed, "Frame Rate", selected.fpsLabel)
            SpecRow(Icons.Default.HdrOn, "HDR / Color", "${selected.colorSpaceLabel} • ${selected.bitDepth}-bit")
            SpecRow(Icons.Default.Memory, "Video Codec", selected.videoCodec)
            SpecRow(Icons.Default.GraphicEq, "Audio Codec", selected.audioCodec)
            SpecRow(Icons.Default.Speed, "Bitrate", FormatUtils.formatBitrate(selected.bitrateBps))
            SpecRow(
                Icons.Default.Storage,
                "Est. Download Size",
                if (selected.fileSizeBytes > 0L) FormatUtils.formatBytes(selected.fileSizeBytes) else "Server streaming size"
            )
            SpecRow(Icons.Default.Shield, "Watermark Policy", "Original Bitstream • Zero Added Watermark")
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = if (selected.isHardwareSupported) Icons.Default.CheckCircle else Icons.Default.WarningAmber,
                contentDescription = null,
                tint = if (selected.isHardwareSupported) accents.successAccent else accents.warningAccent,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = selected.hardwareNote,
                style = MaterialTheme.typography.bodySmall,
                color = if (selected.isHardwareSupported) accents.successAccent else accents.warningAccent
            )
        }

        if (media.streams.size > 1) {
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = "Available Probed Streams (${media.streams.size})",
                style = MaterialTheme.typography.labelLarge,
                color = scheme.onSurface
            )
            Spacer(modifier = Modifier.height(8.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                media.streams.forEach { stream ->
                    val isSelected = stream.id == selected.id
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onSelectStream(stream.id) }
                            .testTag("stream_option_${stream.qualityTier.name.lowercase()}"),
                        shape = RoundedCornerShape(12.dp),
                        color = if (isSelected) accents.cobaltAccent.copy(alpha = 0.14f) else scheme.surfaceVariant,
                        border = BorderStroke(
                            1.dp,
                            if (isSelected) accents.cyanAccent else accents.cardBorder
                        )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stream.tierLabel,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = scheme.onSurface
                                )
                                Text(
                                    text = "${stream.resolutionLabel} • ${stream.fpsLabel} • ${stream.hdrFormat.badge} • ${stream.videoCodec}",
                                    style = MonoTelemetryStyle,
                                    color = scheme.onSurfaceVariant
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (stream.fileSizeBytes > 0L) FormatUtils.formatBytes(stream.fileSizeBytes) else stream.fileExtension.uppercase(),
                                style = MonoTelemetryStyle,
                                color = if (isSelected) accents.cyanAccent else accents.textMuted
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        Button(
            onClick = onDownloadClick,
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .testTag("download_selected_button"),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = scheme.primary,
                contentColor = scheme.onPrimary
            )
        ) {
            Icon(
                imageVector = Icons.Default.Download,
                contentDescription = null,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "Download ${selected.tierLabel}",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun SpecRow(
    icon: ImageVector,
    label: String,
    value: String
) {
    val accents = LocalAppColors.current
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accents.textMuted,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = value,
            style = MonoTelemetryStyle,
            color = scheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
