package com.streamhub.pocket

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.streamhub.pocket.data.remote.TmdbMovieDto
import com.streamhub.pocket.data.repository.TmdbRepository
import kotlinx.coroutines.launch

/** Kept above the tabs so results survive opening a movie. */
class SearchState {
    var query by mutableStateOf("")
    var results by mutableStateOf<List<TmdbMovieDto>>(emptyList())
    var message by mutableStateOf<String?>(null)
}

@Composable
fun SearchContent(state: SearchState, lastMovieId: Int?, onMovieSelected: (TmdbMovieDto) -> Unit) {
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    fun search() {
        if (busy || state.query.isBlank()) return
        if (BuildConfig.TMDB_READ_ACCESS_TOKEN.isBlank()) {
            state.message = "Add your TMDB token and rebuild the app."
            return
        }
        busy = true
        state.message = "Searching…"
        scope.launch {
            try {
                TmdbRepository().searchMovies(state.query)
                    .onSuccess {
                        state.results = it
                        state.message = if (it.isEmpty()) "No movies found." else null
                    }
                    .onFailure { state.message = it.message ?: "Search failed." }
            } finally {
                busy = false
            }
        }
    }
    Row {
        OutlinedTextField(
            value = state.query, onValueChange = { state.query = it },
            label = { Text("Movie title") }, singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { search() }),
            modifier = Modifier.weight(1f)
        )
        Button({ search() }, Modifier.padding(start = 10.dp, top = 12.dp).focusOutline()) { Text("Search") }
    }
    state.message?.let { Text(it, Modifier.padding(vertical = 8.dp)) }
    LazyRow(
        Modifier.padding(top = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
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
