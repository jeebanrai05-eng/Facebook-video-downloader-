package com.example.ui.screens

import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.BuildConfig
import com.example.R
import com.example.core.DeviceMediaCapabilities
import com.example.data.local.DownloadItemEntity
import com.example.data.model.DownloadStatus
import com.example.network.VideoStreamExtractor
import com.example.ui.AnalysisUiState
import com.example.ui.components.ActiveDownloadCard
import com.example.ui.components.AmoledGlassCard
import com.example.ui.components.BrandAppIconMark
import com.example.ui.components.FacebookWebCaptureSheet
import com.example.ui.components.HeroDownloadCubeIllustration
import com.example.ui.components.QualityInfoPanel
import com.example.ui.components.TelemetryBadge
import com.example.ui.components.VideoSearchingPanel
import com.example.ui.theme.LightMintBorder
import com.example.ui.theme.LightMintSurface
import com.example.ui.theme.LocalAppColors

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
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val clipboard = LocalClipboardManager.current
    val scheme = MaterialTheme.colorScheme
    val accents = LocalAppColors.current
    var showBrowserSheet by remember { mutableStateOf(false) }

    val detectedHost = remember(urlInput) {
        val trimmed = urlInput.trim()
        if (trimmed.isBlank()) null
        else runCatching {
            Uri.parse(if (trimmed.startsWith("http")) trimmed else "https://$trimmed").host?.removePrefix("www.")
        }.getOrNull()
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Brand App Header Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                BrandAppIconMark()
                Column {
                    Text(
                        text = "Facebook",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.ExtraBold,
                        color = scheme.onBackground,
                        lineHeight = 22.sp
                    )
                    Text(
                        text = "Downloader Pro",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.ExtraBold,
                        color = scheme.primary,
                        lineHeight = 22.sp
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = stringResource(R.string.hero_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Surface(
                onClick = onOpenSettings,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("top_settings_button"),
                shape = CircleShape,
                color = scheme.surface,
                shadowElevation = if (accents.isDark) 0.dp else 4.dp,
                border = BorderStroke(1.dp, accents.cardBorder)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Outlined.Settings,
                        contentDescription = "Open System & Settings",
                        tint = scheme.onSurface,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }

        // Royal Blue Hero Banner Card
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .shadow(
                    elevation = if (accents.isDark) 0.dp else 10.dp,
                    shape = RoundedCornerShape(22.dp),
                    ambientColor = Color(0xFF0A66FF).copy(alpha = 0.25f),
                    spotColor = Color(0xFF0A66FF).copy(alpha = 0.25f)
                )
                .clip(RoundedCornerShape(22.dp))
                .background(
                    Brush.linearGradient(
                        colors = listOf(
                            Color(0xFF0052D4),
                            Color(0xFF0A6CFF),
                            Color(0xFF1F93FF)
                        )
                    )
                )
        ) {
            Canvas(modifier = Modifier.matchParentSize()) {
                val w = size.width
                val h = size.height
                drawCircle(
                    color = Color.White.copy(alpha = 0.11f),
                    radius = h * 0.9f,
                    center = Offset(w * 0.88f, h * 0.22f)
                )
                val curve = Path().apply {
                    moveTo(0f, h * 0.82f)
                    cubicTo(
                        w * 0.35f, h * 0.98f,
                        w * 0.65f, h * 0.56f,
                        w, h * 0.72f
                    )
                    lineTo(w, h)
                    lineTo(0f, h)
                    close()
                }
                drawPath(path = curve, color = Color.White.copy(alpha = 0.09f))
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        HeroSpecPill(
                            text = if (capabilities.supports8kHardwareDecode) "8K HD" else "4K HD",
                            leadingIcon = Icons.Default.HighQuality,
                            leadingTint = Color.White
                        )
                        val hdrText = capabilities.displayHdrTypes.firstOrNull()?.badge ?: "HDR10"
                        HeroHdrPill(text = hdrText)
                        HeroSpecPill(
                            text = "v${BuildConfig.VERSION_NAME}",
                            leadingIcon = Icons.Default.Bolt,
                            leadingTint = Color(0xFF7CE7FF)
                        )
                    }

                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    Text(
                        text = stringResource(R.string.hero_tagline),
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFFE0ECFF),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))
                HeroDownloadCubeIllustration()
            }
        }

        // Stream Quality Inspector Floating White Card
        AmoledGlassCard(highlightAccent = urlInput.isNotBlank()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.Top
            ) {
                Icon(
                    imageVector = Icons.Default.VerifiedUser,
                    contentDescription = null,
                    tint = scheme.primary,
                    modifier = Modifier
                        .padding(top = 2.dp)
                        .size(22.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Stream Quality Inspector",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = scheme.onSurface
                        )
                        if (!detectedHost.isNullOrBlank()) {
                            TelemetryBadge(detectedHost, scheme.primary)
                        }
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "Paste a link to inspect video info, resolution, FPS, HDR10/HLG, codec, and size.",
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            OutlinedTextField(
                value = urlInput,
                onValueChange = onUrlChange,
                placeholder = {
                    Text(
                        text = stringResource(R.string.url_input_hint),
                        color = accents.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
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

            Spacer(modifier = Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        val raw = clipboard.getText()?.text?.trim().orEmpty()
                        val cleaned = VideoStreamExtractor.extractSharedUrl(raw) ?: raw
                        if (cleaned.isNotEmpty()) {
                            onUrlChange(cleaned)
                            onAnalyze()
                        }
                    },
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("paste_url_button"),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, accents.cardBorder),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = scheme.surface,
                        contentColor = scheme.primary
                    )
                ) {
                    Icon(Icons.Default.ContentPaste, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Paste & Find", fontWeight = FontWeight.SemiBold)
                }

                Button(
                    onClick = onAnalyze,
                    enabled = analysisState !is AnalysisUiState.Loading,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("analyze_url_button"),
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(0.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.Transparent,
                        contentColor = Color.White,
                        disabledContainerColor = scheme.primary.copy(alpha = 0.55f),
                        disabledContentColor = Color.White
                    )
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(Color(0xFF0066FF), Color(0xFF1080FF))
                                )
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (analysisState is AnalysisUiState.Loading) "Searching..." else stringResource(R.string.btn_analyze),
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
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
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, accents.cardBorder),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = scheme.surface,
                        contentColor = scheme.primary
                    )
                ) {
                    Icon(Icons.Default.Language, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.btn_fb_browser), maxLines = 1, fontWeight = FontWeight.SemiBold)
                }

                OutlinedButton(
                    onClick = onPickDeviceVideo,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("pick_device_video_button"),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, accents.cardBorder),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = scheme.surface,
                        contentColor = scheme.primary
                    )
                ) {
                    Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.btn_pick_video), maxLines = 1, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        // Animated Searching Radar Panel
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

        // Probed Video Quality Inspector Result Card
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

        // Soft Mint Zero-Watermark & Bitstream Preservation Card
        val mintBg = if (accents.isDark) Color(0xFF0E2019) else LightMintSurface
        val mintBorder = if (accents.isDark) accents.successAccent.copy(alpha = 0.35f) else LightMintBorder

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .clickable(onClick = onOpenSettings)
                .testTag("zero_watermark_card"),
            shape = RoundedCornerShape(18.dp),
            color = mintBg,
            border = BorderStroke(1.dp, mintBorder),
            shadowElevation = if (accents.isDark) 0.dp else 2.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Verified,
                    contentDescription = null,
                    tint = accents.successAccent,
                    modifier = Modifier.size(30.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Zero-Watermark & Bitstream Preservation",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = scheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "Original video, frame rate, audio, and HDR10/HLG metadata are preserved without recompression or added overlays.",
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant
                    )
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = "Inspect hardware pipeline",
                    tint = accents.textMuted,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
    }

    if (showBrowserSheet) {
        FacebookWebCaptureSheet(
            initialUrl = urlInput,
            onDismiss = { showBrowserSheet = false },
            onCaptureDetected = onWebCapture
        )
    }
}

@Composable
private fun HeroSpecPill(
    text: String,
    leadingIcon: androidx.compose.ui.graphics.vector.ImageVector,
    leadingTint: Color
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(Color(0x8A083582))
            .border(0.75.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(999.dp))
            .padding(horizontal = 9.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(
            imageVector = leadingIcon,
            contentDescription = null,
            tint = leadingTint,
            modifier = Modifier.size(13.dp)
        )
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            maxLines = 1
        )
    }
}

@Composable
private fun HeroHdrPill(text: String) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(Color(0x8A083582))
            .border(0.75.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(999.dp))
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(4.dp))
                .background(Color(0xFFFFB300))
                .padding(horizontal = 4.dp, vertical = 1.dp)
        ) {
            Text(
                text = "HDR",
                style = MaterialTheme.typography.labelSmall,
                fontSize = 9.sp,
                fontWeight = FontWeight.ExtraBold,
                color = Color(0xFF1E1400)
            )
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            maxLines = 1
        )
    }
}
