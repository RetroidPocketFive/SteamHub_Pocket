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
    onPlay: (String, Map<String, String>) -> Unit = { _, _ -> }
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
            state.addonMessage = "No enabled Stremio add-ons configured in Sources & Add-ons."
        } else {
            state.addonMessage = "Searching ${sources.size} enabled add-on(s)…"
            val hits = mutableListOf<StremioSearchHit>()
            var searchableCatalogs = 0
            var failedAddons = 0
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
                    val found = StremioAddonRuntime.searchCatalog(
                        manifestUrl, catalog.type, catalog.id, searchExtra.name, query
                    ).getOrNull().orEmpty()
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
            var streamMessage by remember(hit.manifestUrl, hit.item.id) { mutableStateOf("") }
            var loadingStreams by remember(hit.manifestUrl, hit.item.id) { mutableStateOf(false) }
            var streams by remember(hit.manifestUrl, hit.item.id) {
                mutableStateOf<List<com.streamhub.pocket.sources.StremioPlayableStream>>(emptyList())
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
                    modifier = Modifier.padding(top = 4.dp),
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
                                        "No direct HTTP(S) streams returned by ${hit.addonName}."
                                    } else {
                                        "${found.size} direct playable stream(s) returned."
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
                    Button(
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                        onClick = { onPlay(stream.url, emptyMap()) }
                    ) {
                        Text("▶ Play · ${stream.title}", maxLines = 1)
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
