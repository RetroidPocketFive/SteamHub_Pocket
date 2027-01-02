package com.streamhub.pocket

import android.content.Context
import android.net.Uri
import android.os.Build
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/** Local, opt-in diagnostics. URL query strings/fragments and common credentials are removed. */
object DiagnosticLogger {
    private const val PREFS = "streamhub_diagnostics"
    private const val ENABLED = "enabled"
    private const val MAX_BYTES = 1024L * 1024L
    private val io = Executors.newSingleThreadExecutor()
    private val sessionId = UUID.randomUUID().toString().take(8)
    @Volatile private var appContext: Context? = null

    fun initialize(context: Context) { appContext = context.applicationContext }

    fun isEnabled(context: Context): Boolean =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(ENABLED, false)

    fun setEnabled(context: Context, enabled: Boolean) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putBoolean(ENABLED, enabled).apply()
        if (enabled) {
            record("app", "diagnostics_enabled")
            record("device", "environment",
                "manufacturer" to Build.MANUFACTURER,
                "model" to Build.MODEL,
                "android" to Build.VERSION.RELEASE,
                "sdk" to Build.VERSION.SDK_INT,
                "app_version" to BuildConfig.VERSION_NAME,
                "webview_package" to runCatching {
                    android.webkit.WebView.getCurrentWebViewPackage()?.versionName
                }.getOrNull()
            )
        }
    }

    fun record(category: String, event: String, vararg fields: Pair<String, Any?>) {
        val context = appContext ?: return
        if (!isEnabled(context)) return
        val safeFields = fields.joinToString(" ") { (key, value) ->
            String.format(Locale.US, "%s=[%s]", key, sanitise(value?.toString().orEmpty()))
        }
        val stamp = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSSZ", Locale.US).format(Date())
        val line = String.format(Locale.US, "%s session=%s category=%s event=%s %s\n",
            stamp, sessionId, sanitise(category), sanitise(event), safeFields)
        io.execute {
            runCatching {
                val file = logFile(context)
                file.parentFile?.mkdirs()
                if (file.exists() && file.length() >= MAX_BYTES) {
                    val previous = File(file.parentFile, "streamhub-diagnostics.1.log")
                    previous.delete()
                    file.renameTo(previous)
                }
                file.appendText(line, Charsets.UTF_8)
            }
        }
    }

    fun readRecent(context: Context, maxChars: Int = 12000): String {
        flush()
        return listOf(
            File(context.filesDir, "diagnostics/streamhub-diagnostics.1.log"),
            logFile(context)
        ).filter { it.exists() }.joinToString("\n") { it.readText(Charsets.UTF_8) }
            .takeLast(maxChars).ifBlank { "No diagnostic events have been recorded yet." }
    }

    fun clear(context: Context) {
        flush()
        File(context.filesDir, "diagnostics/streamhub-diagnostics.log").delete()
        File(context.filesDir, "diagnostics/streamhub-diagnostics.1.log").delete()
    }

    fun export(context: Context, destination: Uri) {
        flush()
        context.contentResolver.openOutputStream(destination, "wt")?.buffered()?.use { output ->
            listOf(
                File(context.filesDir, "diagnostics/streamhub-diagnostics.1.log"),
                logFile(context)
            ).filter { it.exists() }.forEach { file ->
                file.inputStream().buffered().use { it.copyTo(output) }
                output.write("\n".toByteArray(Charsets.UTF_8))
            }
        } ?: error("Unable to open the selected export destination")
    }

    private fun flush() { runCatching { io.submit {}.get(5, TimeUnit.SECONDS) } }
    private fun logFile(context: Context) = File(context.filesDir, "diagnostics/streamhub-diagnostics.log")

    private fun sanitise(input: String): String {
        // Keep only the site name: add-on links can carry personal keys in their path.
        var value = input.replace(Regex("(?i)(https?://)(?:[^/\\s@]*@)?([^/\\s?#]+)\\S*"), "$1$2/…")
        value = value.replace(
            Regex("(?i)(authorization|cookie|set-cookie|token|password|api[_-]?key)(?:=|:)?\\s*[^\\s,;]*"),
            "\$1=[redacted]"
        )
        return value.replace(Regex("[\\r\\n\\t]+"), " ").take(500).replace("\"", "'")
    }
}
