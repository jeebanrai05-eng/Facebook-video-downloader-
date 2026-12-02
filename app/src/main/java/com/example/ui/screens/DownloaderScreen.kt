package com.example.ui.screens

import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.R
import com.example.core.DeviceMediaCapabilities
import com.example.data.local.DownloadItemEntity
import com.example.data.model.DownloadStatus
import com.example.ui.AnalysisUiState
import com.example.ui.components.ActiveDownloadCard
import com.example.ui.components.AmoledGlassCard
import com.example.ui.components.FacebookWebCaptureSheet
import com.example.ui.components.OverlayMediaPill
import com.example.ui.components.QualityInfoPanel
import com.example.ui.components.TelemetryBadge
import com.example.ui.components.VideoSearchingPanel
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.HdrGold
import com.example.ui.theme.LocalAppColors
import com.example.ui.theme.SpectrumViolet

@Composable
fun DownloaderScreen(
    urlInput: String,
    analysisState: AnalysisUiState,
    activeQueue: List<DownloadItemEntity>,
    capabilities: DeviceMediaCapabilities,
    onUrlChange: (String) -> Unit,
    onAnalyze: () -> Unit,
    onCancelAnalyze: () -> Unit,
    onClearUrl: () -> Unit,
    onSelectStream: (String) -> Unit,
    onDownloadSelected: () -> Unit,
    onPauseDownload: (String) -> Unit,
    onResumeDownload: (String) -> Unit,
    onRetryDownload: (String) -> Unit,
    onCancelDownload: (String) -> Unit,
    onWebCapture: (String, String, List<String>) -> Unit,
    onPickDeviceVideo: () -> Unit,
    onNavigateToLibrary: () -> Unit,
    modifier: Modifier = Modifier
) {
    val clipboard = LocalClipboardManager.current
    val scheme = MaterialTheme.colorScheme
    val accents = LocalAppColors.current
    var showBrowserSheet by remember { mutableStateOf(false) }

    val detectedHost = remember(urlInput) {
        val trimmed = urlInput.trim()
        if (trimmed.isBlank()) null
        else runCatching { Uri.parse(if (trimmed.startsWith("http")) trimmed else "https://$trimmed").host?.removePrefix("www.") }.getOrNull()
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(scheme.background)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Hero Cinema Banner
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(176.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(scheme.surfaceVariant)
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_hero_hdr_banner_1796223057501),
                contentDescription = "Facebook Downloader Pro HDR spectrum banner",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color(0x44000000), Color(0xD9000000))
                        )
                    )
                    .padding(18.dp)
            ) {
                Column(
                    modifier = Modifier.align(Alignment.BottomStart),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (capabilities.supports8kHardwareDecode) {
                            OverlayMediaPill("8K HW", ElectricCyan)
                        } else if (capabilities.supports4kHardwareDecode) {
                            OverlayMediaPill("4K HW", ElectricCyan)
                        }
                        if (capabilities.displayHdrTypes.isNotEmpty()) {
                            OverlayMediaPill(
                                capabilities.displayHdrTypes.first().badge + " DISPLAY",
                                HdrGold
                            )
                        }
                        OverlayMediaPill("${capabilities.maxRefreshRateHz}Hz", SpectrumViolet)
                        OverlayMediaPill("v${BuildConfig.VERSION_NAME}", ElectricCyan)
                    }
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.headlineMedium,
                        color = Color.White
                    )
                    Text(
                        text = stringResource(R.string.hero_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFFD5E1F2)
                    )
                }
            }
        }

        // Modern Stream Inspector Card
        AmoledGlassCard(highlightAccent = urlInput.isNotBlank()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Stream Quality Inspector",
                        style = MaterialTheme.typography.titleMedium,
                        color = scheme.onSurface
                    )
                    Text(
                        text = "Paste a link to inspect real resolution, FPS, HDR10/HLG, codec, and size.",
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant
                    )
                }
                if (!detectedHost.isNullOrBlank()) {
                    TelemetryBadge(detectedHost, accents.cyanAccent)
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            OutlinedTextField(
                value = urlInput,
                onValueChange = onUrlChange,
                placeholder = {
                    Text(
                        text = stringResource(R.string.url_input_hint),
                        color = accents.textMuted
                    )
                },
                leadingIcon = {
                    Icon(Icons.Default.Link, contentDescription = null, tint = scheme.primary)
                },
                trailingIcon = {
                    if (urlInput.isNotBlank()) {
                        IconButton(onClick = onClearUrl) {
                            Icon(Icons.Default.Clear, contentDescription = "Clear link", tint = accents.textMuted)
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = scheme.primary,
                    unfocusedBorderColor = accents.cardBorder,
                    focusedTextColor = scheme.onSurface,
                    unfocusedTextColor = scheme.onSurface,
                    cursorColor = scheme.primary,
                    focusedContainerColor = scheme.surfaceVariant,
                    unfocusedContainerColor = scheme.surfaceVariant
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("url_input_field")
            )

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        val text = clipboard.getText()?.text?.trim().orEmpty()
                        if (text.isNotEmpty()) {
                            onUrlChange(text)
                            onAnalyze()
                        }
                    },
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("paste_url_button"),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Default.ContentPaste, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Paste & Find")
                }

                Button(
                    onClick = onAnalyze,
                    enabled = analysisState !is AnalysisUiState.Loading,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("analyze_url_button"),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = scheme.primary,
                        contentColor = scheme.onPrimary
                    )
                ) {
                    Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (analysisState is AnalysisUiState.Loading) "Searching..." else stringResource(R.string.btn_analyze),
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = { showBrowserSheet = true },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("open_web_browser_button"),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Default.Language, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.btn_fb_browser), maxLines = 1)
                }

                OutlinedButton(
                    onClick = onPickDeviceVideo,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("pick_device_video_button"),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.btn_pick_video), maxLines = 1)
                }
            }
        }

        // Modern Advanced Searching Radar Panel after pasting link
        AnimatedVisibility(
            visible = analysisState is AnalysisUiState.Loading,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            val loading = analysisState as? AnalysisUiState.Loading
            if (loading != null) {
                VideoSearchingPanel(
                    targetUrl = loading.url,
                    onCancel = onCancelAnalyze
                )
            }
        }

        AnimatedVisibility(
            visible = analysisState is AnalysisUiState.Ready,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            val ready = analysisState as? AnalysisUiState.Ready
            if (ready != null) {
                QualityInfoPanel(
                    media = ready.media,
                    selectedStreamId = ready.selectedStreamId,
                    onSelectStream = onSelectStream,
                    onDownloadClick = onDownloadSelected
                )
            }
        }

        if (analysisState is AnalysisUiState.Error) {
            AmoledGlassCard {
                Text(
                    text = "Extraction Notice",
                    style = MaterialTheme.typography.titleSmall,
                    color = accents.errorAccent
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = analysisState.message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurfaceVariant
                )
                if (analysisState.showBrowserHelperHint) {
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = { showBrowserSheet = true },
                        modifier = Modifier.height(48.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.Language, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Open in Facebook Session Browser")
                    }
                }
            }
        }

        val downloading = activeQueue.filter {
            it.status == DownloadStatus.DOWNLOADING ||
                it.status == DownloadStatus.QUEUED ||
                it.status == DownloadStatus.VERIFYING ||
                it.status == DownloadStatus.PAUSED
        }
        if (downloading.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Live Download Engine (${downloading.size})",
                    style = MaterialTheme.typography.titleMedium,
                    color = scheme.onBackground
                )
                OutlinedButton(
                    onClick = onNavigateToLibrary,
                    modifier = Modifier.height(40.dp),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("Open Queue")
                }
            }

            downloading.take(2).forEach { activeItem ->
                ActiveDownloadCard(
                    item = activeItem,
                    onPause = { onPauseDownload(activeItem.id) },
                    onResume = { onResumeDownload(activeItem.id) },
                    onRetry = { onRetryDownload(activeItem.id) },
                    onCancel = { onCancelDownload(activeItem.id) }
                )
            }
        }

        AmoledGlassCard {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Verified,
                    contentDescription = null,
                    tint = accents.successAccent
                )
                Column {
                    Text(
                        text = "Zero-Watermark Bitstream Preservation",
                        style = MaterialTheme.typography.titleSmall,
                        color = scheme.onSurface
                    )
                    Text(
                        text = "Original video, frame rate, audio, and HDR10/HDR10+/HLG metadata are preserved without recompression or added overlays.",
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
    }

    if (showBrowserSheet) {
        FacebookWebCaptureSheet(
            initialUrl = urlInput,
            onDismiss = { showBrowserSheet = false },
            onCaptureDetected = onWebCapture
        )
    }
}
