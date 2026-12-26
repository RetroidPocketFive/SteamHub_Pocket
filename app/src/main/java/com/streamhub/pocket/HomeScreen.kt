package com.streamhub.pocket

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val AccentRed = Color(0xFFE50914)
private val Panel = Color(0xFF1B1B1B)
private val MutedText = Color(0xFFB8B8B8)

@Composable
fun StreamHubHomeScreen() {
    var selectedTab by remember { mutableStateOf("Home") }
    val homeTabFocusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        homeTabFocusRequester.requestFocus()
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

            when (selectedTab) {
                "Home" -> HomeContent()
                "Search" -> PlaceholderContent(
                    title = "Search",
                    description = "Search movies and series across your connected sources."
                )
                "Sources" -> PlaceholderContent(
                    title = "Your sources",
                    description = "Add supported plugin repositories and media sources here."
                )
                "Settings" -> PlaceholderContent(
                    title = "Settings",
                    description = "Playback, downloads, storage and controller preferences will live here."
                )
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
private fun HomeContent() {
    Column {
        Card(
            modifier = Modifier.fillMaxWidth().height(190.dp),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF292020))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(22.dp),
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
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "Discover movies and series from your connected sources.",
                    color = MutedText,
                    fontSize = 13.sp
                )
            }
        }

        Spacer(Modifier.height(22.dp))
        Text(
            text = "CONTINUE WATCHING",
            color = Color.White,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.sp
        )
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            ContentTile("Nothing here yet", "Your watch history will appear here.")
            ContentTile("Connect a source", "Add a source to start browsing.")
            ContentTile("Coming next", "TMDB-powered discovery.")
        }
    }
}

@Composable
private fun PlaceholderContent(title: String, description: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 28.dp)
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
private fun ContentTile(title: String, description: String) {
    Card(
        modifier = Modifier.width(205.dp).height(112.dp),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = Panel)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.Center
        ) {
            Text(title, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            Text(description, color = MutedText, fontSize = 11.sp)
        }
    }
}
