package com.streamhub.pocket.sources

import com.google.gson.JsonObject
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.GET
import retrofit2.http.Headers
import retrofit2.http.Url
import java.net.URLEncoder
import java.util.Locale

data class ArchiveCandidate(val identifier: String, val title: String, val year: String?, val permitted: Boolean)
data class ArchiveStream(val title: String, val url: String, val quality: String, val headers: Map<String, String>)
data class ArchiveLookupResult(val message: String, val candidates: List<ArchiveCandidate>, val streams: List<ArchiveStream>)

private interface InternetArchiveApi {
    @GET
    @Headers("User-Agent: StreamHubPocket/0.4.4")
    suspend fun getJson(@Url url: String): JsonObject
}

/** Native, constrained implementation of the Retriod_Plugin Internet Archive lookup. */
object InternetArchiveSource {
    private val api: InternetArchiveApi by lazy {
        Retrofit.Builder().baseUrl("https://archive.org/")
            .addConverterFactory(GsonConverterFactory.create()).build()
            .create(InternetArchiveApi::class.java)
    }

    suspend fun find(tmdbId: Int, mediaType: String = "movie"): Result<ArchiveLookupResult> = runCatching {
        require(mediaType == "movie") { "Internet Archive provider supports movies only." }
        require(tmdbId > 0) { "A valid TMDB movie ID is required." }
        val sparql = "SELECT ?label (MIN(YEAR(?d)) AS ?year) WHERE { ?f wdt:P4947 \"$tmdbId\"; wdt:P577 ?d; rdfs:label ?label. FILTER(LANG(?label)=\"en\") } GROUP BY ?label"
        val wdUrl = "https://query.wikidata.org/sparql?format=json&query=" + enc(sparql)
        val wd = api.getJson(wdUrl)
        val binding = wd.getAsJsonObject("results")?.getAsJsonArray("bindings")?.firstOrNull()
            ?.takeIf { it.isJsonObject }?.asJsonObject
        val title = binding?.getAsJsonObject("label")?.get("value")?.asString
            ?: return@runCatching ArchiveLookupResult("No Wikidata title mapping was found for this TMDB ID.", emptyList(), emptyList())
        val year = binding.getAsJsonObject("year")?.get("value")?.asString?.toIntOrNull()
            ?: return@runCatching ArchiveLookupResult("Wikidata did not return a release year.", emptyList(), emptyList())
        val safeTitle = title.replace("\"", " ").replace("\\", " ")
        val query = "title:(\"$safeTitle\") AND mediatype:movies"
        val url = "https://archive.org/advancedsearch.php?q=" + enc(query) +
            "&fl%5B%5D=identifier&fl%5B%5D=title&fl%5B%5D=year&fl%5B%5D=licenseurl&sort%5B%5D=downloads%20desc&rows=30&output=json"
        val docs = api.getJson(url).getAsJsonObject("response")?.getAsJsonArray("docs")
            ?: return@runCatching ArchiveLookupResult("Internet Archive returned no search results.", emptyList(), emptyList())

        fun norm(s: String): String = s.lowercase(Locale.ROOT)
            .replace(Regex("\\b(18|19|20)\\d{2}\\b"), "")
            .replace(Regex("^(the|a|an)\\s+"), "")
            .replace(Regex("[^a-z0-9]"), "")
        val matches = docs.mapNotNull { el ->
            if (!el.isJsonObject) return@mapNotNull null
            val d = el.asJsonObject
            val id = d.str("identifier") ?: return@mapNotNull null
            val name = d.str("title") ?: return@mapNotNull null
            val docYear = d.str("year")
            if (norm(name) != norm(title)) return@mapNotNull null
            if (!docYear.isNullOrBlank() && docYear.toIntOrNull()?.let { kotlin.math.abs(it - year) > 1 } == true) return@mapNotNull null
            // Internet Archive may return licenseurl as either a string or an array.
            // Read both forms so a valid declared licence is not lost during parsing.
            val licence = d.get("licenseurl")?.let { value ->
                when {
                    value.isJsonPrimitive && !value.isJsonNull -> value.asString
                    value.isJsonArray -> value.asJsonArray.joinToString(" ") { item ->
                        item.takeIf { it.isJsonPrimitive && !it.isJsonNull }?.asString.orEmpty()
                    }
                    else -> ""
                }
            }.orEmpty()
            val allowed = year <= 1930 || Regex("publicdomain|creativecommons", RegexOption.IGNORE_CASE).containsMatchIn(licence)
            ArchiveCandidate(id, name, docYear, allowed)
        }.take(4)
        if (matches.isEmpty()) return@runCatching ArchiveLookupResult("Search completed: no exact title/year match was found.", emptyList(), emptyList())
        val eligible = matches.filter { it.permitted }
        if (eligible.isEmpty()) return@runCatching ArchiveLookupResult(
            "Found ${matches.size} matching archive item(s), but none passed the provider's Public Domain/Creative Commons check. No playback link was offered.",
            matches, emptyList()
        )

        val streams = eligible.flatMap { candidate ->
            runCatching {
                val meta = api.getJson("https://archive.org/metadata/" + enc(candidate.identifier))
                meta.getAsJsonArray("files")?.mapNotNull { f ->
                    if (!f.isJsonObject) return@mapNotNull null
                    val file = f.asJsonObject
                    val filename = file.str("name") ?: return@mapNotNull null
                    val size = file.str("size")?.toLongOrNull() ?: return@mapNotNull null
                    if (!filename.matches(Regex("(?i).*\\.(mp4|mkv)$")) || size <= 50000000L || file.str("private") == "true") return@mapNotNull null
                    val path = filename.split('/').joinToString("/") { enc(it).replace("+", "%20") }
                    val height = file.str("height")?.toIntOrNull()
                    ArchiveStream(
                        candidate.title + " · " + String.format(Locale.US, "%.2f GB", size / 1000000000.0),
                        "https://archive.org/download/" + enc(candidate.identifier) + "/" + path,
                        height?.toString()?.plus("p") ?: "SD",
                        mapOf("User-Agent" to "NuvioArchivePlugin/1.0")
                    )
                }.orEmpty()
            }.getOrDefault(emptyList())
        }
        val message = if (streams.isEmpty()) "${eligible.size} item(s) passed the licence check, but none listed a compatible MP4/MKV file larger than 50 MB."
            else "Found ${matches.size} matching item(s); ${streams.size} playable media file(s) passed the provider checks."
        ArchiveLookupResult(message, matches, streams)
    }

    private fun enc(value: String): String = URLEncoder.encode(value, Charsets.UTF_8.name())
    private fun JsonObject.str(key: String): String? =
        get(key)?.takeIf { it.isJsonPrimitive && !it.isJsonNull }?.asString?.takeIf { it.isNotBlank() }
}
