package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.core.AppSigningInfo
import com.example.core.DeviceMediaCapabilities
import com.example.data.model.HdrFormat
import com.example.data.preferences.EngineSettings
import com.example.data.preferences.ThemeMode
import com.example.ui.components.AmoledGlassCard
import com.example.ui.components.AutoUpdateCard
import com.example.ui.components.HdrBadge
import com.example.ui.components.TelemetryBadge
import com.example.ui.theme.LocalAppColors
import com.example.ui.theme.MonoTelemetryStyle
import com.example.update.RemoteVersionInfo
import com.example.update.UpdateCheckState
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DiagnosticsScreen(
    capabilities: DeviceMediaCapabilities,
    signingInfo: AppSigningInfo,
    settings: EngineSettings,
    updateState: UpdateCheckState,
    onMaxConcurrentChange: (Int) -> Unit,
    onAutoResumeChange: (Boolean) -> Unit,
    onWifiOnlyChange: (Boolean) -> Unit,
    onAutoExportGalleryChange: (Boolean) -> Unit,
    onThemeModeChange: (ThemeMode) -> Unit,
    onCheckForUpdates: () -> Unit,
    onOpenUpdateCenter: (RemoteVersionInfo) -> Unit,
    onOpenUpdateDownload: (RemoteVersionInfo) -> Unit,
    modifier: Modifier = Modifier
) {
    val scheme = MaterialTheme.colorScheme
    val accents = LocalAppColors.current

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(scheme.background)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            text = "System, Updates & Hardware",
            style = MaterialTheme.typography.headlineSmall,
            color = scheme.onBackground
        )

        // Auto-Detect Release Update Card (Zero manual GitHub link inputs)
        AutoUpdateCard(
            updateState = updateState,
            onCheckForUpdates = onCheckForUpdates,
            onOpenUpdateCenter = onOpenUpdateCenter,
            onDownloadUpdate = onOpenUpdateDownload
        )

        // Appearance / Theme Switcher (Light Mode Default)
        AmoledGlassCard(highlightAccent = false) {
            Text(
                text = "Appearance",
                style = MaterialTheme.typography.titleMedium,
                color = scheme.onSurface
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Light Mode is enabled by default. Switch anytime to AMOLED Dark or System.",
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ThemeMode.entries.forEach { mode ->
                    FilterChip(
                        selected = settings.themeMode == mode,
                        onClick = { onThemeModeChange(mode) },
                        label = { Text(mode.label) },
                        shape = RoundedCornerShape(10.dp),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = scheme.primary.copy(alpha = 0.18f),
                            selectedLabelColor = scheme.primary,
                            containerColor = scheme.surfaceVariant,
                            labelColor = scheme.onSurfaceVariant
                        ),
                        modifier = Modifier.testTag("theme_mode_${mode.name.lowercase()}")
                    )
                }
            }
        }

        // Signing Certificate Key Match Card
        AmoledGlassCard {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Default.VerifiedUser, contentDescription = null, tint = accents.successAccent)
                Text(
                    text = "Signing Certificate Keys",
                    style = MaterialTheme.typography.titleMedium,
                    color = scheme.onSurface
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Release Key Alias: upload • Package: ${BuildConfig.APPLICATION_ID}",
                style = MonoTelemetryStyle,
                color = scheme.primary
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Signer: ${if (signingInfo.isDebugSigned) "Debug Keystore (debugConfig)" else "Release Upload Keystore (upload)"}",
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "SHA-256: ${signingInfo.sha256Fingerprint}",
                style = MonoTelemetryStyle,
                color = scheme.onSurface
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "SHA-1: ${signingInfo.sha1Fingerprint}",
                style = MonoTelemetryStyle,
                color = scheme.onSurfaceVariant
            )
        }

        // Display & HDR Capabilities
        AmoledGlassCard {
            Text(
                text = "Display Panel & HDR Output",
                style = MaterialTheme.typography.titleMedium,
                color = scheme.onSurface
            )
            Spacer(modifier = Modifier.height(8.dp))

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (capabilities.displayHdrTypes.isEmpty()) {
                    HdrBadge(HdrFormat.SDR)
                } else {
                    capabilities.displayHdrTypes.forEach { hdr ->
                        HdrBadge(hdr)
                    }
                }
                TelemetryBadge(
                    text = "${capabilities.maxRefreshRateHz}Hz Refresh",
                    accentColor = if (capabilities.supports120Hz) accents.cyanAccent else accents.violetAccent
                )
                if (capabilities.maxLuminanceNits > 0f) {
                    TelemetryBadge(
                        text = "${capabilities.maxLuminanceNits.roundToInt()} nits peak",
                        accentColor = accents.successAccent
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "Supported refresh modes: ${capabilities.supportedRefreshRatesHz.joinToString(", ") { "${it}Hz" }}",
                style = MonoTelemetryStyle,
                color = scheme.onSurfaceVariant
            )
        }

        // Real MediaCodec Hardware Decoders
        AmoledGlassCard {
            Text(
                text = "MediaCodec Hardware Decoders",
                style = MaterialTheme.typography.titleMedium,
                color = scheme.onSurface
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Real hardware limits queried from Android MediaCodecList:",
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(10.dp))

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                capabilities.codecSummaries.forEach { codec ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = codec.displayName,
                                style = MaterialTheme.typography.titleSmall,
                                color = scheme.onSurface
                            )
                            Text(
                                text = "${codec.decoderName} • up to ${codec.maxWidth}x${codec.maxHeight} @ ${codec.maxFpsAt4k}fps",
                                style = MonoTelemetryStyle,
                                color = accents.textMuted
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            TelemetryBadge(
                                text = if (codec.isHardwareAccelerated) "HW" else "SW",
                                accentColor = if (codec.isHardwareAccelerated) accents.successAccent else scheme.onSurfaceVariant
                            )
                            if (codec.supports10BitHdr) {
                                TelemetryBadge("10-BIT", accents.cyanAccent)
                            }
                        }
                    }
                }
            }
        }

        // Download Engine Settings
        AmoledGlassCard {
            Text(
                text = "Download Engine",
                style = MaterialTheme.typography.titleMedium,
                color = scheme.onSurface
            )
            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = "Simultaneous Queue Slots",
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(1, 2, 3, 4).forEach { count ->
                    FilterChip(
                        selected = settings.maxConcurrentDownloads == count,
                        onClick = { onMaxConcurrentChange(count) },
                        label = { Text("$count") },
                        shape = RoundedCornerShape(10.dp),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = scheme.primary.copy(alpha = 0.18f),
                            selectedLabelColor = scheme.primary,
                            containerColor = scheme.surfaceVariant,
                            labelColor = scheme.onSurfaceVariant
                        ),
                        modifier = Modifier.testTag("concurrent_chip_$count")
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            SettingSwitchRow(
                title = "Auto-resume on network recovery",
                subtitle = "Automatically continue paused downloads when connection returns",
                checked = settings.autoResumeOnNetworkRecovery,
                onCheckedChange = onAutoResumeChange,
                tag = "switch_auto_resume"
            )
            Spacer(modifier = Modifier.height(8.dp))
            SettingSwitchRow(
                title = "Wi-Fi only downloads",
                subtitle = "Pause queued downloads when on metered cellular data",
                checked = settings.wifiOnlyDownloads,
                onCheckedChange = onWifiOnlyChange,
                tag = "switch_wifi_only"
            )
            Spacer(modifier = Modifier.height(8.dp))
            SettingSwitchRow(
                title = "Export to Movies/FacebookDownloaderPro",
                subtitle = "Publish verified downloads to Android MediaStore gallery",
                checked = settings.autoExportToGallery,
                onCheckedChange = onAutoExportGalleryChange,
                tag = "switch_auto_export"
            )
        }
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    tag: String
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurface)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = scheme.onPrimary,
                checkedTrackColor = scheme.primary
            ),
            modifier = Modifier.testTag(tag)
        )
    }
}
