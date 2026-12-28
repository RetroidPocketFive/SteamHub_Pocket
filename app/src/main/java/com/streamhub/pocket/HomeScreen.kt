package com.streamhub.pocket

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.activity.compose.BackHandler
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.streamhub.pocket.data.remote.TmdbMovieDto
import com.streamhub.pocket.data.repository.TmdbRepository
import kotlinx.coroutines.delay

private val AccentRed = Color(0xFFE50914)
private val Panel = Color(0xFF1B1B1B)
private val MutedText = Color(0xFFB8B8B8)

@Composable
fun StreamHubHomeScreen() {
    var selectedTab by remember { mutableStateOf("Home") }
    var selectedMovie by remember { mutableStateOf<TmdbMovieDto?>(null) }
    val homeTabFocusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        homeTabFocusRequester.requestFocus()
    }
    BackHandler(enabled = selectedMovie != null) {
        selectedMovie = null
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 28.dp, vertical = 20.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = "STREAMHUB",
                        color = Color.White,
                        fontSize = 25.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 1.5.sp
                    )
                    Text(
                        text = "POCKET",
                        color = AccentRed,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 4.sp
                    )
                }
                Text(
                    text = "RETROID POCKET EDITION",
                    color = MutedText,
                    fontSize = 10.sp,
                    letterSpacing = 1.sp
                )
            }

            Spacer(Modifier.height(18.dp))

            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                listOf("Home", "Search", "Sources", "Settings").forEach { tab ->
                    Button(
                        modifier = if (tab == "Home") Modifier.focusRequester(homeTabFocusRequester) else Modifier,
                        onClick = { selectedTab = tab },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (selectedTab == tab) AccentRed else Panel,
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(tab, fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            Spacer(Modifier.height(22.dp))

            if (selectedMovie != null) {
                MovieDetailsContent(movie = selectedMovie!!, onBack = { selectedMovie = null })
            } else when (selectedTab) {
                "Home" -> HomeContent(onMovieSelected = { selectedMovie = it })
                "Search" -> SearchContent(onMovieSelected = { selectedMovie = it })
                "Sources" -> PlaceholderContent(
                    title = "Your sources",
                    description = "Add supported plugin repositories and media sources here."
                )
                "Settings" -> SettingsContent()
            }

            Spacer(Modifier.weight(1f))
            Text(
                text = "STREAMHUB POCKET  •  DEVELOPMENT BUILD 0.1.0",
                color = Color(0xFF777777),
                fontSize = 10.sp
            )
        }
    }
}

@Composable
private fun HomeContent(onMovieSelected: (TmdbMovieDto) -> Unit) {
    var movies by remember { mutableStateOf<List<TmdbMovieDto>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        if (BuildConfig.TMDB_READ_ACCESS_TOKEN.isBlank()) {
            isLoading = false
            errorMessage = "Add TMDB_READ_ACCESS_TOKEN to local.properties, then rebuild the app."
        } else {
            val result = TmdbRepository().popularMovies()
            result.onSuccess {
                movies = it
                errorMessage = if (it.isEmpty()) "TMDB returned no popular movies." else null
            }.onFailure {
                errorMessage = it.message ?: "Unable to load movies. Check your connection and TMDB token."
            }
            isLoading = false
        }
    }

    Column {
        Card(
            modifier = Modifier.fillMaxWidth().height(150.dp),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF292020))
        ) {
            Column(
                modifier = Modifier.fillMaxSize().padding(22.dp),
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = "YOUR ENTERTAINMENT,",
                    color = Color.White,
                    fontSize = 25.sp,
                    fontWeight = FontWeight.Black
                )
                Text(
                    text = "ALL IN ONE PLACE.",
                    color = AccentRed,
                    fontSize = 25.sp,
                    fontWeight = FontWeight.Black
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Discover movies and series from your connected sources.",
                    color = MutedText,
                    fontSize = 13.sp
                )
            }
        }

        Spacer(Modifier.height(18.dp))
        Text(
            text = "POPULAR MOVIES",
            color = Color.White,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.sp
        )
        Spacer(Modifier.height(10.dp))

        when {
            isLoading -> Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                CircularProgressIndicator(color = AccentRed, modifier = Modifier.width(22.dp).height(22.dp), strokeWidth = 2.dp)
                Text("Loading movies from TMDB…", color = MutedText, fontSize = 13.sp)
            }
            errorMessage != null -> Text(
                text = errorMessage ?: "",
                color = MutedText,
                fontSize = 13.sp
            )
            else -> LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(movies, key = { it.id }) { movie ->
                    MoviePosterCard(movie, onClick = { onMovieSelected(movie) })
                }
            }
        }
    }
}

@Composable
private fun MoviePosterCard(movie: TmdbMovieDto, onClick: () -> Unit) {
    var isFocused by remember { mutableStateOf(false) }
    Card(
        modifier = Modifier
            .width(128.dp)
            .height(190.dp)
            .onFocusChanged { isFocused = it.isFocused }
            .clickable(onClick = onClick)
            .border(
                width = if (isFocused) 2.dp else 0.dp,
                color = if (isFocused) AccentRed else Color.Transparent,
                shape = RoundedCornerShape(12.dp)
            )
            .focusable(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = Panel)
    ) {
        Column {
            AsyncImage(
                model = movie.posterUrl(),
                contentDescription = movie.title ?: "Movie poster",
                modifier = Modifier.fillMaxWidth().height(145.dp).background(Panel),
                contentScale = ContentScale.Crop
            )
            Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
                Text(
                    text = movie.title ?: "Untitled",
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
                Text(
                    text = listOfNotNull(
                        movie.releaseDate?.take(4),
                        movie.voteAverage?.let { "★ ${String.format(java.util.Locale.US, "%.1f", it)}" }
                    ).joinToString("  •  ").ifBlank { "Details unavailable" },
                    color = MutedText,
                    fontSize = 10.sp
                )
            }
        }
    }
}


@Composable
private fun MovieDetailsContent(movie: TmdbMovieDto, onBack: () -> Unit) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Button(
            onClick = onBack,
            colors = ButtonDefaults.buttonColors(
                containerColor = Panel,
                contentColor = Color.White
            )
        ) {
            Text("Back to movies")
        }

        Spacer(Modifier.height(12.dp))
        AsyncImage(
            model = movie.backdropUrl(),
            contentDescription = movie.title ?: "Movie backdrop",
            modifier = Modifier.fillMaxWidth().height(190.dp).background(Panel),
            contentScale = ContentScale.Crop
        )
        Spacer(Modifier.height(16.dp))
        Text(
            text = movie.title ?: "Untitled",
            color = Color.White,
            fontSize = 25.sp,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = listOfNotNull(
                movie.releaseDate?.take(4),
                movie.voteAverage?.let { "★ ${String.format(java.util.Locale.US, "%.1f", it)} / 10" },
                movie.originalLanguage?.uppercase()
            ).joinToString("   •   "),
            color = AccentRed,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(Modifier.height(14.dp))
        Text(
            text = movie.overview?.takeIf { it.isNotBlank() } ?: "No synopsis is available for this title.",
            color = MutedText,
            fontSize = 14.sp,
            lineHeight = 21.sp
        )
        Spacer(Modifier.height(16.dp))
        Text(
            text = "Playback will become available when a compatible source provides this title.",
            color = Color(0xFF888888),
            fontSize = 12.sp
        )
    }
}

@Composable
private fun SettingsContent() {
    Column(modifier = Modifier.fillMaxWidth().padding(top = 20.dp)) {
        Text("Settings", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(12.dp))
        Text(
            "Playback, downloads, storage and controller preferences will live here.",
            color = MutedText,
            fontSize = 14.sp
        )
        Spacer(Modifier.height(24.dp))
        Text("CREDITS", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Text(
            "This product uses the TMDB API but is not endorsed or certified by TMDB.",
            color = MutedText,
            fontSize = 12.sp
        )
    }
}

@Composable
private fun PlaceholderContent(title: String, description: String) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(top = 28.dp)
    ) {
        Text(title, color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(10.dp))
        Text(description, color = MutedText, fontSize = 15.sp)
        Spacer(Modifier.height(18.dp))
        Text(
            text = "This section is part of the next development steps.",
            color = Color(0xFF858585),
            fontSize = 12.sp
        )
    }
}


@Composable
private fun SearchContent(onMovieSelected: (TmdbMovieDto) -> Unit) {
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<TmdbMovieDto>>(emptyList()) }
    var isLoading by remember { mutableStateOf(false) }
    var hasSearched by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    val searchFocusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        searchFocusRequester.requestFocus()
    }

    LaunchedEffect(query) {
        val trimmedQuery = query.trim()
        if (trimmedQuery.isEmpty()) {
            results = emptyList()
            errorMessage = null
            hasSearched = false
            isLoading = false
            return@LaunchedEffect
        }

        delay(400)
        isLoading = true
        errorMessage = null
        val response = TmdbRepository().searchMovies(trimmedQuery)
        response.onSuccess {
            results = it
            hasSearched = true
        }.onFailure {
            results = emptyList()
            errorMessage = it.message ?: "Search failed. Check your connection and TMDB configuration."
            hasSearched = true
        }
        isLoading = false
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = "FIND YOUR NEXT WATCH",
            color = Color.White,
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = "Search the TMDB movie catalogue.",
            color = MutedText,
            fontSize = 13.sp
        )
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth().focusRequester(searchFocusRequester),
            label = { Text("Movie title") },
            placeholder = { Text("Try a title, e.g. The Matrix") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search)
        )
        Spacer(Modifier.height(16.dp))

        when {
            isLoading -> Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CircularProgressIndicator(
                    color = AccentRed,
                    modifier = Modifier.width(20.dp).height(20.dp),
                    strokeWidth = 2.dp
                )
                Text("Searching…", color = MutedText, fontSize = 13.sp)
            }
            errorMessage != null -> Text(
                text = errorMessage ?: "Search failed.",
                color = Color(0xFFFF8A80),
                fontSize = 13.sp
            )
            results.isNotEmpty() -> {
                Text(
                    text = "${results.size} RESULTS",
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                )
                Spacer(Modifier.height(10.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(results, key = { it.id }) { movie ->
                        MoviePosterCard(movie, onClick = { onMovieSelected(movie) })
                    }
                }
            }
            hasSearched -> Text(
                text = "No movies found. Try a different title.",
                color = MutedText,
                fontSize = 13.sp
            )
            else -> Text(
                text = "Start typing to search movies.",
                color = MutedText,
                fontSize = 13.sp
            )
        }
    }
}
