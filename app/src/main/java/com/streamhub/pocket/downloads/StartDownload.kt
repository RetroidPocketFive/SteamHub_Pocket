@file:androidx.annotation.OptIn(markerClass = [androidx.media3.common.util.UnstableApi::class])

package com.streamhub.pocket.downloads

import android.content.Context
import androidx.media3.common.MediaItem
import androidx.media3.common.TrackSelectionParameters
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.offline.DownloadHelper
import androidx.media3.exoplayer.offline.DownloadService
import java.io.IOException

/** Reads the stream, picks the highest quality the device supports, then queues it. */
fun startDownload(context: Context, url: String, volumeId: String,
    headers: Map<String, String>, onResult: (String) -> Unit) {
    if (!url.startsWith("https://")) return onResult("Only HTTPS links can be downloaded.")
    val app = context.applicationContext
    // The URL is the download's id: adding it again would orphan files on the other volume.
    if (Downloads.manager(app).downloadIndex.getDownload(url) != null) {
        return onResult("Already in Downloads. Delete it there to download it again.")
    }
    val helper = DownloadHelper.forMediaItem(
        app, MediaItem.fromUri(url), DefaultRenderersFactory(app), httpSource(url, headers)
    )
    helper.prepare(object : DownloadHelper.Callback {
        override fun onPrepared(helper: DownloadHelper) {
            try {
                val best = TrackSelectionParameters.Builder(app)
                    .setForceHighestSupportedBitrate(true).build()
                for (period in 0 until helper.periodCount) {
                    helper.clearTrackSelections(period)
                    helper.addTrackSelection(period, best)
                }
                val title = url.substringBefore('?').substringAfterLast('/').ifBlank { "Video" }
                val request = helper.getDownloadRequest(url, DownloadInfo(volumeId, title, headers).encode())
                DownloadService.sendAddDownload(app, VideoDownloadService::class.java, request, false)
                onResult("Added to Downloads.")
            } catch (e: Exception) {
                onResult("Could not download: ${e.message}")
            } finally {
                helper.release()
            }
        }

        override fun onPrepareError(helper: DownloadHelper, e: IOException) {
            helper.release()
            onResult("Could not read this stream: ${e.message}")
        }
    })
}
