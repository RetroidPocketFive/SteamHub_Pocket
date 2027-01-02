package com.streamhub.pocket.sources

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.net.URI

/**
 * Seeds the personal add-on list supplied to this build, once per manifest URL.
 * The URLs are defaults only; normal Sources screen controls remain available.
 */
object DefaultAddonInstaller {
    private const val PREFS_NAME = "streamhub_sources"
    private const val SOURCES_KEY = "configured_sources"
    private const val APPLIED_KEY = "applied_build_default_addons"
    private const val KIND_STREMIO = "Stremio add-on"

    fun install(context: Context, configured: String) {
        val urls = configured.lineSequence()
            .map(String::trim)
            .filter(String::isNotEmpty)
            .map(::normalizeManifestUrl)
            .filter(::isValidHttpsUrl)
            .distinctBy { it.lowercase() }
            .toList()
        if (urls.isEmpty()) return

        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val applied = prefs.getStringSet(APPLIED_KEY, emptySet()).orEmpty().toMutableSet()
        val newUrls = urls.filterNot { it in applied }
        if (newUrls.isEmpty()) return

        val type = object : TypeToken<List<StreamSource>>() {}.type
        val current = runCatching {
            Gson().fromJson<List<StreamSource>>(prefs.getString(SOURCES_KEY, null), type)
        }.getOrNull().orEmpty().toMutableList()

        newUrls.forEach { url ->
            if (current.none { it.url.equals(url, ignoreCase = true) }) {
                val host = runCatching { URI(url).host }.getOrNull() ?: "Personal add-on"
                current.add(
                    StreamSource(
                        id = "build-default-" + url.hashCode().toUInt().toString(16),
                        name = host.removePrefix("www."),
                        url = url,
                        kind = KIND_STREMIO,
                        enabled = true
                    )
                )
            }
            applied.add(url)
        }

        prefs.edit()
            .putString(SOURCES_KEY, Gson().toJson(current))
            .putStringSet(APPLIED_KEY, applied)
            .apply()
    }

    private fun normalizeManifestUrl(value: String): String {
        val trimmed = value.trim().trimEnd('/')
        return if (trimmed.endsWith("/manifest.json", ignoreCase = true)) trimmed
        else "$trimmed/manifest.json"
    }

    private fun isValidHttpsUrl(value: String): Boolean = runCatching {
        val uri = URI(value)
        uri.scheme.equals("https", ignoreCase = true) && !uri.host.isNullOrBlank()
    }.getOrDefault(false)
}
