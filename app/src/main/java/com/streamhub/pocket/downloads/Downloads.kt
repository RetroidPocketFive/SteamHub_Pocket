@file:androidx.annotation.OptIn(markerClass = [androidx.media3.common.util.UnstableApi::class])

package com.streamhub.pocket.downloads

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import androidx.core.content.ContextCompat
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.ResolvingDataSource
import org.json.JSONObject
import android.os.Environment
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.NoOpCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.exoplayer.offline.*
import androidx.media3.exoplayer.scheduler.Requirements
import java.io.File
import java.io.IOException
import java.util.concurrent.Executors

data class Volume(val id: String, val label: String, val root: File)

/** Stored in DownloadRequest.data so each download remembers its volume and title. */
data class DownloadInfo(
    val volumeId: String, val title: String, val headers: Map<String, String> = emptyMap(),
    val page: String? = null
) {
    fun encode() = JSONObject()
        .put("volume", volumeId).put("title", title).put("headers", JSONObject(headers)).put("page", page)
        .toString().toByteArray()

    companion object {
        fun decode(data: ByteArray): DownloadInfo {
            val text = String(data)
            if (!text.startsWith("{")) { // Milestone 3 format
                val parts = text.split("\n", limit = 2)
                return DownloadInfo(parts[0], parts.getOrElse(1) { "Video" })
            }
            val json = JSONObject(text)
            val h = json.getJSONObject("headers")
            return DownloadInfo(json.getString("volume"), json.getString("title"),
                h.keys().asSequence().associateWith { h.getString(it) },
                json.optString("page").ifBlank { null })
        }
    }
}

/** Adds the source's headers. Cookies only go to the host they came from. */
fun httpSource(url: String, headers: Map<String, String>): DataSource.Factory {
    val host = Uri.parse(url).host
    return ResolvingDataSource.Factory(DefaultHttpDataSource.Factory()) { spec ->
        spec.withAdditionalHeaders(
            if (spec.uri.host == host) headers else headers - "Cookie")
    }
}

object Downloads {
    private var manager: DownloadManager? = null
    private var database: StandaloneDatabaseProvider? = null
    private val caches = mutableMapOf<String, SimpleCache>()
    private val executor = Executors.newFixedThreadPool(8)

    private fun prefs(c: Context) = c.getSharedPreferences("downloads", Context.MODE_PRIVATE)
    fun wifiOnly(c: Context) = prefs(c).getBoolean("wifi_only", true)
    fun parallel(c: Context) = prefs(c).getInt("parallel", 3)

    fun requirements(wifiOnly: Boolean) =
        Requirements(if (wifiOnly) Requirements.NETWORK_UNMETERED else Requirements.NETWORK)

    fun setWifiOnly(c: Context, value: Boolean) {
        prefs(c).edit().putBoolean("wifi_only", value).apply()
        DownloadService.sendSetRequirements(
            c, VideoDownloadService::class.java, requirements(value), false
        )
    }

    fun setParallel(c: Context, value: Int) {
        prefs(c).edit().putInt("parallel", value).apply()
        manager(c).maxParallelDownloads = value
    }

    /** Internal storage, plus a removable SD card if one is mounted. */
    fun volumes(c: Context): List<Volume> = buildList {
        add(Volume("internal", "Internal storage", c.filesDir))
        c.getExternalFilesDirs(null).drop(1).filterNotNull()
            .filter {
                Environment.isExternalStorageRemovable(it) &&
                    Environment.getExternalStorageState(it) == Environment.MEDIA_MOUNTED
            }
            // Path is /storage/<card id>/..., so a different card gets a different id.
            .forEach { add(Volume("sd:" + it.path.split('/')[2], "SD card", it)) }
    }

    @Synchronized
    private fun database(c: Context) =
        database ?: StandaloneDatabaseProvider(c.applicationContext).also { database = it }

    /** Null when the volume (e.g. a removed SD card) is unavailable. */
    @Synchronized
    fun cache(c: Context, volumeId: String): SimpleCache? {
        val volume = volumes(c).firstOrNull { it.id == volumeId } ?: return null
        return caches.getOrPut(volumeId) {
            SimpleCache(File(volume.root, "downloads"), NoOpCacheEvictor(), database(c))
        }
    }

    private fun writer(cache: SimpleCache, request: DownloadRequest) = CacheDataSource.Factory()
        .setCache(cache)
        .setUpstreamDataSourceFactory(
            httpSource(request.uri.toString(), DownloadInfo.decode(request.data).headers))

    /** Read-only source for offline playback: never touches the network. */
    fun offlineSource(cache: SimpleCache) = CacheDataSource.Factory()
        .setCache(cache)
        .setCacheWriteDataSinkFactory(null)

    @Synchronized
    fun manager(c: Context): DownloadManager {
        manager?.let { return it }
        val app = c.applicationContext
        val factory = DownloaderFactory { request ->
            val cache = cache(app, DownloadInfo.decode(request.data).volumeId)
            if (cache != null) DefaultDownloaderFactory(writer(cache, request), executor).createDownloader(request)
            else object : Downloader {
                override fun download(progressListener: Downloader.ProgressListener?) {
                    throw IOException("Storage volume not available")
                }
                override fun cancel() {}
                override fun remove() {}
            }
        }
        return DownloadManager(app, DefaultDownloadIndex(database(app)), factory).also {
            it.requirements = requirements(wifiOnly(app))
            it.maxParallelDownloads = parallel(app)
            manager = it
            watchCards(app, it)
            it.addListener(object : DownloadManager.Listener {
                override fun onDownloadChanged(m: DownloadManager, d: Download, e: Exception?) {
                    if (d.state == Download.STATE_COMPLETED) Folder.export(app, d)
                }
            })
            // Save anything that finished while the app was closed.
            it.downloadIndex.getDownloads(Download.STATE_COMPLETED).use { done ->
                while (done.moveToNext()) Folder.export(app, done.download)
            }
        }
    }

    /** When a card returns, reopen its cache and retry the downloads that failed. */
    private fun watchCards(app: Context, manager: DownloadManager) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context, intent: Intent) {
                volumes(app).filter { it.id.startsWith("sd:") }.forEach { volume ->
                    synchronized(Downloads) { caches.remove(volume.id)?.release() }
                    val failed = manager.downloadIndex.getDownloads(Download.STATE_FAILED)
                    failed.use {
                        while (it.moveToNext()) {
                            val request = it.download.request
                            if (DownloadInfo.decode(request.data).volumeId == volume.id) {
                                DownloadService.sendAddDownload(
                                    app, VideoDownloadService::class.java, request, false)
                            }
                        }
                    }
                }
            }
        }
        val filter = IntentFilter(Intent.ACTION_MEDIA_MOUNTED).apply { addDataScheme("file") }
        ContextCompat.registerReceiver(app, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
    }
}
