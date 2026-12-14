package com.mexxz.tiktokdownloader.ui.player

import android.app.Activity
import android.content.Context
import android.content.pm.ActivityInfo
import android.media.AudioManager
import android.net.Uri
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.BrightnessHigh
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import com.mexxz.tiktokdownloader.core.DownloadTask
import com.mexxz.tiktokdownloader.ui.components.WatermarkBadge
import com.mexxz.tiktokdownloader.ui.theme.CrimsonAccent
import com.mexxz.tiktokdownloader.ui.theme.SkyCyan
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.abs

private enum class ResizeOption(val label: String, val mode: Int) {
    FIT("Fit", AspectRatioFrameLayout.RESIZE_MODE_FIT),
    ZOOM("Zoom", AspectRatioFrameLayout.RESIZE_MODE_ZOOM),
    FILL("Stretch", AspectRatioFrameLayout.RESIZE_MODE_FILL)
}

@OptIn(UnstableApi::class)
@Composable
fun BuiltInPlayerScreen(
    task: DownloadTask,
    onClose: () -> Unit,
    onOpenExternally: (DownloadTask) -> Unit
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }

    val exoPlayer = remember(task.id) {
        ExoPlayer.Builder(context).build().apply {
            val uri = Uri.parse(task.outputUriString)
            setMediaItem(MediaItem.fromUri(uri))
            prepare()
            playWhenReady = true
        }
    }

    var isPlaying by remember { mutableStateOf(true) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var positionMs by remember { mutableLongStateOf(0L) }
    var isSeeking by remember { mutableStateOf(false) }
    var controlsVisible by remember { mutableStateOf(true) }
    var isLocked by remember { mutableStateOf(false) }
    var isLandscape by remember { mutableStateOf(false) }
    var speedIndex by remember { mutableIntStateOf(1) }
    val speeds = listOf(0.5f, 1.0f, 1.25f, 1.5f, 2.0f)
    var resizeOption by remember { mutableStateOf(ResizeOption.FIT) }

    var hudText by remember { mutableStateOf<String?>(null) }
    var hudIconType by remember { mutableStateOf("seek") }
    var currentBrightness by remember { mutableFloatStateOf(0.65f) }

    fun restoreActivityState() {
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        activity?.window?.let { win ->
            val lp = win.attributes
            lp.screenBrightness = -1f
            win.attributes = lp
        }
    }

    BackHandler {
        restoreActivityState()
        onClose()
    }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onPlaybackStateChanged(state: Int) {
                if (exoPlayer.duration > 0) {
                    durationMs = exoPlayer.duration
                }
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            exoPlayer.removeListener(listener)
            exoPlayer.release()
            restoreActivityState()
        }
    }

    LaunchedEffect(exoPlayer) {
        while (true) {
            if (!isSeeking) {
                positionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
                if (exoPlayer.duration > 0) {
                    durationMs = exoPlayer.duration
                }
            }
            delay(300L)
        }
    }

    LaunchedEffect(controlsVisible, isPlaying, isLocked) {
        if (controlsVisible && isPlaying && !isLocked) {
            delay(3500L)
            controlsVisible = false
        }
    }

    LaunchedEffect(hudText) {
        if (hudText != null) {
            delay(950L)
            hudText = null
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0A101D))
            .pointerInput(isLocked) {
                detectTapGestures(
                    onTap = {
                        controlsVisible = !controlsVisible
                    },
                    onDoubleTap = { offset ->
                        if (isLocked) return@detectTapGestures
                        val isLeft = offset.x < size.width / 2f
                        val delta = if (isLeft) -10_000L else 10_000L
                        val target = (exoPlayer.currentPosition + delta)
                            .coerceIn(0L, durationMs.coerceAtLeast(0L))
                        exoPlayer.seekTo(target)
                        positionMs = target
                        hudIconType = if (isLeft) "rew" else "fwd"
                        hudText = if (isLeft) "-10 sec" else "+10 sec"
                    }
                )
            }
            .pointerInput(isLocked) {
                var dragMode = 0
                var startX = 0f
                detectDragGestures(
                    onDragStart = { offset ->
                        if (isLocked) return@detectDragGestures
                        dragMode = 0
                        startX = offset.x
                    },
                    onDrag = { change, dragAmount ->
                        if (isLocked) return@detectDragGestures
                        change.consume()
                        if (dragMode == 0) {
                            dragMode = if (abs(dragAmount.x) > abs(dragAmount.y)) {
                                3
                            } else if (startX < size.width / 2f) {
                                1
                            } else {
                                2
                            }
                        }

                        when (dragMode) {
                            1 -> {
                                currentBrightness = (currentBrightness - dragAmount.y / 500f)
                                    .coerceIn(0.05f, 1.0f)
                                activity?.window?.let { win ->
                                    val lp = win.attributes
                                    lp.screenBrightness = currentBrightness
                                    win.attributes = lp
                                }
                                hudIconType = "bright"
                                hudText = "Brightness ${(currentBrightness * 100).toInt()}%"
                            }
                            2 -> {
                                val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                                val curVol = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
                                if (abs(dragAmount.y) > 14f) {
                                    val step = if (dragAmount.y < 0) 1 else -1
                                    val next = (curVol + step).coerceIn(0, maxVol)
                                    audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, next, 0)
                                    val pct = if (maxVol > 0) (next * 100 / maxVol) else 0
                                    hudIconType = "vol"
                                    hudText = "Volume $pct%"
                                }
                            }
                            3 -> {
                                val seekDeltaMs = (dragAmount.x * 120f).toLong()
                                val target = (exoPlayer.currentPosition + seekDeltaMs)
                                    .coerceIn(0L, durationMs.coerceAtLeast(0L))
                                exoPlayer.seekTo(target)
                                positionMs = target
                                hudIconType = if (seekDeltaMs >= 0) "fwd" else "rew"
                                hudText = "${formatTime(target)} / ${formatTime(durationMs)}"
                            }
                        }
                    }
                )
            }
    ) {
        if (task.container.isAudioOnly) {
            AudioArtworkStage(task = task, isPlaying = isPlaying)
        } else {
            AndroidView(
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
                update = { pv ->
                    pv.resizeMode = resizeOption.mode
                },
                modifier = Modifier.fillMaxSize()
            )
        }

        AnimatedVisibility(
            visible = hudText != null,
            enter = fadeIn() + scaleIn(initialScale = 0.85f),
            exit = fadeOut() + scaleOut(targetScale = 0.85f),
            modifier = Modifier.align(Alignment.Center)
        ) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = Color(0xCC162033),
                border = BorderStroke(1.dp, SkyCyan.copy(alpha = 0.5f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = when (hudIconType) {
                            "bright" -> Icons.Rounded.BrightnessHigh
                            "vol" -> Icons.AutoMirrored.Rounded.VolumeUp
                            "rew" -> Icons.Rounded.FastRewind
                            else -> Icons.Rounded.FastForward
                        },
                        contentDescription = null,
                        tint = SkyCyan,
                        modifier = Modifier.size(24.dp)
                    )
                    Text(
                        text = hudText.orEmpty(),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = Color.White
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = isLocked && controlsVisible,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = 20.dp)
        ) {
            IconButton(
                onClick = { isLocked = false },
                colors = IconButtonDefaults.iconButtonColors(containerColor = CrimsonAccent),
                modifier = Modifier.size(50.dp)
            ) {
                Icon(Icons.Rounded.Lock, contentDescription = "Unlock", tint = Color.White)
            }
        }

        AnimatedVisibility(
            visible = controlsVisible && !isLocked,
            enter = fadeIn(tween(200)),
            exit = fadeOut(tween(220)),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        .background(
                            Brush.verticalGradient(
                                listOf(Color(0xD90B1322), Color.Transparent)
                            )
                        )
                        .displayCutoutPadding()
                        .padding(horizontal = 12.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IconButton(onClick = {
                        restoreActivityState()
                        onClose()
                    }) {
                        Icon(
                            Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back",
                            tint = Color.White
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = task.video.title,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${task.container.extension.uppercase()} • ${task.qualityLabel} • MADE BY MEXXZ ❤️",
                            style = MaterialTheme.typography.labelSmall,
                            color = SkyCyan,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(onClick = {
                        isLandscape = !isLandscape
                        activity?.requestedOrientation = if (isLandscape) {
                            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                        } else {
                            ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                        }
                    }) {
                        Icon(
                            Icons.Rounded.ScreenRotation,
                            contentDescription = "Rotate",
                            tint = Color.White
                        )
                    }
                    IconButton(onClick = { onOpenExternally(task) }) {
                        Icon(
                            Icons.AutoMirrored.Rounded.OpenInNew,
                            contentDescription = "Open Externally",
                            tint = Color.White
                        )
                    }
                }

                Row(
                    modifier = Modifier.align(Alignment.Center),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(26.dp)
                ) {
                    IconButton(
                        onClick = {
                            val t = (exoPlayer.currentPosition - 10_000L).coerceAtLeast(0L)
                            exoPlayer.seekTo(t)
                            positionMs = t
                        },
                        colors = IconButtonDefaults.iconButtonColors(containerColor = Color(0x88162033)),
                        modifier = Modifier.size(52.dp)
                    ) {
                        Icon(Icons.Rounded.FastRewind, contentDescription = "-10s", tint = Color.White)
                    }

                    IconButton(
                        onClick = {
                            if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                        },
                        colors = IconButtonDefaults.iconButtonColors(containerColor = CrimsonAccent),
                        modifier = Modifier.size(68.dp)
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (isPlaying) "Pause" else "Play",
                            tint = Color.White,
                            modifier = Modifier.size(38.dp)
                        )
                    }

                    IconButton(
                        onClick = {
                            val t = (exoPlayer.currentPosition + 10_000L)
                                .coerceAtMost(durationMs.coerceAtLeast(0L))
                            exoPlayer.seekTo(t)
                            positionMs = t
                        },
                        colors = IconButtonDefaults.iconButtonColors(containerColor = Color(0x88162033)),
                        modifier = Modifier.size(52.dp)
                    ) {
                        Icon(Icons.Rounded.FastForward, contentDescription = "+10s", tint = Color.White)
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, Color(0xE60B1322))
                            )
                        )
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = formatTime(positionMs),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White
                        )
                        Slider(
                            value = if (durationMs > 0) positionMs.toFloat() / durationMs.toFloat() else 0f,
                            onValueChange = { frac ->
                                isSeeking = true
                                positionMs = (frac * durationMs).toLong()
                            },
                            onValueChangeFinished = {
                                exoPlayer.seekTo(positionMs)
                                isSeeking = false
                            },
                            colors = SliderDefaults.colors(
                                thumbColor = CrimsonAccent,
                                activeTrackColor = CrimsonAccent,
                                inactiveTrackColor = Color.White.copy(alpha = 0.28f)
                            ),
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = formatTime(durationMs),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            PlayerControlPill(
                                icon = Icons.Rounded.Speed,
                                label = "${speeds[speedIndex]}x",
                                onClick = {
                                    speedIndex = (speedIndex + 1) % speeds.size
                                    exoPlayer.playbackParameters = PlaybackParameters(speeds[speedIndex])
                                }
                            )
                            if (!task.container.isAudioOnly) {
                                PlayerControlPill(
                                    icon = Icons.Rounded.AspectRatio,
                                    label = resizeOption.label,
                                    onClick = {
                                        val nextIdx = (resizeOption.ordinal + 1) % ResizeOption.entries.size
                                        resizeOption = ResizeOption.entries[nextIdx]
                                    }
                                )
                            }
                            PlayerControlPill(
                                icon = Icons.Rounded.LockOpen,
                                label = "Lock",
                                onClick = { isLocked = true }
                            )
                        }

                        WatermarkBadge()
                    }
                }
            }
        }
    }
}

@Composable
private fun PlayerControlPill(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = Color(0xAA1F2D46),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(icon, contentDescription = null, tint = SkyCyan, modifier = Modifier.size(15.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = Color.White
            )
        }
    }
}

@Composable
private fun AudioArtworkStage(task: DownloadTask, isPlaying: Boolean) {
    val infinite = rememberInfiniteTransition(label = "audioPulse")
    val pulse by infinite.animateFloat(
        initialValue = 1f,
        targetValue = if (isPlaying) 1.07f else 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(950, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(
                    listOf(Color(0xFF283A5A), Color(0xFF101828))
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp),
            modifier = Modifier.padding(28.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(210.dp)
                    .scale(pulse)
                    .clip(CircleShape)
                    .background(CrimsonAccent.copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center
            ) {
                AsyncImage(
                    model = task.video.thumbnailUrl,
                    contentDescription = task.video.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(186.dp)
                        .clip(CircleShape)
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = SkyCyan)
                Text(
                    text = task.video.author,
                    style = MaterialTheme.typography.titleMedium,
                    color = Color(0xFFE2E8F0)
                )
            }
        }
    }
}

private fun formatTime(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val h = totalSec / 3600
    val m = (totalSec % 3600) / 60
    val s = totalSec % 60
    return if (h > 0) String.format(Locale.US, "%d:%02d:%02d", h, m, s)
    else String.format(Locale.US, "%02d:%02d", m, s)
}
