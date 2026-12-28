package com.streamhub.pocket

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
import com.streamhub.pocket.data.remote.TmdbMovieDto
import com.streamhub.pocket.data.repository.TmdbRepository
import com.streamhub.pocket.data.repository.tmdbErrorMessage
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive

/** Kept above the tabs so results survive opening a movie. */
class SearchState {
    var query by mutableStateOf("")
    var results by mutableStateOf<List<TmdbMovieDto>>(emptyList())
    var message by mutableStateOf<String?>(null)
    var searched by mutableStateOf("")
}

@Composable
fun SearchContent(state: SearchState, lastMovieId: Int?, onMovieSelected: (TmdbMovieDto) -> Unit) {
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    // Debounce input; LaunchedEffect cancels the previous request when the query changes.
    LaunchedEffect(state.query) {
        val query = state.query.trim()
        if (query.isEmpty()) {
            state.results = emptyList()
            state.message = null
            state.searched = ""
            return@LaunchedEffect
        }
        if (query == state.searched) return@LaunchedEffect
        delay(400)
        if (BuildConfig.TMDB_READ_ACCESS_TOKEN.isBlank()) {
            state.message = "Add your TMDB token and rebuild the app."
            return@LaunchedEffect
        }
        state.message = "Searching…"
        val response = TmdbRepository().searchMovies(query)
        ensureActive()
        response.onSuccess {
            state.results = it
            state.searched = query
            state.message = if (it.isEmpty()) "No movies found." else null
        }.onFailure {
            state.results = emptyList()
            state.searched = ""
            state.message = tmdbErrorMessage(it)
        }
    }

    OutlinedTextField(
        value = state.query,
        onValueChange = { state.query = it },
        label = { Text("Movie title") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = {
            keyboardController?.hide()
            focusManager.clearFocus()
        }),
        modifier = Modifier.fillMaxWidth()
    )
    state.message?.let { Text(it, Modifier.padding(vertical = 8.dp)) }
    LazyRow(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        items(state.results, key = { it.id }) { movie ->
            MoviePosterCard(movie, movie.id == lastMovieId) { onMovieSelected(movie) }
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
