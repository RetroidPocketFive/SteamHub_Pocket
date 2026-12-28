package com.streamhub.pocket.sources

import com.google.gson.JsonObject
import okhttp3.ResponseBody
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.GET
import retrofit2.http.Url
import java.net.URI

private interface ExtensionManifestApi {
    @GET
    suspend fun getManifest(@Url url: String): JsonObject

    @GET
    suspend fun getProvider(@Url url: String): ResponseBody
}

data class ExtensionManifestInfo(
    val kind: String,
    val id: String,
    val name: String,
    val version: String,
    val description: String,
    val capabilities: List<String>
)

/** Reads and validates extension metadata only. It never evaluates downloaded JavaScript. */
object ExtensionManifestRepository {
    private val api: ExtensionManifestApi by lazy {
        Retrofit.Builder()
            .baseUrl("https://example.invalid/")
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(ExtensionManifestApi::class.java)
    }

    suspend fun inspect(inputUrl: String, kind: String): Result<ExtensionManifestInfo> = runCatching {
        val manifestUrl = normalizeManifestUrl(inputUrl)
        val json = api.getManifest(manifestUrl)
        when (kind) {
            KIND_STREMIO -> inspectStremio(json)
            KIND_PLUGIN -> inspectPlugin(json, manifestUrl)
            else -> error("Choose a supported extension type.")
        }
    }

    private fun inspectStremio(json: JsonObject): ExtensionManifestInfo {
        val id = json.string("id") ?: error("Stremio manifest is missing its add-on ID.")
        val name = json.string("name") ?: error("Stremio manifest is missing its name.")
        val resources = json.getAsJsonArray("resources")?.mapNotNull { item ->
            when {
                item.isJsonPrimitive -> item.asString
                item.isJsonObject -> item.asJsonObject.string("name")
                else -> null
            }
        } ?: emptyList()
        require(resources.isNotEmpty()) { "Stremio manifest does not declare resources." }
        val types = json.getAsJsonArray("types")?.mapNotNull { runCatching { it.asString }.getOrNull() }.orEmpty()
        val catalogs = json.getAsJsonArray("catalogs")?.size() ?: 0
        val capabilities = buildList {
            addAll(resources.distinct().map { "Resource: $it" })
            if (types.isNotEmpty()) add("Types: \${types.joinToString()}")
            add("Catalogs: $catalogs")
        }
        return ExtensionManifestInfo(
            kind = KIND_STREMIO,
            id = id,
            name = name,
            version = json.string("version") ?: "unknown",
            description = json.string("description").orEmpty(),
            capabilities = capabilities
        )
    }

    private suspend fun inspectPlugin(json: JsonObject, manifestUrl: String): ExtensionManifestInfo {
        val name = json.string("name") ?: error("Plugin manifest is missing its name.")
        val scrapers = json.getAsJsonArray("scrapers")
            ?: error("Plugin manifest must declare a scrapers array.")
        require(scrapers.size() > 0) { "Plugin manifest does not declare any scrapers." }
        val details = scrapers.mapNotNull { element ->
            if (!element.isJsonObject) return@mapNotNull null
            val scraper = element.asJsonObject
            val id = scraper.string("id") ?: return@mapNotNull null
            val scraperName = scraper.string("name") ?: id
            val filename = scraper.string("filename") ?: error("Plugin scraper '$id' is missing its provider filename.")
            require(isSafeRelativeProviderPath(filename)) { "Plugin provider path is invalid: $filename" }
            val providerUri = URI(manifestUrl).resolve(filename)
            require(providerUri.scheme.equals("https", true) && providerUri.authority == URI(manifestUrl).authority) {
                "Plugin provider must be hosted on the same HTTPS origin as its manifest."
            }
            val providerBody = api.getProvider(providerUri.toString())
            val providerLength = providerBody.contentLength()
            require(providerLength <= 512 * 1024L) { "Plugin provider file is larger than 512 KB." }
            val providerSource = providerBody.use { it.string() }
            require(providerSource.toByteArray(Charsets.UTF_8).size <= 512 * 1024) {
                "Plugin provider file is larger than 512 KB."
            }
            require(providerSource.isNotBlank() && !providerSource.trimStart().startsWith("<")) {
                "Plugin provider file is empty or is not JavaScript source."
            }
            val supported = scraper.getAsJsonArray("supportedTypes")
                ?.mapNotNull { runCatching { it.asString }.getOrNull() }.orEmpty()
            "$scraperName ($id) · \${supported.joinToString().ifBlank { "unspecified types" }} · provider verified"
        }
        require(details.isNotEmpty()) { "Plugin manifest contains no valid scraper entries." }
        return ExtensionManifestInfo(
            kind = KIND_PLUGIN,
            id = json.string("id") ?: name,
            name = name,
            version = json.string("version") ?: "unknown",
            description = "\${json.string("description").orEmpty()} \${json.string("author")?.let { "By $it" }.orEmpty()}".trim(),
            capabilities = details
        )
    }

    private fun normalizeManifestUrl(value: String): String {
        val trimmed = value.trim()
        val uri = URI(trimmed)
        require(uri.scheme.equals("https", ignoreCase = true) && !uri.host.isNullOrBlank()) {
            "Enter a valid HTTPS manifest URL."
        }
        return if (trimmed.endsWith("/manifest.json", ignoreCase = true)) trimmed
        else "\${trimmed.trimEnd('/')}/manifest.json"
    }

    private fun isSafeRelativeProviderPath(path: String): Boolean {
        if (path.isBlank() || path.startsWith("/") || path.contains('\\')) return false
        if (path.contains("://") || path.startsWith("//") || path.contains('?') || path.contains('#')) return false
        val decoded = runCatching {
            java.net.URLDecoder.decode(path.replace("+", "%2B"), Charsets.UTF_8.name())
        }.getOrNull() ?: return false
        return decoded.split('/').none { it == ".." || it.isBlank() }
    }

    private fun JsonObject.string(key: String): String? =
        get(key)?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isString }?.asString?.takeIf { it.isNotBlank() }

    const val KIND_STREMIO = "Stremio add-on"
    const val KIND_PLUGIN = "StreamHub plugin"
}
