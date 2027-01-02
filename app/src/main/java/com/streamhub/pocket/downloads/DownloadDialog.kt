package com.streamhub.pocket.downloads

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.streamhub.pocket.focusOutline

/** [choices] are label to link; more than one shows a picker. */
@Composable
fun DownloadDialog(
    choices: List<Pair<String, String>>,
    onDismiss: () -> Unit,
    onPick: (url: String, volumeId: String, maxHeight: Int?) -> Unit
) {
    val context = LocalContext.current
    var url by remember { mutableStateOf(choices.first().second) }
    var maxHeight by remember { mutableStateOf<Int?>(null) }
    val folder = remember { Folder.get(context) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (folder == null) "No download location" else "Download this video?") },
        text = {
            if (folder == null) Text("Choose a download folder in Settings first.")
            else Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("Save to: ${folder.name}")
                if (choices.size > 1) choices.forEach { (label, link) ->
                    FilterChip(
                        selected = url == link, onClick = { url = link },
                        label = { Text(label) }, modifier = Modifier.focusOutline()
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(null to "Original", 1080 to "Up to 1080p").forEach { (height, label) ->
                        FilterChip(
                            selected = maxHeight == height, onClick = { maxHeight = height },
                            label = { Text(label) }, modifier = Modifier.focusOutline()
                        )
                    }
                }
            }
        },
        confirmButton = {
            if (folder != null) TextButton(
                onClick = { onDismiss(); onPick(url, "internal", maxHeight) },
                modifier = Modifier.focusOutline()
            ) { Text("Download") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.focusOutline()) { Text("Cancel") }
        }
    )
}
