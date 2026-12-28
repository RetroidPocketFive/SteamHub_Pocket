package com.streamhub.pocket

import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Shared by every menu screen and movie details. The player and browser do not use it. */
@Composable
fun AppHeader(
    tabs: List<String>,
    selectedTab: String,
    homeFocus: FocusRequester,
    onSelect: (String) -> Unit
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(horizontalAlignment = Alignment.Start) {
            Text("STREAMHUB", color = Color.White, fontSize = 20.sp,
                fontWeight = FontWeight.Black, letterSpacing = 0.5.sp)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("POCKET", color = Color(0xFFE50914), fontSize = 9.sp,
                    fontWeight = FontWeight.Bold, letterSpacing = 3.sp)
                Spacer(Modifier.width(12.dp))
                Image(
                    painter = painterResource(R.drawable.logo_handheld),
                    contentDescription = null,
                    modifier = Modifier.width(54.dp)
                )
            }
        }
        // Scrolls only if a narrow screen or large text makes the tabs too wide.
        Box(Modifier.weight(1f).padding(start = 12.dp), contentAlignment = Alignment.CenterEnd) {
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                tabs.forEach { tab ->
                    Button(
                        onClick = { onSelect(tab) },
                        modifier = (if (tab == "Home") Modifier.focusRequester(homeFocus) else Modifier)
                            .focusOutline(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (selectedTab == tab) Color(0xFFE50914) else Color(0xFF1B1B1B),
                            contentColor = Color.White
                        ),
                        contentPadding = PaddingValues(horizontal = 11.dp),
                        shape = RoundedCornerShape(10.dp)
                    ) { Text(tab, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1) }
                }
            }
        }
    }
}
