@file:androidx.annotation.OptIn(markerClass = [androidx.media3.common.util.UnstableApi::class])

package com.streamhub.pocket

import android.app.Activity
import android.view.KeyEvent
import android.view.View
import android.view.LayoutInflater
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.streamhub.pocket.downloads.*
import kotlinx.coroutines.delay

/** [offline] true means [url] is the id of a completed download. */
@Composable
fun PlayerScreen(
    url: String,
    offline: Boolean,
    headers: Map<String, String>,
    title: String?,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var status by remember(url) { mutableStateOf<String?>("Connecting…") }
    var notice by remember(url) { mutableStateOf<String?>(null) }
    var showTracks by remember { mutableStateOf(false) }
    var showSpeed by remember { mutableStateOf(false) }
    var showResize by remember { mutableStateOf(false) }
    var selectedSpeed by remember(url) { mutableFloatStateOf(1f) }
    var resizeMode by remember(url) { mutableIntStateOf(AspectRatioFrameLayout.RESIZE_MODE_FIT) }
    var playerView by remember { mutableStateOf<PlayerView?>(null) }

    LaunchedEffect(notice) {
        if (notice != null && notice != "Preparing…") {
            delay(4000)
            notice = null
        }
    }

    val player = remember(url, offline) {
        val saved = if (offline) Downloads.manager(context).downloadIndex.getDownload(url) else null
        val cache = saved?.let {
            Downloads.cache(context, DownloadInfo.decode(it.request.data).volumeId)
        }
        val builder = ExoPlayer.Builder(context)
        if (!offline) builder.setMediaSourceFactory(
            DefaultMediaSourceFactory(httpSource(url, headers))
        )
        if (cache != null) builder.setMediaSourceFactory(
            DefaultMediaSourceFactory(Downloads.offlineSource(cache))
        )
        builder.build().apply {
            DiagnosticLogger.record("playback", "player_created", "offline" to offline, "url" to url,
                "header_names" to headers.keys.joinToString(","))
            addListener(object : Player.Listener {
                override fun onIsPlayingChanged(isPlaying: Boolean) {
                    DiagnosticLogger.record("playback", "is_playing_changed", "playing" to isPlaying,
                        "position_ms" to currentPosition)
                    if (isPlaying) status = null
                }
                override fun onPlaybackStateChanged(playbackState: Int) {
                    DiagnosticLogger.record("playback", "state_changed", "state" to when (playbackState) {
                        Player.STATE_IDLE -> "idle"
                        Player.STATE_BUFFERING -> "buffering"
                        Player.STATE_READY -> "ready"
                        Player.STATE_ENDED -> "ended"
                        else -> playbackState.toString()
                    }, "position_ms" to currentPosition, "buffered_ms" to bufferedPosition)
                    if (playbackState == Player.STATE_READY) status = null
                }
                override fun onPlayerError(e: PlaybackException) {
                    DiagnosticLogger.record("playback", "player_error",
                        "error_code" to e.errorCodeName, "message" to e.message,
                        "cause" to e.cause?.javaClass?.simpleName)
                    status = "Playback failed: ${e.errorCodeName}"
                }
            })
            if (offline) {
                if (saved != null && cache != null) {
                    setMediaItem(saved.request.toMediaItem())
                    prepare()
                } else {
                    status = "This download isn't available. Check the SD card."
                }
            }
            playWhenReady = true
        }
    }

    LaunchedEffect(player) {
        if (!offline) {
            DiagnosticLogger.record("playback", "prepare_started", "engine" to "Media3", "url" to url)
            player.setMediaItem(mediaItemFor(url, headers))
            player.prepare()
        }
    }

    val owner = LocalLifecycleOwner.current
    DisposableEffect(player, owner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) player.pause()
        }
        owner.lifecycle.addObserver(observer)
        onDispose {
            owner.lifecycle.removeObserver(observer)
            player.release()
        }
    }

    BackHandler(onBack = onBack)

    var choosing by remember { mutableStateOf(false) }
    var controlsShown by remember { mutableStateOf(true) }
    OnControllerButton { code ->
        when (code) {
            KeyEvent.KEYCODE_BUTTON_L2 -> player.seekBack()
            KeyEvent.KEYCODE_BUTTON_R2 -> player.seekForward()
            KeyEvent.KEYCODE_BUTTON_Y -> if (!offline) choosing = true
            KeyEvent.KEYCODE_BUTTON_A -> if (player.isPlaying) player.pause() else player.play()
            else -> return@OnControllerButton false
        }
        true
    }

    val view = LocalView.current
    DisposableEffect(Unit) {
        val window = (context as Activity).window
        val bars = WindowCompat.getInsetsController(window, view)
        bars.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        bars.hide(WindowInsetsCompat.Type.systemBars())
        view.keepScreenOn = true
        onDispose {
            bars.show(WindowInsetsCompat.Type.systemBars())
            view.keepScreenOn = false
        }
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(
            factory = { ctx ->
                (LayoutInflater.from(ctx).inflate(R.layout.player_view, null) as PlayerView).apply {
                    setShutterBackgroundColor(android.graphics.Color.BLACK)
                    setKeepContentOnPlayerReset(true)
                    setControllerVisibilityListener(PlayerView.ControllerVisibilityListener {
                        controlsShown = it == View.VISIBLE
                    })
                    resizeMode = resizeMode
                    playerView = this
                    post { requestFocus() }
                }
            },
            update = {
                it.player = player
                it.resizeMode = resizeMode
            },
            modifier = Modifier.fillMaxSize()
        )

        if (controlsShown) {
            Row(
                modifier = Modifier.align(Alignment.TopEnd).padding(8.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                TextButton(onClick = { showTracks = true }) { Text("Tracks") }
                TextButton(onClick = { showSpeed = true }) {
                    Text("Speed ${"%.2f".format(java.util.Locale.US, selectedSpeed)}×")
                }
                TextButton(onClick = { showResize = true }) {
                    Text(
                        when (resizeMode) {
                            AspectRatioFrameLayout.RESIZE_MODE_ZOOM -> "Zoom"
                            AspectRatioFrameLayout.RESIZE_MODE_FILL -> "Stretch"
                            else -> "Fit"
                        }
                    )
                }
            }
        }
        // Keep the download action visible even when Media3 auto-hides its playback controls.
        if (!offline) {
            TextButton(
                onClick = { choosing = true },
                modifier = Modifier.align(Alignment.TopEnd).padding(top = if (controlsShown) 52.dp else 8.dp, end = 8.dp)
            ) { Text("Download (Y)") }
        }
        (notice ?: status)?.let {
            Text(
                it,
                Modifier.align(Alignment.TopStart).padding(16.dp),
                color = Color.White
            )
        }
    }

    if (showTracks) {
        val groups = player.currentTracks.groups.filter {
            it.type == C.TRACK_TYPE_AUDIO || it.type == C.TRACK_TYPE_TEXT
        }
        AlertDialog(
            onDismissRequest = { showTracks = false },
            title = { Text("Audio and subtitles") },
            text = {
                Column(
                    Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())
                ) {
                    if (groups.isEmpty()) {
                        Text("No selectable audio or subtitle tracks were reported by this stream.")
                    }
                    groups.forEach { group ->
                        Text(
                            if (group.type == C.TRACK_TYPE_AUDIO) "AUDIO" else "SUBTITLES",
                            style = MaterialTheme.typography.labelLarge
                        )
                        for (index in 0 until group.length) {
                            val format = group.getTrackFormat(index)
                            val label = listOfNotNull(
                                format.label?.takeIf { it.isNotBlank() },
                                format.language?.uppercase()?.takeIf { it != "UND" },
                                format.sampleMimeType
                            ).distinct().joinToString(" • ").ifBlank { "Track ${index + 1}" }
                            val selected = group.isTrackSelected(index)
                            TextButton(
                                onClick = {
                                    player.trackSelectionParameters =
                                        player.trackSelectionParameters.buildUpon()
                                            .setTrackTypeDisabled(group.type, false)
                                            .setOverrideForType(
                                                TrackSelectionOverride(
                                                    group.mediaTrackGroup,
                                                    listOf(index)
                                                )
                                            )
                                            .build()
                                    showTracks = false
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    (if (selected) "✓  " else "     ") + label,
                                    color = if (selected) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                    TextButton(
                        onClick = {
                            player.trackSelectionParameters =
                                player.trackSelectionParameters.buildUpon()
                                    .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                                    .clearOverridesOfType(C.TRACK_TYPE_TEXT)
                                    .build()
                            showTracks = false
                        }
                    ) { Text("Turn subtitles off") }
                }
            },
            confirmButton = {
                TextButton(onClick = { showTracks = false }) { Text("Close") }
            }
        )
    }

    if (showSpeed) {
        val speeds = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f)
        AlertDialog(
            onDismissRequest = { showSpeed = false },
            title = { Text("Playback speed") },
            text = {
                Column {
                    speeds.forEach { speed ->
                        TextButton(
                            onClick = {
                                selectedSpeed = speed
                                player.setPlaybackSpeed(speed)
                                showSpeed = false
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                (if (selectedSpeed == speed) "✓  " else "     ") +
                                    "${"%.2f".format(java.util.Locale.US, speed)}×"
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSpeed = false }) { Text("Close") }
            }
        )
    }

    if (showResize) {
        val modes = listOf(
            AspectRatioFrameLayout.RESIZE_MODE_FIT to "Fit (show full picture)",
            AspectRatioFrameLayout.RESIZE_MODE_ZOOM to "Zoom (fill screen)",
            AspectRatioFrameLayout.RESIZE_MODE_FILL to "Stretch (fill without cropping)"
        )
        AlertDialog(
            onDismissRequest = { showResize = false },
            title = { Text("Picture size") },
            text = {
                Column {
                    modes.forEach { (mode, label) ->
                        TextButton(
                            onClick = {
                                resizeMode = mode
                                playerView?.resizeMode = mode
                                showResize = false
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text((if (resizeMode == mode) "✓  " else "     ") + label)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showResize = false }) { Text("Close") }
            }
        )
    }

    if (choosing) AlertDialog(
        onDismissRequest = { choosing = false },
        title = { Text("Download in original quality to") },
        text = {
            Column {
                val secureDownload = url.startsWith("https://", ignoreCase = true)
                if (!secureDownload) {
                    Text("This provider supplied an HTTP link. Playback can work, but downloads currently require HTTPS.")
                }
                Downloads.volumes(context).forEach { volume ->
                    Button(
                        enabled = secureDownload,
                        onClick = {
                            choosing = false
                            notice = "Preparing…"
                            startDownload(context, url, title, volume.id, headers) { notice = it }
                        },
                        modifier = Modifier.focusOutline()
                    ) {
                        Text(
                            "${volume.label} (${volume.root.usableSpace / 1_000_000_000} GB free)"
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { choosing = false },
                modifier = Modifier.focusOutline()
            ) { Text("Cancel") }
        }
    )
}
