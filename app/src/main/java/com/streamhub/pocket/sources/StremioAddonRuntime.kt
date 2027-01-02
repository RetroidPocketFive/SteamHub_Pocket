package com.streamhub.pocket.sources

import android.net.Uri
import com.streamhub.pocket.DiagnosticLogger
import com.google.gson.JsonObject
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.GET
import retrofit2.http.Url
import java.net.URI

data class StremioCatalogItem(
    val id: String,
    val type: String,
    val name: String,
    val poster: String? = null,
    val releaseInfo: String? = null
)

data class StremioPlayableStream(
    val title: String,
    val url: String? = null,
    val externalUrl: String? = null,
    val description: String? = null,
    val headers: Map<String, String> = emptyMap()
)

private interface StremioRuntimeApi {
    @GET
    suspend fun getJson(@Url url: String): JsonObject
}

/** Stremio JSON API support. Remote JavaScript is never executed. */
object StremioAddonRuntime {
    private val api: StremioRuntimeApi by lazy {
        Retrofit.Builder()
            .baseUrl("https://example.invalid/")
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(StremioRuntimeApi::class.java)
    }

    suspend fun catalog(manifestUrl: String, type: String, catalogId: String): Result<List<StremioCatalogItem>> {
        DiagnosticLogger.record("addon", "catalog_requested", "manifest" to manifestUrl, "type" to type, "catalog" to catalogId)
        val result = runCatching {
            parseCatalog(api.getJson(endpoint(manifestUrl, "catalog", type, catalogId)), type)
        }
        result.onSuccess { DiagnosticLogger.record("addon", "catalog_result", "count" to it.size) }
            .onFailure { DiagnosticLogger.record("addon", "catalog_error", "type" to it.javaClass.simpleName, "message" to it.message) }
        return result
    }

    /** Searches only catalogs whose manifest declares the requested extra field. */
    suspend fun searchCatalog(
        manifestUrl: String,
        type: String,
        catalogId: String,
        extraName: String,
        query: String
    ): Result<List<StremioCatalogItem>> {
        DiagnosticLogger.record("addon", "search_requested", "manifest" to manifestUrl, "type" to type,
            "catalog" to catalogId, "query_length" to query.length)
        val result = runCatching {
            require(extraName.isNotBlank()) { "Search parameter is missing." }
            require(query.isNotBlank()) { "Enter a title to search." }
            val url = endpoint(manifestUrl, "catalog", type, catalogId, extraName, query)
            parseCatalog(api.getJson(url), type)
        }
        result.onSuccess { DiagnosticLogger.record("addon", "search_result", "count" to it.size) }
            .onFailure { DiagnosticLogger.record("addon", "search_error", "type" to it.javaClass.simpleName, "message" to it.message) }
        return result
    }

    suspend fun streams(manifestUrl: String, type: String, itemId: String): Result<List<StremioPlayableStream>> {
        DiagnosticLogger.record("addon", "streams_requested", "manifest" to manifestUrl, "type" to type, "item_id" to itemId)
        val result = runCatching {
            val json = api.getJson(endpoint(manifestUrl, "stream", type, itemId))
            (json.getAsJsonArray("streams") ?: json.getAsJsonObject("result")?.getAsJsonArray("streams"))?.mapNotNull { item ->
            if (!item.isJsonObject) return@mapNotNull null
            val obj = item.asJsonObject
            val streamUrl = obj.string("url")?.takeIf(::isSafeWebUrl)
            val externalUrl = obj.string("externalUrl")?.takeIf(::isSafeWebUrl)
            if (streamUrl == null && externalUrl == null) return@mapNotNull null
            // Stremio proxyHeaders.request carries provider-required request headers.
            // Preserve only simple string values; the player scopes cookies to the source host.
            val headers = obj.getAsJsonObject("behaviorHints")
                ?.getAsJsonObject("proxyHeaders")
                ?.getAsJsonObject("request")
                ?.entrySet()
                ?.mapNotNull { (name, value) ->
                    if (value.isJsonPrimitive && value.asJsonPrimitive.isString) name to value.asString else null
                }?.toMap().orEmpty()
            StremioPlayableStream(
                title = obj.string("title") ?: obj.string("name") ?: "Stream",
                url = streamUrl,
                externalUrl = externalUrl,
                description = obj.string("description"),
                headers = headers
            )
            }.orEmpty()
        }
        result.onSuccess { DiagnosticLogger.record("addon", "streams_result", "count" to it.size) }
            .onFailure { DiagnosticLogger.record("addon", "streams_error", "type" to it.javaClass.simpleName, "message" to it.message) }
        return result
    }

    private fun parseCatalog(json: JsonObject, fallbackType: String): List<StremioCatalogItem> =
        (json.getAsJsonArray("metas") ?: json.getAsJsonObject("result")?.getAsJsonArray("metas"))?.mapNotNull { item ->
            if (!item.isJsonObject) return@mapNotNull null
            val obj = item.asJsonObject
            val id = obj.string("id") ?: return@mapNotNull null
            StremioCatalogItem(
                id = id,
                type = obj.string("type") ?: fallbackType,
                name = obj.string("name") ?: id,
                poster = obj.string("poster"),
                releaseInfo = obj.string("releaseInfo")
            )
        }.orEmpty()

    private fun endpoint(
        manifestUrl: String,
        resource: String,
        type: String,
        id: String,
        extraName: String? = null,
        extraValue: String? = null
    ): String {
        val manifest = URI(manifestUrl)
        require(manifest.scheme.equals("https", true) && !manifest.host.isNullOrBlank()) {
            "Add-on manifest must use HTTPS."
        }
        val root = URI(
            manifest.scheme, manifest.userInfo, manifest.host, manifest.port,
            manifest.path.substringBeforeLast('/') + "/", null, null
        )
        val extraPath = if (extraName != null && extraValue != null) {
            "/${Uri.encode(extraName)}=${Uri.encode(extraValue)}"
        } else ""
        return root.resolve(
            resource + "/" + Uri.encode(type) + "/" + Uri.encode(id) + extraPath + ".json"
        ).toString()
    }

    private fun isSafeWebUrl(value: String): Boolean {
        val uri = runCatching { URI(value) }.getOrNull() ?: return false
        return (uri.scheme.equals("https", true) || uri.scheme.equals("http", true)) &&
            !uri.host.isNullOrBlank() && uri.userInfo.isNullOrBlank()
    }

    private fun JsonObject.string(key: String): String? =
        get(key)?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isString }?.asString?.takeIf { it.isNotBlank() }
}
