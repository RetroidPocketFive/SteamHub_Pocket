package com.streamhub.pocket

import android.view.KeyEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Box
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
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.Switch
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import kotlinx.coroutines.launch
import com.streamhub.pocket.downloads.DownloadSettings
import com.streamhub.pocket.downloads.DownloadsScreen
import com.streamhub.pocket.data.remote.TmdbMovieDto
import com.streamhub.pocket.data.repository.TmdbRepository
import com.streamhub.pocket.data.repository.tmdbErrorMessage
import com.streamhub.pocket.sources.SourceManagerContent
import com.streamhub.pocket.sources.InternetArchiveSource

private const val TEST_VIDEO =
    "https://storage.googleapis.com/exoplayer-test-media-0/BigBuckBunny_320x180.mp4"
private val AccentRed = Color(0xFFE50914)
private val Panel = Color(0xFF1B1B1B)
private val MutedText = Color(0xFFB8B8B8)

@Composable
fun StreamHubHomeScreen() {
    var selectedTab by remember { mutableStateOf("Home") }
    var selectedMovie by remember { mutableStateOf<TmdbMovieDto?>(null) }
    var lastMovieId by remember { mutableStateOf<Int?>(null) }
    var movies by remember { mutableStateOf<List<TmdbMovieDto>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    val posterListState = rememberLazyListState()
    val homeTabFocusRequester = remember { FocusRequester() }
    var playingUrl by remember { mutableStateOf<String?>(null) }
    var playingOffline by remember { mutableStateOf(false) }
    var headers by remember { mutableStateOf(emptyMap<String, String>()) }
    var browserUrl by remember { mutableStateOf<String?>(null) }
    val searchState = remember { SearchState() }
    var playingTitle by remember { mutableStateOf<String?>(null) }
    var returnedFromPlayer by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        homeTabFocusRequester.requestFocus()
    }
    BackHandler(enabled = selectedMovie != null || selectedTab != "Home") {
        if (selectedMovie != null) selectedMovie = null else selectedTab = "Home"
    }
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
                errorMessage = tmdbErrorMessage(it)
            }
            isLoading = false
        }
    }


    val url = playingUrl
    if (url != null) {
        PlayerEngineTestScreen(url, playingOffline, headers, playingTitle, onBack = { playingUrl = null; returnedFromPlayer = true })
        return
    }

    val site = browserUrl
    if (site != null) {
        SourceBrowser(site, onBack = { browserUrl = null }, onPageChange = { browserUrl = it }, onPlay = { link, extra ->
            playingTitle = null
            headers = extra
            playingOffline = false
            playingUrl = link
        })
        return
    }

    val tabs = listOf("Home", "Search", "Downloads", "Sources", "Settings")
    fun openTab(tab: String) {
        if (tab == "Sources") LookupCache.clear()
        selectedTab = tab
        selectedMovie = null
        lastMovieId = null
        returnedFromPlayer = false
    }
    OnControllerButton { code ->
        val step = when (code) {
            KeyEvent.KEYCODE_BUTTON_L1 -> -1
            KeyEvent.KEYCODE_BUTTON_R1 -> 1
            else -> 0
        }
        if (step != 0) openTab(tabs[(tabs.indexOf(selectedTab) + step).mod(tabs.size)])
        step != 0
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp, vertical = 12.dp)
        ) {
            AppHeader(tabs, selectedTab, homeTabFocusRequester, onSelect = { openTab(it) })
            Spacer(Modifier.height(14.dp))
            val movie = selectedMovie
            Box(Modifier.weight(1f).fillMaxWidth()) {
                if (movie != null) {
                    MovieDetailsContent(
                        movie = movie,
                        onBack = { selectedMovie = null },
                        onPlay = { link, extra -> playingTitle = movie.title; headers = extra; playingOffline = false; playingUrl = link },
                        onOpenExternal = { browserUrl = it }
                    )
                } else if (selectedTab == "Downloads") {
                    DownloadsScreen(onOpenPage = { browserUrl = it }) { id -> headers = emptyMap(); playingTitle = null; playingOffline = !id.startsWith("content:"); playingUrl = id }
                } else Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                    when (selectedTab) {
                        "Home" -> HomeContent(
                            movies, isLoading, errorMessage, posterListState, lastMovieId,
                            onMovieSelected = { lastMovieId = it.id; selectedMovie = it }
                        )
                        "Search" -> SearchContent(
                            searchState, lastMovieId,
                            onMovieSelected = { lastMovieId = it.id; selectedMovie = it },
                            onPlay = { link, extra -> headers = extra; playingOffline = false; playingUrl = link },
                            onOpenExternal = { browserUrl = it },
                            onTitle = { playingTitle = it }
                        )
                        "Sources" -> SourceManagerContent(onBrowse = { browserUrl = it })
                        "Settings" -> SettingsContent(
                            takeFocus = returnedFromPlayer,
                            onPlayTest = { playingTitle = "Test video"; headers = emptyMap(); playingOffline = false; playingUrl = TEST_VIDEO }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeContent(
    movies: List<TmdbMovieDto>,
    isLoading: Boolean,
    errorMessage: String?,
    listState: LazyListState,
    lastMovieId: Int?,
    onMovieSelected: (TmdbMovieDto) -> Unit
) {
    Column {
        Card(
            modifier = Modifier.fillMaxWidth().height(110.dp),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF292020))
        ) {
            Column(
                modifier = Modifier.fillMaxSize().padding(horizontal = 22.dp, vertical = 10.dp),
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
            else -> LazyRow(state = listState, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(movies, key = { it.id }) { movie ->
                    MoviePosterCard(movie, movie.id == lastMovieId, onClick = { onMovieSelected(movie) })
                }
            }
        }
    }
}

@Composable
internal fun MoviePosterCard(movie: TmdbMovieDto, takeFocus: Boolean, onClick: () -> Unit) {
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        if (takeFocus) focusRequester.requestFocus()
    }
    Card(
        modifier = Modifier
            .width(128.dp)
            .height(190.dp)
            .focusRequester(focusRequester)
            .focusOutline()
            .clickable(onClick = onClick),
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
private fun MovieDetailsContent(
    movie: TmdbMovieDto,
    onBack: () -> Unit,
    onPlay: (String, Map<String, String>) -> Unit,
    onOpenExternal: (String) -> Unit
) {
    val backFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { backFocus.requestFocus() }
    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
        AsyncImage(model = movie.posterUrl(), contentDescription = movie.title ?: "Movie poster",
            modifier = Modifier.width(150.dp).height(225.dp).background(Panel), contentScale = ContentScale.Crop)
        Column(Modifier.weight(1f)) {
            Button(onClick = onBack, modifier = Modifier.focusRequester(backFocus).focusOutline(),
                colors = ButtonDefaults.buttonColors(containerColor = Panel, contentColor = Color.White)) { Text("Back") }
            Spacer(Modifier.height(8.dp))
            Column(Modifier.verticalScroll(rememberScrollState()).padding(6.dp)) {
                Column(Modifier.fillMaxWidth().focusOutline().focusable().padding(4.dp)) {
                Text(movie.title ?: "Untitled", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Text(text = listOfNotNull(movie.releaseDate?.take(4),
                    movie.voteAverage?.let { "★ ${String.format(java.util.Locale.US, "%.1f", it)} / 10" },
                    movie.originalLanguage?.uppercase()).joinToString("   •   "),
                    color = AccentRed, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(10.dp))
                Text(text = movie.overview?.takeIf { it.isNotBlank() } ?: "No synopsis is available for this title.",
                    color = MutedText, fontSize = 14.sp, lineHeight = 21.sp)
                }
                Spacer(Modifier.height(16.dp))
                InternetArchivePlaybackPanel(movie.id, movie.title ?: "Selected movie", onPlay)
                ConnectedAddonPlaybackPanel(
                    movie.id, movie.title ?: "Selected movie", onPlay, onOpenExternal
                )
            }
        }
    }
}

@Composable
private fun InternetArchivePlaybackPanel(tmdbId: Int, title: String, onPlay: (String, Map<String, String>) -> Unit) {
    val scope = rememberCoroutineScope()
    var checking by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("Internet Archive has not been checked for this title yet.") }
    var candidates by remember { mutableStateOf<List<com.streamhub.pocket.sources.ArchiveCandidate>>(emptyList()) }
    var streams by remember { mutableStateOf<List<com.streamhub.pocket.sources.ArchiveStream>>(emptyList()) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("INTERNET ARCHIVE SOURCE", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        Text("Check for a matching archive item, licence eligibility and playable media.", color = MutedText, fontSize = 12.sp)
        Button(enabled = !checking, modifier = Modifier.focusOutline(), onClick = {
            checking = true
            message = "Searching Internet Archive for $title…"
            candidates = emptyList()
            streams = emptyList()
            scope.launch {
                InternetArchiveSource.find(tmdbId).fold(
                    onSuccess = { result -> message = result.message; candidates = result.candidates; streams = result.streams },
                    onFailure = { error -> message = "Search failed: ${error.message ?: "network or provider error"}" }
                )
                checking = false
            }
        }) { Text(if (checking) "Checking…" else "Check Internet Archive") }
        Text(message, color = if (streams.isNotEmpty()) Color(0xFF81C784) else Color(0xFFFFB74D), fontSize = 12.sp)
        candidates.forEach { candidate ->
            Text((if (candidate.permitted) "Licence passed: " else "Licence not verified: ") +
                candidate.title + (candidate.year?.let { " ($it)" } ?: "") +
                " · Archive ID: " + candidate.identifier,
                color = if (candidate.permitted) Color(0xFF81C784) else Color(0xFFFFB74D), fontSize = 11.sp)
        }
        streams.forEach { stream ->
            Button(onClick = { onPlay(stream.url, stream.headers) }, modifier = Modifier.fillMaxWidth().focusOutline()) {
                Text("▶ Play · ${stream.quality} · ${stream.title}", maxLines = 1)
            }
        }
    }
}

@Composable
private fun SettingsContent(takeFocus: Boolean, onPlayTest: () -> Unit) {
    val context = LocalContext.current
    val testFocus = remember { FocusRequester() }
    val scope = rememberCoroutineScope()
    var diagnosticsEnabled by remember { mutableStateOf(DiagnosticLogger.isEnabled(context)) }
    var logPreview by remember { mutableStateOf<String?>(null) }
    var diagnosticMessage by remember { mutableStateOf<String?>(null) }
    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/plain")
    ) { destination ->
        if (destination != null) {
            scope.launch {
                runCatching {
                    withContext(Dispatchers.IO) { DiagnosticLogger.export(context, destination) }
                }.onSuccess {
                    diagnosticMessage = "Diagnostic report exported."
                }.onFailure {
                    diagnosticMessage = "Export failed: " + (it.message ?: "unknown error")
                }
            }
        }
    }
    LaunchedEffect(Unit) {
        if (takeFocus) testFocus.requestFocus()
    }
    Column(modifier = Modifier.fillMaxWidth().padding(top = 20.dp)) {
        Text("Settings", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(12.dp))
        Text(
            "Playback, downloads, storage and controller preferences will live here.",
            color = MutedText,
            fontSize = 14.sp
        )
        Spacer(Modifier.height(24.dp))
        Button(onClick = onPlayTest, modifier = Modifier.focusRequester(testFocus).focusOutline()) {
            Text("Play test video")
        }
        Spacer(Modifier.height(24.dp))
        Text("DOWNLOADS", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        DownloadSettings()
        Spacer(Modifier.height(24.dp))
        Text("STREAMHUB DIAGNOSTICS", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text("Enable diagnostic logging", color = Color.White, fontSize = 14.sp)
                Text(
                    if (diagnosticsEnabled) "Logging stays enabled until you turn it off."
                    else "Off by default. Turn on when investigating a problem.",
                    color = MutedText,
                    fontSize = 11.sp
                )
            }
            Switch(
                checked = diagnosticsEnabled,
                onCheckedChange = {
                    DiagnosticLogger.setEnabled(context, it)
                    diagnosticsEnabled = it
                    diagnosticMessage = if (it) "Diagnostics enabled." else "Diagnostics disabled."
                }
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = { logPreview = DiagnosticLogger.readRecent(context) }) {
                Text("View log")
            }
            TextButton(onClick = { exportLauncher.launch("StreamHub-Diagnostics.txt") }) {
                Text("Export log")
            }
            TextButton(onClick = {
                DiagnosticLogger.clear(context)
                diagnosticMessage = "Diagnostic log cleared."
            }) {
                Text("Clear log")
            }
        }
        diagnosticMessage?.let {
            Text(it, color = MutedText, fontSize = 11.sp)
        }
        Text(
            "Logs are stored on this device. URL query strings and common credential values are removed. Export only when you choose to share a report.",
            color = MutedText,
            fontSize = 11.sp
        )
        Spacer(Modifier.height(24.dp))
        Text("Version 0.5.0 (development)", color = MutedText, fontSize = 12.sp)
        Spacer(Modifier.height(16.dp))
        Text("CREDITS", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Text(
            "This product uses the TMDB API but is not endorsed or certified by TMDB.",
            color = MutedText,
            fontSize = 12.sp
        )
    }

    logPreview?.let { preview ->
        AlertDialog(
            onDismissRequest = { logPreview = null },
            title = { Text("Recent diagnostic log") },
            text = {
                Text(
                    preview,
                    modifier = Modifier.height(320.dp).verticalScroll(rememberScrollState()),
                    fontSize = 10.sp,
                    lineHeight = 13.sp
                )
            },
            confirmButton = {
                TextButton(onClick = { logPreview = null }) { Text("Close") }
            }
        )
    }
}
