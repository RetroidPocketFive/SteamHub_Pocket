@file:androidx.annotation.OptIn(markerClass = [androidx.media3.common.util.UnstableApi::class])

package com.streamhub.pocket.downloads

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.documentfile.provider.DocumentFile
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
fun DownloadsScreen(modifier: Modifier = Modifier, onOpenPage: (String) -> Unit = {}, onPlay: (String) -> Unit) {
    val context = LocalContext.current
    val manager = remember { Downloads.manager(context) }
    var items by remember { mutableStateOf(emptyList<Download>()) }
    var speeds by remember { mutableStateOf(emptyMap<String, Long>()) }
    LaunchedEffect(Unit) {
        var last = emptyMap<String, Long>()
        while (true) {
            val saved = withContext(Dispatchers.IO) {
                buildList {
                    manager.downloadIndex.getDownloads().use { while (it.moveToNext()) add(it.download) }
                }
            }
            val live = manager.currentDownloads.associateBy { it.request.id }
            items = saved.map { live[it.request.id] ?: it }
            // The loop waits one second, so the byte difference is roughly bytes per second.
            val now = items.associate { it.request.id to it.bytesDownloaded }
            speeds = now.mapValues { (id, bytes) -> (bytes - (last[id] ?: bytes)).coerceAtLeast(0) }
            last = now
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

    var files by remember { mutableStateOf(emptyList<DocumentFile>()) }
    var refresh by remember { mutableIntStateOf(0) }
    var removeFile by remember { mutableStateOf<DocumentFile?>(null) }
    LaunchedEffect(refresh) {
        while (true) {
            files = withContext(Dispatchers.IO) { Folder.videos(context) }
            delay(5000)
        }
    }
    removeFile?.let { file ->
        AlertDialog(
            onDismissRequest = { removeFile = null },
            title = { Text("Delete this file?") },
            text = { Text(file.name.orEmpty()) },
            confirmButton = {
                TextButton(modifier = Modifier.focusOutline(), onClick = {
                    file.delete(); removeFile = null; refresh++
                }) { Text("Delete") }
            },
            dismissButton = {
                TextButton(modifier = Modifier.focusOutline(), onClick = { removeFile = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    LazyColumn(modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        item { Text("Downloads", style = MaterialTheme.typography.headlineMedium) }
        item { Text("Storage used: ${"%.1f".format(items.sumOf { it.bytesDownloaded } / 1e9)} GB") }
        if (items.isEmpty() && files.isEmpty()) item { Text("Nothing here yet. Choose a folder in Settings, then press Y on a video.") }
        items(files, key = { it.uri.toString() }) { file ->
            Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                Text(file.name.orEmpty())
                Text("${file.length() / 1_000_000} MB", style = MaterialTheme.typography.bodySmall)
                Row {
                    TextButton(modifier = Modifier.focusOutline(), onClick = { onPlay(file.uri.toString()) }) { Text("Play") }
                    TextButton(modifier = Modifier.focusOutline(), onClick = { removeFile = file }) { Text("Delete") }
                }
            }
        }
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
            val speed = speeds[d.request.id] ?: 0L
            val percent = d.percentDownloaded
            val progress = if (d.state != Download.STATE_DOWNLOADING || speed <= 0) "" else {
                val left = if (percent > 0) (d.bytesDownloaded * (100 - percent) / percent / speed / 60).toInt() else null
                " · ${"%.1f".format(speed / 1e6)} MB/s" + (left?.let { " · about ${it + 1} min left" } ?: "")
            }
            Column(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
                Text(info.title)
                Text("$status · ${volume?.label ?: "removed"} · ${d.bytesDownloaded / 1_000_000} MB$progress",
                    style = MaterialTheme.typography.bodySmall)
                Row {
                    if (volume == null) return@Row
                    val page = info.page
                    if (d.state == Download.STATE_FAILED && page != null) {
                        TextButton(modifier = Modifier.focusOutline(), onClick = { onOpenPage(page) }) {
                            Text("Reopen page")
                        }
                    }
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
    var folderName by remember { mutableStateOf(Folder.get(context)?.name) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            Folder.set(context, uri)
            folderName = Folder.get(context)?.name
        }
    }
    Text("Download folder: ${folderName ?: "none (downloads are off)"}")
    Button({ picker.launch(null) }, Modifier.focusOutline()) { Text("Choose download folder") }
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
