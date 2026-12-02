package com.example.ui.components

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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.NewReleases
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.core.FormatUtils
import com.example.ui.theme.LocalAppColors
import com.example.ui.theme.MonoTelemetryStyle
import com.example.update.RemoteVersionInfo
import com.example.update.UpdateCheckStage
import com.example.update.UpdateCheckState

@Composable
fun AutoUpdateCard(
    updateState: UpdateCheckState,
    onCheckForUpdates: () -> Unit,
    onOpenUpdateCenter: (RemoteVersionInfo) -> Unit,
    onDownloadUpdate: (RemoteVersionInfo) -> Unit,
    modifier: Modifier = Modifier
) {
    val scheme = MaterialTheme.colorScheme
    val accents = LocalAppColors.current

    AmoledGlassCard(
        modifier = modifier.testTag("auto_update_card"),
        highlightAccent = updateState is UpdateCheckState.UpdateAvailable || updateState is UpdateCheckState.Checking
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(scheme.primary.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.SystemUpdate,
                        contentDescription = null,
                        tint = scheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Column {
                    Text(
                        text = "Auto Release Updates",
                        style = MaterialTheme.typography.titleMedium,
                        color = scheme.onSurface
                    )
                    Text(
                        text = "v${BuildConfig.VERSION_NAME} • Build ${BuildConfig.VERSION_CODE}",
                        style = MonoTelemetryStyle,
                        color = scheme.onSurfaceVariant
                    )
                }
            }
            TelemetryBadge("AUTO DETECT", accents.cyanAccent)
        }

        Spacer(modifier = Modifier.height(14.dp))

        when (updateState) {
            is UpdateCheckState.Checking -> {
                UpdateCheckingPanel(stage = updateState.stage)
            }
            is UpdateCheckState.UpToDate -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(accents.successAccent.copy(alpha = 0.11f))
                        .border(1.dp, accents.successAccent.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.CloudDone,
                        contentDescription = null,
                        tint = accents.successAccent,
                        modifier = Modifier.size(24.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Up to Date (v${updateState.currentVersionName})",
                            style = MaterialTheme.typography.titleSmall,
                            color = accents.successAccent
                        )
                        Text(
                            text = "Verified against ${updateState.channelLabel} (latest v${updateState.remoteVersionName}).",
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant
                        )
                    }
                }
            }
            is UpdateCheckState.UpdateAvailable -> {
                UpdateAvailableInlineCard(
                    currentVersionName = updateState.currentVersionName,
                    remote = updateState.remote,
                    onOpenUpdateCenter = { onOpenUpdateCenter(updateState.remote) },
                    onDownloadClick = { onDownloadUpdate(updateState.remote) }
                )
            }
            is UpdateCheckState.Error -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(accents.errorAccent.copy(alpha = 0.10f))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "Auto-Check Incomplete",
                        style = MaterialTheme.typography.titleSmall,
                        color = accents.errorAccent
                    )
                    Text(
                        text = updateState.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant
                    )
                }
            }
            UpdateCheckState.Idle -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(scheme.surfaceVariant)
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Default.CloudSync, contentDescription = null, tint = scheme.primary)
                    Text(
                        text = "Automatically checks the official signed release channel without manual links.",
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        OutlinedButton(
            onClick = onCheckForUpdates,
            enabled = updateState !is UpdateCheckState.Checking,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("check_updates_button"),
            shape = RoundedCornerShape(12.dp)
        ) {
            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(if (updateState is UpdateCheckState.Checking) "Checking Releases..." else "Auto-Check for Updates")
        }
    }
}

@Composable
private fun UpdateCheckingPanel(stage: UpdateCheckStage) {
    val scheme = MaterialTheme.colorScheme
    val accents = LocalAppColors.current
    val transition = rememberInfiniteTransition(label = "update_scan")
    val angle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1350, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "update_orbit"
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(scheme.surfaceVariant)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(modifier = Modifier.size(44.dp), contentAlignment = Alignment.Center) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawCircle(
                        color = accents.cardBorder,
                        style = Stroke(width = 3.dp.toPx())
                    )
                    drawArc(
                        color = accents.cyanAccent,
                        startAngle = angle,
                        sweepAngle = 110f,
                        useCenter = false,
                        style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
                    )
                }
                Icon(Icons.Default.CloudSync, contentDescription = null, tint = scheme.primary, modifier = Modifier.size(18.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Scanning Signed Releases...",
                    style = MaterialTheme.typography.titleSmall,
                    color = scheme.onSurface
                )
                Text(
                    text = stage.label,
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.primary
                )
            }
        }

        SpectrumProgressBar(progress = 0f, indeterminate = true)

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            UpdateCheckStage.entries.forEach { step ->
                val reached = step.ordinal <= stage.ordinal
                val done = step.ordinal < stage.ordinal
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = when {
                            done -> accents.successAccent
                            reached -> scheme.primary
                            else -> accents.textMuted.copy(alpha = 0.4f)
                        },
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = step.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (reached) scheme.onSurface else accents.textMuted
                    )
                }
            }
        }
    }
}

@Composable
private fun UpdateAvailableInlineCard(
    currentVersionName: String,
    remote: RemoteVersionInfo,
    onOpenUpdateCenter: () -> Unit,
    onDownloadClick: () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val accents = LocalAppColors.current

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(
                Brush.linearGradient(
                    listOf(
                        accents.cyanAccent.copy(alpha = 0.13f),
                        accents.cobaltAccent.copy(alpha = 0.10f)
                    )
                )
            )
            .border(1.dp, accents.cyanAccent.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.NewReleases, contentDescription = null, tint = accents.successAccent)
                Text(
                    text = "v${remote.versionName} Available",
                    style = MaterialTheme.typography.titleMedium,
                    color = scheme.onSurface,
                    fontWeight = FontWeight.Bold
                )
            }
            TelemetryBadge("v$currentVersionName → v${remote.versionName}", accents.successAccent)
        }

        if (remote.releaseNotes.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                remote.releaseNotes.take(3).forEach { note ->
                    Text(
                        text = "• $note",
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = onDownloadClick,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("download_update_button"),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = scheme.primary, contentColor = scheme.onPrimary)
            ) {
                Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Download Release", fontWeight = FontWeight.Bold)
            }
            OutlinedButton(
                onClick = onOpenUpdateCenter,
                modifier = Modifier.height(48.dp),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text("Details")
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UpdateReleaseSheet(
    currentVersionName: String,
    currentVersionCode: Int,
    remote: RemoteVersionInfo,
    onDismiss: () -> Unit,
    onDownloadClick: () -> Unit,
    onOpenReleasePage: () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val accents = LocalAppColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = scheme.surface,
        contentColor = scheme.onSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 22.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Gradient Release Header
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(
                        Brush.linearGradient(
                            listOf(Color(0xFF0A1628), Color(0xFF0F294A), Color(0xFF1A1744))
                        )
                    )
                    .padding(18.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = Color(0xFF4DE8FF), modifier = Modifier.size(20.dp))
                        OverlayMediaPill("OFFICIAL SIGNED UPDATE", Color(0xFF4DE8FF))
                    }
                    Text(
                        text = "Facebook Downloader Pro v${remote.versionName}",
                        style = MaterialTheme.typography.titleLarge,
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OverlayMediaPill("Installed: v$currentVersionName ($currentVersionCode)", Color(0xFFD5E1F2))
                        OverlayMediaPill("New: v${remote.versionName}", Color(0xFF00E676))
                    }
                }
            }

            // Package & Signing Telemetry Grid
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SpecMetricTile(
                    icon = Icons.Default.Storage,
                    label = "Release APK Size",
                    value = if (remote.apkSizeBytes > 0L) FormatUtils.formatBytes(remote.apkSizeBytes) else remote.apkName.ifBlank { "Signed APK" },
                    modifier = Modifier.weight(1f)
                )
                SpecMetricTile(
                    icon = Icons.Default.VerifiedUser,
                    label = "Upload Key",
                    value = remote.signingKeyAlias.ifBlank { "upload" },
                    modifier = Modifier.weight(1f)
                )
            }

            if (remote.sha256.isNotBlank()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(scheme.surfaceVariant)
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.Shield, contentDescription = null, tint = accents.successAccent, modifier = Modifier.size(16.dp))
                    Text(
                        text = "SHA-256: ${remote.sha256.take(36)}…",
                        style = MonoTelemetryStyle,
                        color = scheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (remote.releaseNotes.isNotEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(scheme.surfaceVariant)
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "What's New in v${remote.versionName}",
                        style = MaterialTheme.typography.titleSmall,
                        color = scheme.onSurface
                    )
                    remote.releaseNotes.forEach { note ->
                        Row(
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = accents.successAccent,
                                modifier = Modifier.padding(top = 2.dp).size(15.dp)
                            )
                            Text(
                                text = note,
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            Button(
                onClick = onDownloadClick,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("sheet_download_update_button"),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = scheme.primary, contentColor = scheme.onPrimary)
            ) {
                Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Download Signed Release v${remote.versionName}", fontWeight = FontWeight.Bold)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onOpenReleasePage) {
                    Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("View Release Notes")
                }
                TextButton(onClick = onDismiss) {
                    Text("Remind Later")
                }
            }
        }
    }
}
