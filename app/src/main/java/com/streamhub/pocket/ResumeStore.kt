package com.streamhub.pocket

import android.content.Context
import androidx.media3.common.Player

/** Playback position per video; streamed and downloaded copies share the same link. */
object ResumeStore {
    private fun prefs(c: Context) = c.getSharedPreferences("resume", Context.MODE_PRIVATE)
    private fun key(url: String) = url.hashCode().toString()

    fun position(c: Context, url: String) = prefs(c).getLong(key(url), 0L)

    fun save(c: Context, url: String, player: Player) {
        val position = player.currentPosition
        val length = player.duration
        val finished = length > 0 && position > length * 0.95
        if (finished) prefs(c).edit().remove(key(url)).apply()
        else if (position > 10_000) prefs(c).edit().putLong(key(url), position).apply()
    }
}
