package com.example.ui.screens

import android.app.Activity
import android.app.PictureInPictureParams
import android.content.Context
import android.content.pm.ActivityInfo
import android.media.AudioManager
import android.net.Uri
import android.util.Rational
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.BrightnessHigh
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.example.core.FormatUtils
import com.example.data.local.DownloadItemEntity
import com.example.ui.components.OverlayMediaPill
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.HdrGold
import com.example.ui.theme.MonoTelemetryStyle
import com.example.ui.theme.PureBlack
import com.example.ui.theme.SpectrumViolet
import com.example.ui.theme.TextPrimary
import kotlinx.coroutines.delay
import java.io.File
import kotlin.math.roundToInt

@OptIn(UnstableApi::class)
@Composable
fun PlayerScreen(
    item: DownloadItemEntity,
    isInPipMode: Boolean,
    onPipEntered: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }

    val videoUri = remember(item.id) {
        item.localFilePath?.let { path ->
            val f = File(path)
            if (f.exists()) Uri.fromFile(f) else null
        } ?: item.mediaStoreUri?.let { Uri.parse(it) }
            ?: Uri.parse(item.streamUrl)
    }

    var isPlaying by remember { mutableStateOf(true) }
    var currentPosMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(item.durationMs) }
    var playbackSpeed by remember { mutableFloatStateOf(1.0f) }
    var showSpeedMenu by remember { mutableStateOf(false) }
    var showControls by remember { mutableStateOf(true) }
    var isControlsLocked by remember { mutableStateOf(false) }
    var isZoomFill by remember { mutableStateOf(false) }
    var interactionTick by remember { mutableIntStateOf(0) }
    var isFullscreenLandscape by remember { mutableStateOf(false) }
    var videoWidth by remember { mutableStateOf(item.width.coerceAtLeast(16)) }
    var videoHeight by remember { mutableStateOf(item.height.coerceAtLeast(9)) }
    var containerSize by remember { mutableStateOf(IntSize.Zero) }

    // Gesture HUD state
    var gestureHudText by remember { mutableStateOf<String?>(null) }
    var gestureHudFraction by remember { mutableFloatStateOf(0.5f) }
    var gestureHudType by remember { mutableStateOf("") } // "brightness", "volume", "seek"
    var currentBrightness by remember {
        val initial = activity?.window?.attributes?.screenBrightness ?: 0.5f
        mutableFloatStateOf(if (initial in 0f..1f) initial else 0.5f)
    }

    val exoPlayer = remember(videoUri) {
        val renderersFactory = DefaultRenderersFactory(context)
            .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER)
        ExoPlayer.Builder(context, renderersFactory).build().apply {
            setMediaItem(MediaItem.fromUri(videoUri))
            playWhenReady = true
            prepare()
        }
    }

    fun restoreOrientationAndBars() {
        activity?.let { act ->
            act.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            val controller = WindowCompat.getInsetsController(act.window, act.window.decorView)
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    BackHandler {
        restoreOrientationAndBars()
        onBack()
    }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (videoSize.width > 0 && videoSize.height > 0) {
                    videoWidth = videoSize.width
                    videoHeight = videoSize.height
                }
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            restoreOrientationAndBars()
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }

    LaunchedEffect(exoPlayer) {
        while (true) {
            currentPosMs = exoPlayer.currentPosition
            if (exoPlayer.duration > 0L) durationMs = exoPlayer.duration
            delay(120L)
        }
    }

    LaunchedEffect(showControls, isPlaying, interactionTick, showSpeedMenu) {
        if (showControls && isPlaying && !showSpeedMenu) {
            delay(3600L)
            showControls = false
        }
    }

    LaunchedEffect(gestureHudText) {
        if (gestureHudText != null) {
            delay(1100L)
            gestureHudText = null
        }
    }

    fun toggleFullscreen() {
        val act = activity ?: return
        isFullscreenLandscape = !isFullscreenLandscape
        val controller = WindowCompat.getInsetsController(act.window, act.window.decorView)
        if (isFullscreenLandscape) {
            act.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            restoreOrientationAndBars()
        }
    }

    fun enterPip() {
        val act = activity ?: return
        val ratio = Rational(videoWidth.coerceAtLeast(1), videoHeight.coerceAtLeast(1))
        val params = PictureInPictureParams.Builder()
            .setAspectRatio(ratio)
            .build()
        onPipEntered()
        act.enterPictureInPictureMode(params)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(PureBlack)
            .onSizeChanged { containerSize = it }
            .pointerInput(isControlsLocked) {
                detectTapGestures(
                    onTap = {
                        showControls = !showControls
                        interactionTick++
                    },
                    onDoubleTap = { offset ->
                        if (isControlsLocked) return@detectTapGestures
                        if (offset.x < containerSize.width / 2f) {
                            val next = (exoPlayer.currentPosition - 10_000L).coerceAtLeast(0L)
                            exoPlayer.seekTo(next)
                            gestureHudType = "seek"
                            gestureHudFraction = if (durationMs > 0L) next.toFloat() / durationMs else 0f
                            gestureHudText = "-10s • ${FormatUtils.formatDuration(next)}"
                        } else {
                            val next = (exoPlayer.currentPosition + 10_000L).coerceAtMost(durationMs.coerceAtLeast(0L))
                            exoPlayer.seekTo(next)
                            gestureHudType = "seek"
                            gestureHudFraction = if (durationMs > 0L) next.toFloat() / durationMs else 0f
                            gestureHudText = "+10s • ${FormatUtils.formatDuration(next)}"
                        }
                    }
                )
            }
            .pointerInput(containerSize, isControlsLocked) {
                detectVerticalDragGestures { change, dragAmount ->
                    if (isControlsLocked || isInPipMode || containerSize.width == 0 || containerSize.height == 0) return@detectVerticalDragGestures
                    change.consume()
                    val deltaFraction = -dragAmount / containerSize.height.toFloat()
                    if (change.position.x < containerSize.width / 2f) {
                        currentBrightness = (currentBrightness + deltaFraction * 1.4f).coerceIn(0.05f, 1.0f)
                        activity?.window?.let { win ->
                            val attrs = win.attributes
                            attrs.screenBrightness = currentBrightness
                            win.attributes = attrs
                        }
                        gestureHudType = "brightness"
                        gestureHudFraction = currentBrightness
                        gestureHudText = "Brightness ${(currentBrightness * 100).roundToInt()}%"
                    } else {
                        val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                        val curVol = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
                        val step = if (deltaFraction > 0.025f) 1 else if (deltaFraction < -0.025f) -1 else 0
                        if (step != 0) {
                            val nextVol = (curVol + step).coerceIn(0, maxVol)
                            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, nextVol, 0)
                            val frac = nextVol.toFloat() / maxVol.toFloat()
                            gestureHudType = "volume"
                            gestureHudFraction = frac
                            gestureHudText = "Volume ${(frac * 100f).roundToInt()}%"
                        }
                    }
                }
            }
            .pointerInput(durationMs, isControlsLocked) {
                detectHorizontalDragGestures { change, dragAmount ->
                    if (isControlsLocked || isInPipMode || durationMs <= 0L) return@detectHorizontalDragGestures
                    change.consume()
                    val seekDeltaMs = (dragAmount * 45L).toLong()
                    val target = (exoPlayer.currentPosition + seekDeltaMs).coerceIn(0L, durationMs)
                    exoPlayer.seekTo(target)
                    currentPosMs = target
                    gestureHudType = "seek"
                    gestureHudFraction = target.toFloat() / durationMs.coerceAtLeast(1L)
                    gestureHudText = FormatUtils.formatDuration(target)
                }
            }
    ) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                PlayerView(ctx).apply {
                    useController = false
                    player = exoPlayer
                    resizeMode = if (isZoomFill) AspectRatioFrameLayout.RESIZE_MODE_ZOOM else AspectRatioFrameLayout.RESIZE_MODE_FIT
                    layoutParams = FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                }
            },
            update = { view ->
                view.player = exoPlayer
                view.resizeMode = if (isZoomFill) AspectRatioFrameLayout.RESIZE_MODE_ZOOM else AspectRatioFrameLayout.RESIZE_MODE_FIT
            }
        )

        // Modern Gesture Floating HUD with progress bar
        AnimatedVisibility(
            visible = gestureHudText != null && !isInPipMode,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.Center)
        ) {
            Column(
                modifier = Modifier
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color(0xDD0A0F1A))
                    .border(1.dp, ElectricCyan.copy(alpha = 0.45f), RoundedCornerShape(18.dp))
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    val hudIcon = when (gestureHudType) {
                        "brightness" -> Icons.Default.BrightnessHigh
                        "volume" -> Icons.Default.VolumeUp
                        else -> Icons.Default.Speed
                    }
                    Icon(hudIcon, contentDescription = null, tint = ElectricCyan, modifier = Modifier.size(20.dp))
                    Text(
                        text = gestureHudText.orEmpty(),
                        style = MonoTelemetryStyle,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary
                    )
                }
                LinearProgressIndicator(
                    progress = { gestureHudFraction.coerceIn(0f, 1f) },
                    modifier = Modifier
                        .width(140.dp)
                        .height(4.dp)
                        .clip(RoundedCornerShape(999.dp)),
                    color = ElectricCyan,
                    trackColor = Color(0x33FFFFFF)
                )
            }
        }

        // Cinema Overlay Controls (hidden in PiP)
        AnimatedVisibility(
            visible = showControls && !isInPipMode,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            if (isControlsLocked) {
                Box(modifier = Modifier.fillMaxSize().padding(24.dp)) {
                    Surface(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .navigationBarsPadding(),
                        shape = RoundedCornerShape(999.dp),
                        color = Color(0xCC0A0F1A)
                    ) {
                        TextButton(
                            onClick = {
                                isControlsLocked = false
                                interactionTick++
                            }
                        ) {
                            Icon(Icons.Default.LockOpen, contentDescription = "Unlock player controls", tint = ElectricCyan)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Tap to Unlock Controls", color = TextPrimary)
                        }
                    }
                }
            } else {
                Box(modifier = Modifier.fillMaxSize()) {
                    // Top Gradient Scrim + Glass Bar
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(Color(0xD9000000), Color(0x00000000))
                                )
                            )
                            .statusBarsPadding()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        IconButton(
                            onClick = {
                                restoreOrientationAndBars()
                                onBack()
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(Color(0x66000000))
                                .testTag("player_back_button")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = TextPrimary)
                        }

                        Column(modifier = Modifier.weight(1f).padding(horizontal = 10.dp)) {
                            Text(
                                text = item.title,
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(3.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                OverlayMediaPill("${videoWidth}x${videoHeight}", ElectricCyan)
                                OverlayMediaPill(item.hdrFormat.badge, if (item.hdrFormat.isHdr) HdrGold else Color.White)
                                if (item.fps > 0f) OverlayMediaPill("${item.fps.toInt()} FPS", SpectrumViolet)
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            IconButton(
                                onClick = {
                                    isZoomFill = !isZoomFill
                                    interactionTick++
                                },
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(Color(0x66000000))
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AspectRatio,
                                    contentDescription = "Toggle aspect fit or zoom",
                                    tint = if (isZoomFill) ElectricCyan else TextPrimary
                                )
                            }
                            IconButton(
                                onClick = { enterPip() },
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(Color(0x66000000))
                                    .testTag("player_pip_button")
                            ) {
                                Icon(Icons.Default.PictureInPictureAlt, contentDescription = "Picture in Picture", tint = TextPrimary)
                            }
                        }
                    }

                    // Center Cinema Transport Cluster
                    Row(
                        modifier = Modifier.align(Alignment.Center),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(26.dp)
                    ) {
                        IconButton(
                            onClick = {
                                val next = (exoPlayer.currentPosition - 10_000L).coerceAtLeast(0L)
                                exoPlayer.seekTo(next)
                                currentPosMs = next
                                interactionTick++
                            },
                            modifier = Modifier
                                .size(54.dp)
                                .clip(CircleShape)
                                .background(Color(0x88080C16))
                        ) {
                            Icon(Icons.Default.Replay10, contentDescription = "Rewind 10 seconds", tint = TextPrimary, modifier = Modifier.size(28.dp))
                        }

                        IconButton(
                            onClick = {
                                if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                                interactionTick++
                            },
                            modifier = Modifier
                                .size(76.dp)
                                .clip(CircleShape)
                                .background(Color(0xBB070B14))
                                .border(1.5.dp, ElectricCyan.copy(alpha = 0.8f), CircleShape)
                                .testTag("player_play_pause_button")
                        ) {
                            Icon(
                                imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                contentDescription = if (isPlaying) "Pause" else "Play",
                                tint = ElectricCyan,
                                modifier = Modifier.size(42.dp)
                            )
                        }

                        IconButton(
                            onClick = {
                                val next = (exoPlayer.currentPosition + 10_000L).coerceAtMost(durationMs.coerceAtLeast(0L))
                                exoPlayer.seekTo(next)
                                currentPosMs = next
                                interactionTick++
                            },
                            modifier = Modifier
                                .size(54.dp)
                                .clip(CircleShape)
                                .background(Color(0x88080C16))
                        ) {
                            Icon(Icons.Default.Forward10, contentDescription = "Forward 10 seconds", tint = TextPrimary, modifier = Modifier.size(28.dp))
                        }
                    }

                    // Bottom Gradient Deck + Scrubber + Quick Controls
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(Color(0x00000000), Color(0xE6000000))
                                )
                            )
                            .navigationBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 14.dp)
                    ) {
                        val safeDuration = durationMs.coerceAtLeast(1L).toFloat()
                        Slider(
                            value = currentPosMs.coerceAtMost(durationMs).toFloat(),
                            onValueChange = { pos ->
                                currentPosMs = pos.toLong()
                                exoPlayer.seekTo(currentPosMs)
                                interactionTick++
                            },
                            valueRange = 0f..safeDuration,
                            colors = SliderDefaults.colors(
                                thumbColor = ElectricCyan,
                                activeTrackColor = ElectricCyan,
                                inactiveTrackColor = Color(0x44FFFFFF)
                            )
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = Color(0x880A0F1A)
                            ) {
                                Text(
                                    text = "${FormatUtils.formatDuration(currentPosMs)} / ${FormatUtils.formatDuration(durationMs)}",
                                    style = MonoTelemetryStyle,
                                    color = TextPrimary,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }

                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                Box {
                                    TextButton(
                                        onClick = { showSpeedMenu = true },
                                        modifier = Modifier.testTag("player_speed_button")
                                    ) {
                                        Text("${playbackSpeed}x", style = MonoTelemetryStyle, fontWeight = FontWeight.Bold, color = ElectricCyan)
                                    }
                                    DropdownMenu(
                                        expanded = showSpeedMenu,
                                        onDismissRequest = { showSpeedMenu = false }
                                    ) {
                                        listOf(0.25f, 0.5f, 1.0f, 1.25f, 1.5f, 2.0f, 3.0f).forEach { speed ->
                                            DropdownMenuItem(
                                                text = { Text("${speed}x") },
                                                onClick = {
                                                    playbackSpeed = speed
                                                    exoPlayer.playbackParameters = PlaybackParameters(speed)
                                                    showSpeedMenu = false
                                                    interactionTick++
                                                }
                                            )
                                        }
                                    }
                                }

                                IconButton(
                                    onClick = { isControlsLocked = true },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(Icons.Default.Lock, contentDescription = "Lock player controls", tint = TextPrimary)
                                }

                                IconButton(
                                    onClick = {
                                        toggleFullscreen()
                                        interactionTick++
                                    },
                                    modifier = Modifier.size(48.dp).testTag("player_fullscreen_button")
                                ) {
                                    Icon(
                                        imageVector = if (isFullscreenLandscape) Icons.Default.FullscreenExit else Icons.Default.Fullscreen,
                                        contentDescription = "Toggle fullscreen orientation",
                                        tint = TextPrimary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
