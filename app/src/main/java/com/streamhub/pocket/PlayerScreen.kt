@file:androidx.annotation.OptIn(markerClass = [androidx.media3.common.util.UnstableApi::class])

package com.streamhub.pocket

import android.app.Activity
import android.view.KeyEvent
import android.view.View
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import com.streamhub.pocket.downloads.*
import kotlinx.coroutines.delay

/** [offline] true means [url] is the id of a completed download. */
@Composable
fun PlayerScreen(url: String, offline: Boolean, headers: Map<String, String>,
    title: String?, onBack: () -> Unit) {
    val context = LocalContext.current
    var status by remember(url) { mutableStateOf<String?>("Connecting…") }
    var notice by remember(url) { mutableStateOf<String?>(null) }
    LaunchedEffect(notice) {
        if (notice != null && notice != "Preparing…") { delay(4000); notice = null }
    }
    val player = remember(url, offline) {
        val saved = if (offline) Downloads.manager(context).downloadIndex.getDownload(url) else null
        val cache = saved?.let {
            Downloads.cache(context, DownloadInfo.decode(it.request.data).volumeId)
        }
        val builder = ExoPlayer.Builder(context)
        if (!offline) builder.setMediaSourceFactory(DefaultMediaSourceFactory(httpSource(url, headers)))
        if (cache != null) builder.setMediaSourceFactory(
            DefaultMediaSourceFactory(Downloads.offlineSource(cache)))
        builder.build().apply {
            addListener(object : Player.Listener {
                override fun onIsPlayingChanged(isPlaying: Boolean) {
                    if (isPlaying) status = null
                }
                override fun onPlaybackStateChanged(playbackState: Int) {
                    if (playbackState == Player.STATE_READY) status = null
                }
                override fun onPlayerError(e: PlaybackException) {
                    status = "Playback failed: ${e.errorCodeName}"
                }
            })
            if (offline) {
                if (saved != null && cache != null) {
                    setMediaItem(saved.request.toMediaItem())
                    prepare()
                } else status = "This download isn't available. Check the SD card."
            }
            playWhenReady = true
        }
    }
    LaunchedEffect(player) {
        if (!offline) {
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
        onDispose { owner.lifecycle.removeObserver(observer); player.release() }
    }
    BackHandler(onBack = onBack)

    var choosing by remember { mutableStateOf(false) }
    var controlsShown by remember { mutableStateOf(true) }
    OnControllerButton { code ->
        when (code) {
            KeyEvent.KEYCODE_BUTTON_L2 -> player.seekBack()
            KeyEvent.KEYCODE_BUTTON_R2 -> player.seekForward()
            KeyEvent.KEYCODE_BUTTON_Y -> if (!offline) choosing = true
            else -> return@OnControllerButton false
        }
        true
    }
    val view = LocalView.current
    DisposableEffect(Unit) {
        val window = (context as Activity).window
        val bars = WindowCompat.getInsetsController(window, view)
        bars.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        bars.hide(WindowInsetsCompat.Type.systemBars())
        view.keepScreenOn = true
        onDispose { bars.show(WindowInsetsCompat.Type.systemBars()); view.keepScreenOn = false }
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    setControllerVisibilityListener(PlayerView.ControllerVisibilityListener {
                        controlsShown = it == View.VISIBLE
                    })
                    post { requestFocus() }
                }
            },
            update = { it.player = player },
            modifier = Modifier.fillMaxSize()
        )
        if (controlsShown && !offline) {
            TextButton({ choosing = true }, Modifier.align(Alignment.TopEnd).padding(12.dp)) {
                Text("Download (Y)")
            }
        }
        (notice ?: status)?.let { Text(it, Modifier.align(Alignment.TopStart).padding(16.dp), color = Color.White) }
    }

    if (choosing) AlertDialog(
        onDismissRequest = { choosing = false },
        title = { Text("Download in original quality to") },
        text = {
            Column {
                Downloads.volumes(context).forEach { volume ->
                    Button(
                        onClick = {
                            choosing = false
                            notice = "Preparing…"
                            startDownload(context, url, title, volume.id, headers) { notice = it }
                        },
                        modifier = Modifier.focusOutline()
                    ) { Text("${volume.label} (${volume.root.usableSpace / 1_000_000_000} GB free)") }
                }
            }
        },
        confirmButton = {
            TextButton({ choosing = false }, Modifier.focusOutline()) { Text("Cancel") }
        }
    )
}
