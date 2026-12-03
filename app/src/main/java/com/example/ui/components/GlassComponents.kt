package com.example.ui.components

import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.HdrOn
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.RadioButtonChecked
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.core.FormatUtils
import com.example.core.LocalMediaInspector
import com.example.data.local.DownloadItemEntity
import com.example.data.model.HdrFormat
import com.example.data.model.InspectedMedia
import com.example.data.model.QualityTier
import com.example.ui.theme.LocalAppColors
import com.example.ui.theme.MonoTelemetryStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun WaveBackdropBackground(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val accents = LocalAppColors.current
    val scheme = MaterialTheme.colorScheme

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                if (accents.isDark) {
                    Brush.verticalGradient(listOf(scheme.background, scheme.background))
                } else {
                    Brush.verticalGradient(
                        colors = listOf(
                            Color(0xFFF6FAFF),
                            Color(0xFFEDF4FF),
                            Color(0xFFE3EEFF)
                        )
                    )
                }
            )
    ) {
        if (!accents.isDark) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height

                // Soft upper-right highlight glow
                drawCircle(
                    color = Color(0x88FFFFFF),
                    radius = w * 0.55f,
                    center = Offset(w * 0.85f, h * 0.12f)
                )

                // Back layered wave near bottom
                val wave1 = Path().apply {
                    moveTo(0f, h * 0.74f)
                    cubicTo(
                        w * 0.28f, h * 0.67f,
                        w * 0.58f, h * 0.80f,
                        w, h * 0.69f
                    )
                    lineTo(w, h)
                    lineTo(0f, h)
                    close()
                }
                drawPath(path = wave1, color = Color(0x85D2E4FF))

                // Foreground deeper sky-blue wave
                val wave2 = Path().apply {
                    moveTo(0f, h * 0.84f)
                    cubicTo(
                        w * 0.34f, h * 0.77f,
                        w * 0.70f, h * 0.89f,
                        w, h * 0.78f
                    )
                    lineTo(w, h)
                    lineTo(0f, h)
                    close()
                }
                drawPath(path = wave2, color = Color(0x99C4DCFF))
            }
        }
        content()
    }
}

@Composable
fun BrandAppIconMark(modifier: Modifier = Modifier) {
    Box(modifier = modifier.size(50.dp)) {
        Box(
            modifier = Modifier
                .size(46.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(
                    Brush.linearGradient(
                        colors = listOf(Color(0xFF2196FF), Color(0xFF0A66FF), Color(0xFF064BD0))
                    )
                ),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "f",
                color = Color.White,
                fontSize = 31.sp,
                fontWeight = FontWeight.ExtraBold
            )
        }
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .size(21.dp)
                .clip(CircleShape)
                .background(Color.White)
                .padding(2.dp)
                .clip(CircleShape)
                .background(Color(0xFF0A66FF)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.Download,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(12.dp)
            )
        }
    }
}

@Composable
fun HeroDownloadCubeIllustration(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.size(86.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val c = Offset(size.width * 0.52f, size.height * 0.52f)
            drawCircle(
                color = Color.White.copy(alpha = 0.14f),
                radius = size.minDimension * 0.48f,
                center = c,
                style = Stroke(width = 1.6.dp.toPx())
            )
            drawCircle(
                color = Color(0x558AE6FF),
                radius = size.minDimension * 0.39f,
                center = c,
                style = Stroke(width = 2.dp.toPx())
            )
        }
        Box(
            modifier = Modifier
                .size(62.dp)
                .rotate(-8f)
                .clip(RoundedCornerShape(18.dp))
                .background(
                    Brush.linearGradient(
                        colors = listOf(
                            Color(0xFF56B7FF),
                            Color(0xFF1576FF),
                            Color(0xFF0648C4)
                        )
                    )
                )
                .border(1.5.dp, Color.White.copy(alpha = 0.55f), RoundedCornerShape(18.dp)),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.size(32.dp)) {
                val stroke = 3.6.dp.toPx()
                val w = size.width
                val h = size.height

                // Downward arrow shaft
                drawLine(
                    color = Color.White,
                    start = Offset(w * 0.5f, h * 0.12f),
                    end = Offset(w * 0.5f, h * 0.62f),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round
                )
                // Arrow chevron
                val chevron = Path().apply {
                    moveTo(w * 0.28f, h * 0.44f)
                    lineTo(w * 0.5f, h * 0.66f)
                    lineTo(w * 0.72f, h * 0.44f)
                }
                drawPath(
                    path = chevron,
                    color = Color.White,
                    style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
                // Tray bracket
                val tray = Path().apply {
                    moveTo(w * 0.14f, h * 0.66f)
                    lineTo(w * 0.14f, h * 0.86f)
                    lineTo(w * 0.86f, h * 0.86f)
                    lineTo(w * 0.86f, h * 0.66f)
                }
                drawPath(
                    path = tray,
                    color = Color.White,
                    style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
            }
        }
    }
}

@Composable
fun AmoledGlassCard(
    modifier: Modifier = Modifier,
    highlightAccent: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    val accents = LocalAppColors.current
    val borderBrush = if (highlightAccent) {
        Brush.linearGradient(
            listOf(
                accents.cyanAccent.copy(alpha = 0.62f),
                accents.cobaltAccent.copy(alpha = 0.45f),
                accents.violetAccent.copy(alpha = 0.45f)
            )
        )
    } else {
        Brush.linearGradient(listOf(accents.cardBorder, accents.cardBorder.copy(alpha = 0.55f)))
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, borderBrush, RoundedCornerShape(22.dp)),
        shape = RoundedCornerShape(22.dp),
        color = accents.glassSurface,
        tonalElevation = if (accents.isDark) 0.dp else 1.dp,
        shadowElevation = if (accents.isDark) 0.dp else 6.dp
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
fun OverlayMediaPill(
    text: String,
    accentColor: Color = Color.White,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xB8090D16))
            .border(0.75.dp, accentColor.copy(alpha = 0.55f), RoundedCornerShape(8.dp))
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = accentColor,
            fontWeight = FontWeight.Bold,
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
            animation = tween(durationMillis = 1250, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "shimmer_float"
    )
    val sweep by transition.animateFloat(
        initialValue = -0.3f,
        targetValue = 1.3f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "bar_sweep"
    )

    val barBrush = Brush.horizontalGradient(
        colors = listOf(accents.cyanAccent, accents.cobaltAccent, accents.violetAccent)
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(9.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
    ) {
        if (indeterminate) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.32f + (shimmerOffset * 0.50f))
                    .height(9.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(barBrush)
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxWidth(animatedProgress.coerceAtLeast(0.01f))
                    .height(9.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(barBrush)
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val x = size.width * sweep
                    drawCircle(
                        color = Color.White.copy(alpha = 0.28f),
                        radius = size.height * 2.2f,
                        center = Offset(x, size.height / 2f)
                    )
                }
            }
        }
    }
}

@Composable
fun RadialProgressGauge(
    progress: Float,
    indeterminate: Boolean,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    val scheme = MaterialTheme.colorScheme
    val animatedProgress by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = spring(dampingRatio = 0.85f, stiffness = 320f),
        label = "radial_progress"
    )
    val transition = rememberInfiniteTransition(label = "radial_spin")
    val startAngle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "spin_angle"
    )

    Box(modifier = modifier.size(52.dp), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokeWidth = 5.dp.toPx()
            drawArc(
                color = scheme.surfaceVariant,
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
            )
            if (indeterminate) {
                drawArc(
                    color = accentColor,
                    startAngle = startAngle,
                    sweepAngle = 110f,
                    useCenter = false,
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                )
            } else {
                drawArc(
                    color = accentColor,
                    startAngle = -90f,
                    sweepAngle = (animatedProgress * 360f).coerceAtLeast(6f),
                    useCenter = false,
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                )
            }
        }
        Text(
            text = if (indeterminate) "•••" else "${(animatedProgress * 100).toInt()}%",
            style = MonoTelemetryStyle,
            fontWeight = FontWeight.Bold,
            color = scheme.onSurface
        )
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
        // Cinema Thumbnail Header
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(16.dp))
                .background(scheme.surfaceVariant)
        ) {
            if (!media.thumbnailUrl.isNullOrBlank()) {
                AsyncImage(
                    model = media.thumbnailUrl,
                    contentDescription = "Video thumbnail",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.HighQuality,
                        contentDescription = null,
                        tint = accents.cyanAccent,
                        modifier = Modifier.size(44.dp)
                    )
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color(0x22000000), Color(0xCC060912))
                        )
                    )
                    .padding(12.dp)
            ) {
                Row(
                    modifier = Modifier.align(Alignment.TopStart),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OverlayMediaPill(selected.tierLabel, Color(0xFF4DE8FF))
                    OverlayMediaPill(selected.hdrFormat.badge, if (selected.hdrFormat.isHdr) Color(0xFFFFCA28) else Color.White)
                    OverlayMediaPill(selected.fpsLabel, Color(0xFFC4B5FD))
                }
                if (media.durationMs > 0L) {
                    OverlayMediaPill(
                        text = FormatUtils.formatDuration(media.durationMs),
                        accentColor = Color.White,
                        modifier = Modifier.align(Alignment.BottomEnd)
                    )
                }
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(end = 68.dp)
                ) {
                    Text(
                        text = media.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${media.author} • ${media.extractionSource}",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFFD5E1F2),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // 2-Column Telemetry Matrix
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SpecMetricTile(
                    icon = Icons.Default.HighQuality,
                    label = "Resolution",
                    value = selected.resolutionLabel,
                    modifier = Modifier.weight(1f)
                )
                SpecMetricTile(
                    icon = Icons.Default.Speed,
                    label = "Frame Rate",
                    value = selected.fpsLabel,
                    modifier = Modifier.weight(1f)
                )
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SpecMetricTile(
                    icon = Icons.Default.HdrOn,
                    label = "HDR / Color",
                    value = "${selected.hdrFormat.badge} • ${selected.bitDepth}b",
                    modifier = Modifier.weight(1f)
                )
                SpecMetricTile(
                    icon = Icons.Default.Storage,
                    label = "Est. Size",
                    value = if (selected.fileSizeBytes > 0L) FormatUtils.formatBytes(selected.fileSizeBytes) else selected.fileExtension.uppercase(),
                    modifier = Modifier.weight(1f)
                )
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SpecMetricTile(
                    icon = Icons.Default.Memory,
                    label = "Video / Audio",
                    value = "${selected.videoCodec} / ${selected.audioCodec}",
                    modifier = Modifier.weight(1f)
                )
                SpecMetricTile(
                    icon = Icons.Default.GraphicEq,
                    label = "Bitrate",
                    value = FormatUtils.formatBitrate(selected.bitrateBps),
                    modifier = Modifier.weight(1f)
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(
                    (if (selected.isHardwareSupported) accents.successAccent else accents.warningAccent)
                        .copy(alpha = 0.11f)
                )
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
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
                color = if (selected.isHardwareSupported) accents.successAccent else accents.warningAccent,
                modifier = Modifier.weight(1f)
            )
            TelemetryBadge("NO WATERMARK", accents.successAccent)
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
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onSelectStream(stream.id) }
                            .testTag("stream_option_${stream.qualityTier.name.lowercase()}"),
                        shape = RoundedCornerShape(14.dp),
                        color = if (isSelected) scheme.primary.copy(alpha = 0.12f) else scheme.surfaceVariant,
                        border = BorderStroke(
                            1.2.dp,
                            if (isSelected) scheme.primary else accents.cardBorder
                        )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Icon(
                                imageVector = if (isSelected) Icons.Default.RadioButtonChecked else Icons.Default.RadioButtonUnchecked,
                                contentDescription = null,
                                tint = if (isSelected) scheme.primary else accents.textMuted,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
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
                            TelemetryBadge(
                                text = if (stream.fileSizeBytes > 0L) FormatUtils.formatBytes(stream.fileSizeBytes) else stream.fileExtension.uppercase(),
                                accentColor = if (isSelected) scheme.primary else accents.textMuted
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
fun SpecMetricTile(
    icon: ImageVector,
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    val accents = LocalAppColors.current
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(scheme.surfaceVariant)
            .padding(horizontal = 10.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(CircleShape)
                .background(scheme.primary.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = scheme.primary, modifier = Modifier.size(15.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(text = label, style = MaterialTheme.typography.labelSmall, color = accents.textMuted, maxLines = 1)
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
}

@Composable
fun VideoPosterImage(
    item: DownloadItemEntity,
    contentDescription: String?,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var extractedBitmap by remember(item.id, item.thumbnailUrl, item.localFilePath) {
        mutableStateOf<ImageBitmap?>(null)
    }

    val remoteThumbUrl = remember(item.thumbnailUrl) {
        item.thumbnailUrl?.takeIf { it.startsWith("https://") || it.startsWith("http://") }
    }

    LaunchedEffect(item.id, item.thumbnailUrl, item.localFilePath, item.mediaStoreUri) {
        val bitmap = withContext(Dispatchers.IO) {
            val localThumb = item.thumbnailUrl
                ?.takeIf { !it.startsWith("http") && !it.startsWith("content://") }
                ?.let { File(it) }
                ?.takeIf { it.exists() && it.length() > 0L && it.extension.lowercase() in setOf("jpg", "jpeg", "png", "webp") }
            val thumbPath = localThumb?.absolutePath ?: LocalMediaInspector.extractAndSavePosterThumbnail(
                context = context,
                id = item.id,
                localFilePath = item.localFilePath,
                contentUri = item.mediaStoreUri?.let { Uri.parse(it) }
            )
            thumbPath?.let { path ->
                runCatching { BitmapFactory.decodeFile(path)?.asImageBitmap() }.getOrNull()
            }
        }
        if (bitmap != null) {
            extractedBitmap = bitmap
        }
    }

    when {
        extractedBitmap != null -> {
            Image(
                bitmap = extractedBitmap!!,
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = modifier
            )
        }
        remoteThumbUrl != null -> {
            AsyncImage(
                model = remoteThumbUrl,
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = modifier
            )
        }
        else -> {
            Box(modifier = modifier, contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Default.VideoLibrary,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(36.dp)
                )
            }
        }
    }
}
