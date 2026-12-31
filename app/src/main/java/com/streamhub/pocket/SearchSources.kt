package com.streamhub.pocket

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.streamhub.pocket.data.remote.TmdbMovieDto
import com.streamhub.pocket.data.repository.TmdbRepository
import com.streamhub.pocket.data.repository.tmdbErrorMessage
import com.streamhub.pocket.sources.StremioAddonRuntime
import com.streamhub.pocket.sources.StremioCatalogItem
import com.streamhub.pocket.sources.StremioAddonRepository
import com.streamhub.pocket.sources.configuredStremioSources
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch

data class StremioSearchHit(
    val addonName: String,
    val manifestUrl: String,
    val item: StremioCatalogItem
)

/** Kept above the tabs so results survive opening a movie. */
class SearchState {
    var query by mutableStateOf("")
    var results by mutableStateOf<List<TmdbMovieDto>>(emptyList())
    var addonResults by mutableStateOf<List<StremioSearchHit>>(emptyList())
    var message by mutableStateOf<String?>(null)
    var addonMessage by mutableStateOf<String?>(null)
    var searched by mutableStateOf("")
}

@Composable
fun SearchContent(
    state: SearchState,
    lastMovieId: Int?,
    onMovieSelected: (TmdbMovieDto) -> Unit,
    onPlay: (String, Map<String, String>) -> Unit = { _, _ -> },
    onOpenExternal: (String) -> Unit = {},
    onTitle: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val scope = rememberCoroutineScope()

    // Query changes search TMDB and every enabled Stremio add-on configured in Sources.
    LaunchedEffect(state.query) {
        val query = state.query.trim()
        if (query.isEmpty()) {
            state.results = emptyList()
            state.addonResults = emptyList()
            state.message = null
            state.addonMessage = null
            state.searched = ""
            return@LaunchedEffect
        }
        if (query == state.searched) return@LaunchedEffect
        delay(400)
        state.results = emptyList()
        state.addonResults = emptyList()

        if (BuildConfig.TMDB_READ_ACCESS_TOKEN.isBlank()) {
            state.message = "TMDB is not configured; searching connected add-ons."
        } else {
            state.message = "Searching TMDB…"
            val response = TmdbRepository().searchMovies(query)
            ensureActive()
            response.onSuccess {
                state.results = it
                state.message = if (it.isEmpty()) "TMDB: no movie results." else "TMDB: ${it.size} results."
            }.onFailure {
                state.message = "TMDB: ${tmdbErrorMessage(it)}"
            }
        }

        val sources = configuredStremioSources(context)
        if (sources.isEmpty()) {
            state.addonMessage = "No enabled Stremio add-ons configured in Sources."
        } else {
            state.addonMessage = "Searching ${sources.size} enabled add-on(s)…"
            val hits = mutableListOf<StremioSearchHit>()
            var searchableCatalogs = 0
            var failedAddons = 0
            var failedCatalogues = 0
            var lastCatalogueError: String? = null
            for (source in sources) {
                ensureActive()
                val manifestUrl = if (source.url.endsWith("/manifest.json", true)) {
                    source.url
                } else {
                    "${source.url.trimEnd('/')}/manifest.json"
                }
                val checked = StremioAddonRepository.inspect(manifestUrl).getOrNull()
                if (checked == null) {
                    failedAddons++
                    continue
                }
                val searchCatalogs = checked.manifest.catalogs.filter { catalog ->
                    catalog.extra.any { it.name.equals("search", true) }
                }
                for (catalog in searchCatalogs) {
                    searchableCatalogs++
                    val searchExtra = catalog.extra.first { it.name.equals("search", true) }
                    val searchResult = StremioAddonRuntime.searchCatalog(
                        manifestUrl, catalog.type, catalog.id, searchExtra.name, query
                    )
                    val found = searchResult.getOrElse {
                        failedCatalogues++
                        lastCatalogueError = it.message ?: "catalogue request failed"
                        emptyList()
                    }
                    found.forEach { item ->
                        if (hits.none { it.manifestUrl == manifestUrl && it.item.type == item.type && it.item.id == item.id }) {
                            hits.add(StremioSearchHit(checked.manifest.name, manifestUrl, item))
                        }
                    }
                }
            }
            ensureActive()
            state.addonResults = hits
            state.addonMessage = when {
                searchableCatalogs == 0 && failedAddons > 0 ->
                    "No searchable catalogues found; $failedAddons add-on(s) could not be checked."
                searchableCatalogs == 0 ->
                    "Connected add-ons do not declare a title-search catalogue."
                hits.isEmpty() && failedCatalogues > 0 ->
                    "Search is declared, but $failedCatalogues catalogue request(s) failed" +
                        (lastCatalogueError?.let { ": $it" } ?: ".") +
                        if (failedAddons > 0) " $failedAddons add-on check(s) also failed." else ""
                hits.isEmpty() ->
                    "Searched $searchableCatalogs catalogue(s); no add-on matches returned" +
                        if (failedAddons > 0) " ($failedAddons add-on check(s) failed)." else "."
                else ->
                    "Found ${hits.size} add-on result(s) across $searchableCatalogs searchable catalogue(s)." +
                        if (failedAddons > 0) " $failedAddons add-on(s) could not be checked." else ""
            }
        }
        state.searched = query
    }

    OutlinedTextField(
        value = state.query,
        onValueChange = { state.query = it; state.searched = "" },
        label = { Text("Movie or series title") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = {
            keyboardController?.hide()
            focusManager.clearFocus()
        }),
        modifier = Modifier.fillMaxWidth()
    )

    state.message?.let { Text(it, Modifier.padding(vertical = 8.dp), color = Color.LightGray) }
    LazyRow(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        items(state.results, key = { it.id }) { movie ->
            MoviePosterCard(movie, movie.id == lastMovieId) { onMovieSelected(movie) }
        }
    }

    if (state.query.isNotBlank()) {
        Spacer(Modifier.height(14.dp))
        Text("CONNECTED ADD-ON RESULTS", color = Color.White, style = MaterialTheme.typography.titleSmall)
        state.addonMessage?.let { Text(it, Modifier.padding(vertical = 6.dp), color = Color(0xFFFFB74D), style = MaterialTheme.typography.bodySmall) }
        state.addonResults.forEach { hit ->
            val key = "hit:${hit.manifestUrl}:${hit.item.type}:${hit.item.id}"
            var streamMessage by remember(key) { LookupCache.state("$key:message", "") }
            var loadingStreams by remember(key) { mutableStateOf(false) }
            var streams by remember(key) {
                LookupCache.state("$key:streams", emptyList<com.streamhub.pocket.sources.StremioPlayableStream>())
            }
            Column(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
                Text(hit.item.name, color = Color.White, style = MaterialTheme.typography.bodyLarge)
                Text(
                    "${hit.addonName} · ${hit.item.type}" +
                        (hit.item.releaseInfo?.let { " · $it" } ?: ""),
                    color = Color.LightGray,
                    style = MaterialTheme.typography.bodySmall
                )
                Button(
                    modifier = Modifier.padding(top = 4.dp).focusOutline(),
                    enabled = !loadingStreams,
                    onClick = {
                        loadingStreams = true
                        streams = emptyList()
                        streamMessage = "Requesting streams from ${hit.addonName}…"
                        scope.launch {
                            StremioAddonRuntime.streams(hit.manifestUrl, hit.item.type, hit.item.id).fold(
                                onSuccess = { found ->
                                    streams = found
                                    streamMessage = if (found.isEmpty()) {
                                        "No usable stream or provider-page links returned by ${hit.addonName}."
                                    } else {
                                        "${found.size} stream option(s) returned."
                                    }
                                },
                                onFailure = { error ->
                                    streamMessage = "Stream request failed: ${error.message ?: "provider error"}"
                                }
                            )
                            loadingStreams = false
                        }
                    }
                ) { Text(if (loadingStreams) "Checking streams…" else "Find streams") }
                if (streamMessage.isNotBlank()) {
                    Text(streamMessage, color = Color(0xFFFFB74D), style = MaterialTheme.typography.bodySmall)
                }
                streams.forEach { stream ->
                    if (stream.url != null) {
                        Button(
                            modifier = Modifier.fillMaxWidth().padding(top = 4.dp).focusOutline(),
                            onClick = { onTitle(hit.item.name); onPlay(stream.url, stream.headers) }
                        ) {
                            Text("▶ Play · ${stream.title}", maxLines = 1)
                        }
                    }
                    stream.externalUrl?.let { pageUrl ->
                        OutlinedButton(
                            modifier = Modifier.fillMaxWidth().padding(top = 4.dp).focusOutline(),
                            onClick = { onOpenExternal(pageUrl) }
                        ) {
                            Text("Open provider · ${stream.title}", maxLines = 1)
                        }
                    }
                    stream.description?.let {
                        Text(it, color = Color.LightGray, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            Divider(color = Color(0xFF333333))
        }
    }
}


/**
 * Queries every enabled stream-capable add-on with the movie's IMDb ID.
 * This works even when an add-on has no searchable catalogue.
 */
@Composable
fun ConnectedAddonPlaybackPanel(
    movieId: Int,
    title: String,
    onPlay: (String, Map<String, String>) -> Unit,
    onOpenExternal: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var checking by remember(movieId) { mutableStateOf(false) }
    var message by remember(movieId) {
        LookupCache.state("addon:$movieId:message", "Connected add-ons have not been checked for this title.")
    }
    var streams by remember(movieId) {
        LookupCache.state("addon:$movieId:streams", emptyList<Pair<String, com.streamhub.pocket.sources.StremioPlayableStream>>())
    }

    Column(Modifier.fillMaxWidth().padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
        Text("CONNECTED ADD-ONS", color = Color.White, style = MaterialTheme.typography.titleSmall)
        Text(
            "Check enabled add-ons for this title. Add-ons do not need their own search catalogue, but must accept the title's IMDb ID.",
            color = Color.LightGray,
            style = MaterialTheme.typography.bodySmall
        )
        Button(
            modifier = Modifier.focusOutline(),
            enabled = !checking,
            onClick = {
                checking = true
                streams = emptyList()
                message = "Getting the IMDb title ID and checking connected add-ons…"
                scope.launch {
                    val imdbResult = TmdbRepository().movieImdbId(movieId)
                    val imdbId = imdbResult.getOrNull()
                    if (imdbId.isNullOrBlank()) {
                        message = imdbResult.exceptionOrNull()?.let {
                            "Could not retrieve the IMDb ID: ${it.message ?: "TMDB error"}"
                        } ?: "TMDB does not provide an IMDb ID for this title."
                        checking = false
                        return@launch
                    }

                    val sources = configuredStremioSources(context)
                    if (sources.isEmpty()) {
                        message = "No enabled add-on manifests are configured in Sources."
                        checking = false
                        return@launch
                    }

                    var compatible = 0
                    var failed = 0
                    val found = mutableListOf<Pair<String, com.streamhub.pocket.sources.StremioPlayableStream>>()
                    for (source in sources) {
                        val manifestUrl = if (source.url.endsWith("/manifest.json", true)) source.url
                            else "${source.url.trimEnd('/')}/manifest.json"
                        val manifest = StremioAddonRepository.inspect(manifestUrl).getOrNull()
                        if (manifest == null || !manifest.supportsStream ||
                            !manifest.manifest.types.any { it.equals("movie", true) }) {
                            failed++
                            continue
                        }
                        compatible++
                        StremioAddonRuntime.streams(manifestUrl, "movie", imdbId).fold(
                            onSuccess = { result -> result.forEach { found.add(manifest.manifest.name to it) } },
                            onFailure = { failed++ }
                        )
                    }
                    streams = found
                    message = when {
                        compatible == 0 -> "None of the enabled add-ons declares movie stream support."
                        found.isEmpty() -> "Checked $compatible compatible add-on(s); no stream options were returned." +
                            if (failed > 0) " $failed could not be checked." else ""
                        else -> "Found ${found.size} stream option(s) from ${found.map { it.first }.distinct().size} add-on(s)." +
                            if (failed > 0) " $failed add-on(s) could not be checked." else ""
                    }
                    checking = false
                }
            }
        ) { Text(if (checking) "Checking add-ons…" else "Find streams from all add-ons") }

        Text(message, color = if (streams.isNotEmpty()) Color(0xFF81C784) else Color(0xFFFFB74D), style = MaterialTheme.typography.bodySmall)
        streams.forEach { (addonName, stream) ->
            Column(Modifier.fillMaxWidth()) {
                Text(addonName + " · " + stream.title, color = Color.White, style = MaterialTheme.typography.bodyMedium)
                stream.description?.takeIf { it.isNotBlank() }?.let {
                    Text(it, color = Color.LightGray, style = MaterialTheme.typography.bodySmall)
                }
                if (stream.url != null) {
                    Button(onClick = { onPlay(stream.url, stream.headers) }, modifier = Modifier.focusOutline()) {
                        Text("▶ Play")
                    }
                }
                stream.externalUrl?.let { pageUrl ->
                    OutlinedButton(onClick = { onOpenExternal(pageUrl) }, modifier = Modifier.focusOutline()) {
                        Text("Open provider page")
                    }
                }
            }
        }
    }
}

@Composable
fun SourcesContent(onBrowse: (String) -> Unit) {
    var address by remember { mutableStateOf("") }
    var message by remember { mutableStateOf<String?>(null) }
    Column {
        OutlinedTextField(
            value = address, onValueChange = { address = it },
            label = { Text("Website address") }, singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button({
                val text = address.trim()
                val url = if ("://" in text) text else "https://$text"
                if (text.isNotEmpty() && url.startsWith("https://")) onBrowse(url)
                else message = "Enter an HTTPS website address."
            }, Modifier.focusOutline()) { Text("Open") }
            OutlinedButton({ onBrowse("https://archive.org") }, Modifier.focusOutline()) {
                Text("Internet Archive")
            }
        }
        message?.let { Text(it) }
    }
}
