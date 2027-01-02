package com.streamhub.pocket

import android.os.Build
import android.os.Bundle
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import androidx.media3.exoplayer.offline.DownloadService
import com.streamhub.pocket.downloads.VideoDownloadService
import com.streamhub.pocket.sources.DefaultAddonInstaller
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.graphics.Color

@androidx.annotation.OptIn(markerClass = [androidx.media3.common.util.UnstableApi::class])
class MainActivity : ComponentActivity() {
    private val heldTriggers = mutableSetOf<Int>()

    /** Triggers may report as a key, an axis, or both: fire once per press. */
    private fun trigger(code: Int, down: Boolean): Boolean {
        if (!down) { heldTriggers.remove(code); return false }
        return if (heldTriggers.add(code)) Controller.handler?.invoke(code) == true else true
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val down = event.action == KeyEvent.ACTION_DOWN
        val used = when (event.keyCode) {
            KeyEvent.KEYCODE_BUTTON_L2, KeyEvent.KEYCODE_BUTTON_R2 -> trigger(event.keyCode, down)
            KeyEvent.KEYCODE_BUTTON_L1, KeyEvent.KEYCODE_BUTTON_R1, KeyEvent.KEYCODE_BUTTON_Y, KeyEvent.KEYCODE_BUTTON_X ->
                down && event.repeatCount == 0 && Controller.handler?.invoke(event.keyCode) == true
            else -> false
        }
        return used || super.dispatchKeyEvent(event)
    }

    override fun dispatchGenericMotionEvent(event: MotionEvent): Boolean {
        if (event.isFromSource(InputDevice.SOURCE_JOYSTICK)) {
            val left = maxOf(event.getAxisValue(MotionEvent.AXIS_LTRIGGER), event.getAxisValue(MotionEvent.AXIS_BRAKE))
            val right = maxOf(event.getAxisValue(MotionEvent.AXIS_RTRIGGER), event.getAxisValue(MotionEvent.AXIS_GAS))
            trigger(KeyEvent.KEYCODE_BUTTON_L2, left > 0.5f)
            trigger(KeyEvent.KEYCODE_BUTTON_R2, right > 0.5f)
        }
        return super.dispatchGenericMotionEvent(event)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        DiagnosticLogger.initialize(this)
        DiagnosticLogger.record("app", "session_started", "version" to BuildConfig.VERSION_NAME)
        DefaultAddonInstaller.install(this, BuildConfig.DEFAULT_STREMIO_ADDONS)
        if (Build.VERSION.SDK_INT >= 33) {
            requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 1)
        }
        // Resume unfinished downloads after the app was closed.
        DownloadService.start(this, VideoDownloadService::class.java)
        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = Color(0xFFE50914),
                    background = Color(0xFF090909),
                    surface = Color(0xFF171717)
                )
            ) {
                StreamHubHomeScreen()
            }
        }
    }
}
