package com.streamhub.pocket.downloads

import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

/** Uses the URL extension first, then a lightweight HEAD request for extensionless links. */
suspend fun mediaItemFor(url: String, headers: Map<String, String>): MediaItem =
    withContext(Dispatchers.IO) {
        val path = url.substringBefore('?').lowercase()
        val known = listOf(".mp4", ".mkv", ".webm", ".m3u8", ".mpd", ".ism/manifest", ".ismc").any { path.endsWith(it) }
        val type = if (known) null else runCatching {
            val connection = URL(url).openConnection() as HttpURLConnection
            try {
                connection.requestMethod = "HEAD"
                connection.instanceFollowRedirects = true
                connection.connectTimeout = 8000
                connection.readTimeout = 8000
                headers.forEach { (name, value) -> connection.setRequestProperty(name, value) }
                connection.connect()
                connection.contentType?.lowercase()
            } finally {
                connection.disconnect()
            }
        }.getOrNull()
        val mime = when {
            type == null -> null
            "mpegurl" in type -> MimeTypes.APPLICATION_M3U8
            "dash+xml" in type -> MimeTypes.APPLICATION_MPD
            "vnd.ms-sstr+xml" in type -> "application/vnd.ms-sstr+xml"
            else -> null
        }
        MediaItem.Builder().setUri(url).setMimeType(mime).build()
    }
