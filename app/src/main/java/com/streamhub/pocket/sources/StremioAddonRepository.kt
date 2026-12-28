package com.streamhub.pocket.sources

import com.google.gson.JsonObject
import retrofit2.Retrofit
import retrofit2.http.GET
import retrofit2.http.Url

data class AddonManifest(
    val id: String,
    val name: String,
    val version: String,
    val description: String?,
    val resources: List<String>,
    val types: List<String>,
    val catalogs: List<AddonCatalog>
)

data class AddonCatalog(
    val type: String,
    val id: String,
    val name: String,
    val extra: List<AddonExtra> = emptyList()
)

data class AddonExtra(
    val name: String,
    val isRequired: Boolean = false
)

data class AddonCheckResult(
    val manifest: AddonManifest,
    val catalogCount: Int,
    val supportsCatalog: Boolean,
    val supportsMeta: Boolean,
    val supportsStream: Boolean
)

private interface AddonHttpApi {
    @GET
    suspend fun getJson(@Url url: String): JsonObject
}

/**
 * Read-only Stremio add-on manifest reader.
 * Add-ons are treated as remote JSON APIs; no downloaded code is executed.
 */
object StremioAddonRepository {
    private val api: AddonHttpApi by lazy {
        Retrofit.Builder()
            .baseUrl("https://example.invalid/")
            .addConverterFactory(retrofit2.converter.gson.GsonConverterFactory.create())
            .build()
            .create(AddonHttpApi::class.java)
    }

    suspend fun inspect(sourceUrl: String): Result<AddonCheckResult> = runCatching {
        val manifestUrl = normalizeManifestUrl(sourceUrl)
        val json = api.getJson(manifestUrl)
        val id = json.get("id")?.asString?.takeIf { it.isNotBlank() }
            ?: error("Manifest is missing its add-on ID.")
        val name = json.get("name")?.asString?.takeIf { it.isNotBlank() }
            ?: error("Manifest is missing its name.")
        val version = json.get("version")?.asString ?: "unknown"
        val description = json.get("description")?.asString
        val resources = json.getAsJsonArray("resources")?.mapNotNull { element ->
            when {
                element.isJsonPrimitive -> element.asString
                element.isJsonObject -> element.asJsonObject.get("name")?.asString
                else -> null
            }
        } ?: emptyList()
        val types = json.getAsJsonArray("types")?.mapNotNull { it.asString } ?: emptyList()
        val catalogs = json.getAsJsonArray("catalogs")?.mapNotNull { element ->
            if (!element.isJsonObject) return@mapNotNull null
            val item = element.asJsonObject
            val type = item.get("type")?.asString ?: return@mapNotNull null
            val catalogId = item.get("id")?.asString ?: return@mapNotNull null
            val extras = item.getAsJsonArray("extra")?.mapNotNull { extra ->
                if (!extra.isJsonObject) return@mapNotNull null
                val extraObject = extra.asJsonObject
                val extraName = extraObject.get("name")?.asString ?: return@mapNotNull null
                AddonExtra(extraName, extraObject.get("isRequired")?.asBoolean ?: false)
            } ?: emptyList()
            AddonCatalog(type, catalogId, item.get("name")?.asString ?: catalogId, extras)
        } ?: emptyList()

        require(resources.isNotEmpty()) { "Manifest does not declare any resources." }
        AddonCheckResult(
            manifest = AddonManifest(id, name, version, description, resources, types, catalogs),
            catalogCount = catalogs.size,
            supportsCatalog = resources.contains("catalog"),
            supportsMeta = resources.contains("meta"),
            supportsStream = resources.contains("stream")
        )
    }

    private fun normalizeManifestUrl(value: String): String {
        val trimmed = value.trim().trimEnd('/')
        return if (trimmed.endsWith("/manifest.json", ignoreCase = true)) trimmed
        else "$trimmed/manifest.json"
    }
}
