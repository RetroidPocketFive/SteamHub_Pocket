@file:androidx.annotation.OptIn(markerClass = [androidx.media3.common.util.UnstableApi::class])

package com.streamhub.pocket.downloads

import android.app.Notification
import androidx.media3.exoplayer.offline.Download
import androidx.media3.exoplayer.offline.DownloadNotificationHelper
import androidx.media3.exoplayer.offline.DownloadService
import androidx.media3.exoplayer.scheduler.PlatformScheduler
import com.streamhub.pocket.R

class VideoDownloadService : DownloadService(
    1001, DEFAULT_FOREGROUND_NOTIFICATION_UPDATE_INTERVAL,
    "downloads", R.string.download_channel, 0
) {
    override fun getDownloadManager() = Downloads.manager(this)
    override fun getScheduler() = PlatformScheduler(this, 1)
    override fun getForegroundNotification(
        downloads: MutableList<Download>, notMetRequirements: Int
    ): Notification = DownloadNotificationHelper(this, "downloads").buildProgressNotification(
        this, android.R.drawable.stat_sys_download, null, null, downloads, notMetRequirements
    )
}
