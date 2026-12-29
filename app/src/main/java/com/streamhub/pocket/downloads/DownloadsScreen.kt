@file:androidx.annotation.OptIn(markerClass = [androidx.media3.common.util.UnstableApi::class])

package com.streamhub.pocket.downloads

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.media3.exoplayer.offline.Download
import androidx.media3.exoplayer.offline.DownloadService
import com.streamhub.pocket.focusOutline
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

@Composable
fun DownloadsScreen(modifier: Modifier = Modifier, onPlay: (String) -> Unit) {
    val context = LocalContext.current
    val manager = remember { Downloads.manager(context) }
    var items by remember { mutableStateOf(emptyList<Download>()) }
    LaunchedEffect(Unit) {
        while (true) {
            val saved = withContext(Dispatchers.IO) {
                buildList {
                    manager.downloadIndex.getDownloads().use { while (it.moveToNext()) add(it.download) }
                }
            }
            val live = manager.currentDownloads.associateBy { it.request.id }
            items = saved.map { live[it.request.id] ?: it }
            delay(1000)
        }
    }
    val service = VideoDownloadService::class.java
    var pendingDelete by remember { mutableStateOf<Download?>(null) }
    pendingDelete?.let { download ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Delete this download?") },
            text = { Text(DownloadInfo.decode(download.request.data).title) },
            confirmButton = {
                TextButton(modifier = Modifier.focusOutline(), onClick = {
                    DownloadService.sendRemoveDownload(context, service, download.request.id, false)
                    pendingDelete = null
                }) { Text("Delete") }
            },
            dismissButton = {
                TextButton(modifier = Modifier.focusOutline(), onClick = { pendingDelete = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    LazyColumn(modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        item { Text("Downloads", style = MaterialTheme.typography.headlineMedium) }
        if (items.isEmpty()) item { Text("Play a video, then tap Download.") }
        items(items, key = { it.request.id }) { d ->
            val info = DownloadInfo.decode(d.request.data)
            val volume = Downloads.volumes(context).firstOrNull { it.id == info.volumeId }
            val status = when {
                volume == null -> "SD card not available"
                d.state == Download.STATE_COMPLETED -> "Ready offline"
                d.state == Download.STATE_FAILED -> "Failed"
                d.state == Download.STATE_STOPPED -> "Paused"
                d.state == Download.STATE_REMOVING -> "Deleting"
                d.state == Download.STATE_DOWNLOADING ->
                    "Downloading ${d.percentDownloaded.coerceAtLeast(0f).toInt()}%"
                manager.notMetRequirements != 0 -> "Waiting for allowed network"
                else -> "Queued"
            }
            Column(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
                Text(info.title)
                Text("$status · ${volume?.label ?: "removed"} · ${d.bytesDownloaded / 1_000_000} MB",
                    style = MaterialTheme.typography.bodySmall)
                Row {
                    if (volume == null) return@Row
                    when (d.state) {
                        Download.STATE_COMPLETED ->
                            TextButton(modifier = Modifier.focusOutline(), onClick = { onPlay(d.request.id) }) { Text("Play") }
                        Download.STATE_FAILED -> TextButton(modifier = Modifier.focusOutline(), onClick = {
                            DownloadService.sendAddDownload(context, service, d.request, false)
                        }) { Text("Retry") }
                        Download.STATE_STOPPED -> TextButton(modifier = Modifier.focusOutline(), onClick = {
                            DownloadService.sendSetStopReason(
                                context, service, d.request.id, Download.STOP_REASON_NONE, false)
                        }) { Text("Resume") }
                        Download.STATE_QUEUED, Download.STATE_DOWNLOADING -> TextButton(modifier = Modifier.focusOutline(), onClick = {
                            DownloadService.sendSetStopReason(context, service, d.request.id, 1, false)
                        }) { Text("Pause") }
                    }
                    TextButton(modifier = Modifier.focusOutline(), onClick = {
                        pendingDelete = d
                    }) { Text("Delete") }
                }
            }
        }
    }
}

@Composable
fun DownloadSettings() {
    val context = LocalContext.current
    var wifiOnly by remember { mutableStateOf(Downloads.wifiOnly(context)) }
    var parallel by remember { mutableIntStateOf(Downloads.parallel(context)) }
    Row {
        Text("Download on Wi-Fi only", Modifier.weight(1f))
        Switch(wifiOnly, { wifiOnly = it; Downloads.setWifiOnly(context, it) },
            modifier = Modifier.focusOutline())
    }
    Text("Simultaneous downloads")
    Row {
        (1..5).forEach { n ->
            FilterChip(
                selected = parallel == n,
                onClick = { parallel = n; Downloads.setParallel(context, n) },
                label = { Text("$n") },
                modifier = Modifier.padding(end = 6.dp).focusOutline()
            )
        }
    }
}
