package com.streamhub.pocket.sources

import android.net.Uri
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
    val url: String,
    val description: String? = null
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

    suspend fun catalog(manifestUrl: String, type: String, catalogId: String): Result<List<StremioCatalogItem>> = runCatching {
        val json = api.getJson(endpoint(manifestUrl, "catalog", type, catalogId))
        (json.getAsJsonArray("metas") ?: json.getAsJsonObject("result")?.getAsJsonArray("metas"))?.mapNotNull { item ->
            if (!item.isJsonObject) return@mapNotNull null
            val obj = item.asJsonObject
            val id = obj.string("id") ?: return@mapNotNull null
            StremioCatalogItem(
                id = id,
                type = obj.string("type") ?: type,
                name = obj.string("name") ?: id,
                poster = obj.string("poster"),
                releaseInfo = obj.string("releaseInfo")
            )
        }.orEmpty()
    }

    suspend fun streams(manifestUrl: String, type: String, itemId: String): Result<List<StremioPlayableStream>> = runCatching {
        val json = api.getJson(endpoint(manifestUrl, "stream", type, itemId))
        (json.getAsJsonArray("streams") ?: json.getAsJsonObject("result")?.getAsJsonArray("streams"))?.mapNotNull { item ->
            if (!item.isJsonObject) return@mapNotNull null
            val obj = item.asJsonObject
            val streamUrl = obj.string("url") ?: return@mapNotNull null
            val uri = URI(streamUrl)
            if (!uri.scheme.equals("https", true) && !uri.scheme.equals("http", true)) return@mapNotNull null
            if (uri.host.isNullOrBlank() || !uri.userInfo.isNullOrBlank()) return@mapNotNull null
            StremioPlayableStream(
                title = obj.string("title") ?: obj.string("name") ?: "Stream",
                url = streamUrl,
                description = obj.string("description")
            )
        }.orEmpty()
    }

    private fun endpoint(manifestUrl: String, resource: String, type: String, id: String): String {
        val manifest = URI(manifestUrl)
        require(manifest.scheme.equals("https", true) && !manifest.host.isNullOrBlank()) {
            "Add-on manifest must use HTTPS."
        }
        val root = URI(
            manifest.scheme, manifest.userInfo, manifest.host, manifest.port,
            manifest.path.substringBeforeLast('/') + "/", null, null
        )
        return root.resolve(resource + "/" + Uri.encode(type) + "/" + Uri.encode(id) + ".json").toString()
    }

    private fun JsonObject.string(key: String): String? =
        get(key)?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isString }?.asString?.takeIf { it.isNotBlank() }
}
