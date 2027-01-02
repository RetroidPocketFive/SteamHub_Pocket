@file:androidx.annotation.OptIn(markerClass = [androidx.media3.common.util.UnstableApi::class])

package com.streamhub.pocket.downloads

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.Clock
import androidx.media3.datasource.DataSpec
import androidx.media3.exoplayer.offline.Download
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.transformer.*
import com.streamhub.pocket.DiagnosticLogger
import java.io.File
import java.io.OutputStream
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** The user's download folder: finished downloads are written here as normal video files. */
object Folder {
    private val scope = MainScope()
    private val lock = Mutex()
    private val queued = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()

    fun prefs(c: Context) = c.getSharedPreferences("folder", Context.MODE_PRIVATE)

    fun set(c: Context, uri: Uri) {
        c.contentResolver.takePersistableUriPermission(
            uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        prefs(c).edit().putString("tree", uri.toString()).apply()
        Downloads.manager(c).downloadIndex.getDownloads(Download.STATE_COMPLETED).use {
            while (it.moveToNext()) export(c, it.download)
        }
    }

    /** Null when no folder is chosen or it can no longer be written, e.g. the card was removed. */
    fun get(c: Context): DocumentFile? = prefs(c).getString("tree", null)?.let {
        runCatching { DocumentFile.fromTreeUri(c, Uri.parse(it)) }.getOrNull()
    }?.takeIf { it.canWrite() }

    fun videos(c: Context): List<DocumentFile> = get(c)?.listFiles()?.filter { file ->
        val name = file.name.orEmpty().lowercase()
        file.isFile && listOf(".mp4", ".m4v", ".mov", ".avi", ".mkv", ".webm", ".ts").any { name.endsWith(it) }
    }.orEmpty()

    fun export(context: Context, download: Download) {
        val c = context.applicationContext
        val id = download.request.id
        if (get(c) == null || !queued.add(id)) return
        scope.launch {
            lock.withLock {
                try {
                    val file = save(c, download)
                    prefs(c).edit().putString("done:$id", file.toString()).remove("error:$id").apply()
                    // Carry the watch position over to the saved file.
                    val resume = c.getSharedPreferences("resume", Context.MODE_PRIVATE)
                    resume.edit().putLong(file.toString().hashCode().toString(),
                        resume.getLong(id.hashCode().toString(), 0L)).apply()
                    Downloads.manager(c).removeDownload(id) // direct: safe while in the background
                } catch (e: Exception) {
                    prefs(c).edit().putBoolean("error:$id", true).apply()
                    DiagnosticLogger.record("download", "save_failed", "message" to e.message)
                } finally {
                    queued.remove(id)
                }
            }
        }
    }

    private suspend fun save(c: Context, download: Download): Uri {
        val request = download.request
        val info = DownloadInfo.decode(request.data)
        val cache = Downloads.cache(c, info.volumeId) ?: error("Temporary storage unavailable")
        val path = request.uri.path.orEmpty().lowercase()
        val streamed = request.mimeType in listOf(MimeTypes.APPLICATION_M3U8, MimeTypes.APPLICATION_MPD) ||
            path.endsWith(".m3u8") || path.endsWith(".mpd")
        val ext = if (streamed) "mp4" else
            listOf("mkv", "webm", "m4v", "mov", "avi", "ts", "mp4")
                .firstOrNull { path.endsWith(".$it") } ?: "mp4"
        val base = info.title.removeSuffix(".$ext").replace(Regex("[\\\\/:*?\"<>|]"), "_").take(80)
        // HLS and DASH arrive in pieces, so combine them into one MP4 first.
        val temp = if (streamed) File(c.cacheDir, "convert.mp4").also { it.delete() } else null
        if (temp != null) convert(c, request.toMediaItem(), DefaultMediaSourceFactory(
            Downloads.offlineSource(cache)), temp)
        return withContext(Dispatchers.IO) {
            val folder = get(c) ?: error("Download folder unavailable")
            val part = folder.createFile("application/octet-stream", "$base.$ext.part")
                ?: error("Cannot create a file in the folder")
            try {
                c.contentResolver.openOutputStream(part.uri)!!.use { out ->
                    if (temp != null) temp.inputStream().use { it.copyTo(out) }
                    else copyCached(Downloads.offlineSource(cache).createDataSource(), request.uri, out)
                }
                check(part.renameTo("$base.$ext")) { "Cannot name the saved file" }
                part.uri
            } catch (e: Exception) {
                part.delete()
                throw e
            } finally {
                temp?.delete()
            }
        }
    }

    private fun copyCached(source: androidx.media3.datasource.DataSource, uri: Uri, out: OutputStream) {
        try {
            source.open(DataSpec(uri))
            val buffer = ByteArray(256 * 1024)
            while (true) {
                val count = source.read(buffer, 0, buffer.size)
                if (count == -1) break
                out.write(buffer, 0, count)
            }
        } finally {
            source.close()
        }
    }

    private suspend fun convert(
        c: Context, item: MediaItem, sources: DefaultMediaSourceFactory, output: File
    ) = suspendCancellableCoroutine<Unit> { done ->
        val transformer = Transformer.Builder(c)
            .setAssetLoaderFactory(ExoPlayerAssetLoader.Factory(
                c, DefaultDecoderFactory.Builder(c).build(), Clock.DEFAULT, sources))
            .addListener(object : Transformer.Listener {
                override fun onCompleted(composition: Composition, result: ExportResult) =
                    done.resume(Unit)
                override fun onError(
                    composition: Composition, result: ExportResult, exception: ExportException
                ) = done.resumeWithException(exception)
            }).build()
        transformer.start(item, output.absolutePath)
    }
}

/** Progress text for a link, or null if it has not been downloaded. */
@androidx.compose.runtime.Composable
fun downloadStatus(url: String): String? {
    val context = androidx.compose.ui.platform.LocalContext.current
    val status = androidx.compose.runtime.produceState<String?>(null, url) {
        while (true) {
            val manager = Downloads.manager(context)
            val d = manager.currentDownloads.firstOrNull { it.request.id == url }
                ?: manager.downloadIndex.getDownload(url)
            val saved = Folder.prefs(context).getString("done:$url", null)
            value = when {
                d == null -> saved?.takeIf {
                    DocumentFile.fromSingleUri(context, Uri.parse(it))?.exists() == true
                }?.let { "Downloaded" }
                d.state == Download.STATE_COMPLETED ->
                    if (Folder.prefs(context).getBoolean("error:$url", false)) "Couldn't save"
                    else "Saving…"
                d.state == Download.STATE_FAILED -> "Download failed"
                d.state == Download.STATE_STOPPED -> "Paused"
                d.percentDownloaded >= 0 -> "${d.percentDownloaded.toInt()}%"
                else -> "Downloading…"
            }
            delay(1000)
        }
    }
    return status.value
}
