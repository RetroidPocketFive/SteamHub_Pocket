@file:androidx.annotation.OptIn(markerClass = [androidx.media3.common.util.UnstableApi::class])

package com.streamhub.pocket.downloads

import android.content.Context
import android.net.Uri
import com.streamhub.pocket.DiagnosticLogger
import androidx.media3.common.TrackSelectionParameters
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.offline.DownloadHelper
import androidx.media3.exoplayer.offline.DownloadService
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val preparing = ConcurrentHashMap.newKeySet<String>()

/** Reads the stream, selects the highest supported quality, then queues it. */
fun startDownload(context: Context, url: String, name: String?, volumeId: String,
    headers: Map<String, String>, maxHeight: Int? = null, page: String? = null,
    onResult: (String) -> Unit) {
    DiagnosticLogger.record("download", "requested", "url" to url, "title" to name,
        "header_names" to headers.keys.joinToString(","))
    if (!url.startsWith("https://")) {
        DiagnosticLogger.record("download", "rejected", "reason" to "non_https")
        return onResult("Only HTTPS links can be downloaded.")
    }
    val app = context.applicationContext
    if (Folder.get(app) == null) {
        return onResult("No download location. Choose a folder in Settings.")
    }
    Folder.prefs(app).edit().remove("done:$url").remove("error:$url").apply()
    if (Downloads.manager(app).downloadIndex.getDownload(url) != null) {
        DiagnosticLogger.record("download", "rejected", "reason" to "already_downloaded")
        return onResult("Already in Downloads. Delete it there to download it again.")
    }
    if (!preparing.add(url)) {
        DiagnosticLogger.record("download", "rejected", "reason" to "already_preparing")
        return onResult("This video is already being prepared.")
    }
    DiagnosticLogger.record("download", "preparation_started")

    val scope = MainScope()
    fun finish(message: String) {
        onResult(message)
        scope.launch { delay(2000); preparing.remove(url) }
    }
    scope.launch {
        try {
            val item = mediaItemFor(url, headers)
            val helper = DownloadHelper.forMediaItem(
                app, item, DefaultRenderersFactory(app), httpSource(url, headers)
            )
            helper.prepare(object : DownloadHelper.Callback {
                override fun onPrepared(helper: DownloadHelper) {
                    try {
                        val best = TrackSelectionParameters.Builder(app)
                            .setForceHighestSupportedBitrate(true)
                            .setMaxVideoSize(Int.MAX_VALUE, maxHeight ?: Int.MAX_VALUE).build()
                        for (period in 0 until helper.periodCount) {
                            helper.clearTrackSelections(period)
                            helper.addTrackSelection(period, best)
                        }
                        val title = name?.takeIf { it.isNotBlank() }
                            ?: Uri.parse(url).lastPathSegment?.ifBlank { null } ?: "Video"
                        val request = helper.getDownloadRequest(
                            url, DownloadInfo(volumeId, title, headers, page).encode()
                        )
                        DownloadService.sendAddDownload(app, VideoDownloadService::class.java, request, false)
                        DiagnosticLogger.record("download", "queued", "title" to title)
                        finish("Added to Downloads.")
                    } catch (e: Exception) {
                        DiagnosticLogger.record("download", "queue_error", "type" to e.javaClass.simpleName, "message" to e.message)
                        finish("Could not download: ${e.message}")
                    } finally {
                        helper.release()
                    }
                }

                override fun onPrepareError(helper: DownloadHelper, e: IOException) {
                    helper.release()
                    DiagnosticLogger.record("download", "prepare_error", "type" to e.javaClass.simpleName, "message" to e.message)
                    finish("Could not read this stream: ${e.message}")
                }
            })
        } catch (e: Exception) {
            DiagnosticLogger.record("download", "preparation_error", "type" to e.javaClass.simpleName, "message" to e.message)
            finish("Could not prepare this stream: ${e.message}")
        }
    }
}
