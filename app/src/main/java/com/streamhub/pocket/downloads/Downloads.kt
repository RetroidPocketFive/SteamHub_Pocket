@file:androidx.annotation.OptIn(markerClass = [androidx.media3.common.util.UnstableApi::class])

package com.streamhub.pocket.downloads

import android.content.Context
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.exoplayer.offline.DownloadManager
import androidx.media3.exoplayer.offline.DownloadRequest
import androidx.media3.exoplayer.offline.DownloadService
import androidx.media3.exoplayer.scheduler.Scheduler
import androidx.media3.exoplayer.upstream.DefaultBandwidthMeter
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.exoplayer.offline.DownloaderConstructorHelper
import androidx.media3.exoplayer.upstream.cache.Cache
import androidx.media3.exoplayer.upstream.cache.NoOpCacheEvictor
import androidx.media3.exoplayer.upstream.cache.SimpleCache
import java.io.File
import java.util.concurrent.Executors

/**
 * Process-wide Media3 download manager. The cache and database are stored in app-private
 * external files storage when available, falling back to internal files storage.
 */
object Downloads {
    @Volatile private var instance: DownloadManager? = null

    fun manager(context: Context): DownloadManager {
        return instance ?: synchronized(this) {
            instance ?: createManager(context.applicationContext).also { instance = it }
        }
    }

    private fun createManager(context: Context): DownloadManager {
        val root = context.getExternalFilesDir(null) ?: context.filesDir
        val downloadDirectory = File(root, "offline_media").apply { mkdirs() }
        val databaseProvider = StandaloneDatabaseProvider(context)
        val cache: Cache = SimpleCache(
            downloadDirectory,
            NoOpCacheEvictor(),
            databaseProvider
        )
        val httpFactory = DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(true)
        val dataSourceFactory = DefaultDataSource.Factory(context, httpFactory)
        return DownloadManager(
            context,
            databaseProvider,
            cache,
            dataSourceFactory,
            Executors.newFixedThreadPool(3)
        ).apply {
            maxParallelDownloads = 3
        }
    }
}
