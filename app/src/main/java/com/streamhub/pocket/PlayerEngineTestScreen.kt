package com.streamhub.pocket

import android.net.Uri
import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import org.videolan.libvlc.LibVLC
import org.videolan.libvlc.Media
import org.videolan.libvlc.MediaPlayer
import org.videolan.libvlc.util.VLCVideoLayout
import kotlinx.coroutines.delay

/**
 * Temporary A/B switch for testing LibVLC against the existing Media3 player.
 * VLC is deliberately not used for offline downloads in this test build.
 */
@Composable
fun PlayerEngineTestScreen(
    url: String,
    offline: Boolean,
    headers: Map<String, String>,
    title: String?,
    onBack: () -> Unit
) {
    var useVlc by remember(url, offline) { mutableStateOf(false) }
    var controls by remember { mutableStateOf(true) }
    val local = url.startsWith("content:")

    Box(Modifier.fillMaxSize()) {
        if (useVlc && !offline) {
            VlcPlaybackTestScreen(
                url = url,
                headers = headers,
                title = title,
                onBack = onBack
            )
        } else {
            PlayerScreen(
                url = url,
                offline = offline,
                headers = headers,
                title = title,
                onBack = onBack,
                onControls = { controls = it }
            )
        }

        if (!offline && !local && (controls || useVlc)) {
            TextButton(
                onClick = {
                    useVlc = !useVlc
                    DiagnosticLogger.record("playback", "engine_selected", "engine" to if (useVlc) "VLC" else "Media3")
                },
                modifier = Modifier.align(Alignment.TopStart).padding(8.dp)
            ) {
                Text(if (useVlc) "Switch to Media3" else "Try VLC engine")
            }
        }
    }
}

@Composable
private fun VlcPlaybackTestScreen(
    url: String,
    headers: Map<String, String>,
    title: String?,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var status by remember(url) { mutableStateOf("Starting VLC…") }
    var playing by remember(url) { mutableStateOf(false) }
    var positionMs by remember(url) { mutableLongStateOf(0L) }
    var durationMs by remember(url) { mutableLongStateOf(0L) }
    var speed by remember(url) { mutableFloatStateOf(1f) }

    val libVlc = remember {
        LibVLC(context, arrayListOf(
            "--network-caching=1000",
            "--avcodec-hw=any",
            "--no-video-title-show"
        ))
    }
    val player = remember(libVlc) { MediaPlayer(libVlc) }

    BackHandler(onBack = onBack)

    DisposableEffect(player, libVlc) {
        onDispose {
            runCatching { player.stop() }
            runCatching { player.detachViews() }
            runCatching { player.release() }
            runCatching { libVlc.release() }
        }
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                VLCVideoLayout(ctx).apply {
                    player.attachViews(this, null, false, true)
                }
            }
        )

    LaunchedEffect(player, url, headers) {
        try {
            status = "Connecting with VLC…"
            DiagnosticLogger.record("playback", "prepare_started", "engine" to "VLC", "url" to url,
                "header_names" to headers.keys.joinToString(","))
            val media = Media(libVlc, Uri.parse(url))
            media.setHWDecoderEnabled(true, false)
            media.addOption(":network-caching=1000")
            headers.forEach { (rawName, rawValue) ->
                val name = rawName.trim()
                val value = rawValue.replace("\\r", "").replace("\\n", "")
                if (name.isNotBlank() && value.isNotBlank() && !name.contains("\\r") && !name.contains("\\n")) {
                    when (name.lowercase()) {
                        "user-agent" -> media.addOption(":http-user-agent=$value")
                        "referer" -> media.addOption(":http-referrer=$value")
                        else -> media.addOption(":http-header=$name: $value")
                    }
                }
            }
            player.media = media
            media.release()
            player.play()
            DiagnosticLogger.record("playback", "play_requested", "engine" to "VLC")
            status = "VLC is opening the stream…"
            repeat(30) {
                delay(500)
                if (player.isPlaying) {
                    DiagnosticLogger.record("playback", "playback_started", "engine" to "VLC")
                    status = "Playing with VLC"
                    return@repeat
                }
            }
            if (!player.isPlaying) {
                DiagnosticLogger.record("playback", "start_timeout", "engine" to "VLC")
                status = "VLC has not started playback. The stream may be unsupported or unavailable."
            }
        } catch (error: Exception) {
            DiagnosticLogger.record("playback", "player_error", "engine" to "VLC",
                "type" to error.javaClass.simpleName, "message" to error.message)
            status = "VLC error: ${error.message ?: "Unable to open stream"}"
        }
    }

    LaunchedEffect(player) {
        while (true) {
            runCatching {
                playing = player.isPlaying
                positionMs = player.time.coerceAtLeast(0L)
                durationMs = player.length.coerceAtLeast(0L)
                if (playing) status = "Playing with VLC"
            }
            delay(500)
        }
    }

    OnControllerButton { code ->
        when (code) {
            KeyEvent.KEYCODE_BUTTON_L2 -> {
                if (player.isSeekable) player.time = (player.time - 10_000L).coerceAtLeast(0L)
            }
            KeyEvent.KEYCODE_BUTTON_R2 -> {
                if (player.isSeekable) player.time = (player.time + 10_000L).coerceAtMost(player.length.coerceAtLeast(0L))
            }
            KeyEvent.KEYCODE_BUTTON_A -> if (player.isPlaying) player.pause() else player.play()
            else -> return@OnControllerButton false
        }
        true
    }

        Column(
            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Color(0xCC000000)).padding(18.dp),
        verticalArrangement = Arrangement.Bottom
    ) {
        Text(title?.takeIf { it.isNotBlank() } ?: "VLC playback test", color = Color.White, style = MaterialTheme.typography.titleMedium)
        Text(status, color = Color.White, style = MaterialTheme.typography.bodySmall)
        if (durationMs > 0L) {
            Slider(
                value = positionMs.coerceIn(0L, durationMs).toFloat(),
                onValueChange = { value -> if (player.isSeekable) player.time = value.toLong() },
                valueRange = 0f..durationMs.toFloat()
            )
            Text(
                "${formatVlcTime(positionMs)} / ${formatVlcTime(durationMs)}",
                color = Color.White,
                style = MaterialTheme.typography.labelSmall
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = onBack) { Text("Back") }
            TextButton(onClick = { if (player.isPlaying) player.pause() else player.play() }) {
                Text(if (playing) "Pause" else "Play")
            }
            TextButton(onClick = {
                if (player.isSeekable) player.time = (player.time - 10_000L).coerceAtLeast(0L)
            }) { Text("−10s") }
            TextButton(onClick = {
                if (player.isSeekable) player.time = (player.time + 10_000L).coerceAtMost(player.length.coerceAtLeast(0L))
            }) { Text("+10s") }
            TextButton(onClick = {
                speed = when (speed) {
                    0.75f -> 1f
                    1f -> 1.25f
                    1.25f -> 1.5f
                    1.5f -> 2f
                    else -> 0.75f
                }
                player.setRate(speed)
            }) { Text("${speed}×") }
        }
        }
    }
}

private fun formatVlcTime(milliseconds: Long): String {
    val totalSeconds = (milliseconds / 1000L).coerceAtLeast(0L)
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0) "%d:%02d:%02d".format(hours, minutes, seconds)
    else "%02d:%02d".format(minutes, seconds)
}
