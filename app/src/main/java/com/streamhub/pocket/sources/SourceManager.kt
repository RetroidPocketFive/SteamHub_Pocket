package com.streamhub.pocket.sources

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import com.streamhub.pocket.focusOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Switch
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.net.URI
import java.util.UUID
import kotlinx.coroutines.launch

private const val PREFS_NAME = "streamhub_sources"
private const val SOURCES_KEY = "configured_sources"

data class StreamSource(
    val id: String,
    val name: String,
    val url: String,
    val kind: String,
    val enabled: Boolean = true
)

private fun loadSources(context: Context): List<StreamSource> {
    val json = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        .getString(SOURCES_KEY, null) ?: return emptyList()
    return runCatching {
        val type = object : TypeToken<List<StreamSource>>() {}.type
        Gson().fromJson<List<StreamSource>>(json, type) ?: emptyList()
    }.getOrDefault(emptyList())
}

/** Enabled Stremio manifests configured in Sources & Add-ons. */
fun configuredStremioSources(context: Context): List<StreamSource> =
    loadSources(context).filter { it.enabled && it.kind == "Add-on manifest" }

private fun saveSources(context: Context, sources: List<StreamSource>) {
    val json = Gson().toJson(sources)
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        .edit().putString(SOURCES_KEY, json).apply()
}

private fun isValidSourceUrl(value: String): Boolean = runCatching {
    val uri = URI(value.trim())
    uri.scheme == "https" && !uri.host.isNullOrBlank()
}.getOrDefault(false)

@Composable
fun SourceManagerContent() {
    val context = LocalContext.current
    val sources = remember(context) { mutableStateListOf<StreamSource>().apply { addAll(loadSources(context)) } }
    var showAddDialog by remember { mutableStateOf(false) }
    var sourceName by remember { mutableStateOf("") }
    var sourceUrl by remember { mutableStateOf("") }
    var sourceKind by remember { mutableStateOf("Add-on manifest") }
    var validationError by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val checkStates = remember { mutableStateMapOf<String, String>() }

    fun persist() = saveSources(context, sources.toList())

    Column(modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
        Text("SOURCES & ADD-ONS", style = MaterialTheme.typography.headlineSmall, color = Color.White)
        Spacer(Modifier.height(6.dp))
        Text(
            "Connect provider manifests, add-on catalogs, and website source endpoints. Sources are stored on this device.",
            style = MaterialTheme.typography.bodyMedium,
            color = Color.LightGray
        )
        Spacer(Modifier.height(14.dp))
        Button(onClick = { validationError = null; showAddDialog = true }, modifier = Modifier.focusOutline()) { Text("＋  Add source or add-on") }
        Spacer(Modifier.height(12.dp))

        if (sources.isEmpty()) {
            Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF202020))) {
                Column(Modifier.padding(18.dp)) {
                    Text("No sources connected", color = Color.White, style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(6.dp))
                    Text("Add a source URL to start building your personal streaming library.", color = Color.LightGray)
                }
            }
        } else {
            Text("${sources.size} CONFIGURED", color = Color.LightGray, style = MaterialTheme.typography.labelMedium)
            Spacer(Modifier.height(8.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                sources.toList().forEach { source -> key(source.id) {
                    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF202020))) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(source.name, color = Color.White, style = MaterialTheme.typography.titleMedium)
                                Text(source.kind, color = Color(0xFFE50914), style = MaterialTheme.typography.labelSmall)
                                Text(source.url, color = Color.LightGray, style = MaterialTheme.typography.bodySmall, maxLines = 1)
                                checkStates[source.id]?.let { status ->
                                    Text(status, color = if (status.startsWith("Valid")) Color(0xFF81C784) else Color(0xFFFFB74D), style = MaterialTheme.typography.bodySmall)
                                }
                            }
                            TextButton(modifier = Modifier.focusOutline(), onClick = {
                                if (source.kind != "Add-on manifest") {
                                    checkStates[source.id] = "This source type needs its own adapter."
                                } else {
                                    checkStates[source.id] = "Checking manifest…"
                                    scope.launch {
                                        val result = StremioAddonRepository.inspect(source.url)
                                        checkStates[source.id] = result.fold(
                                            onSuccess = { checked ->
                                                "Valid · " + checked.manifest.name + " v" + checked.manifest.version + " · " + checked.catalogCount + " catalogs · title search " + checked.manifest.catalogs.count { catalog -> catalog.extra.any { it.name.equals("search", true) } } + " · stream " + if (checked.supportsStream) "yes" else "no"
                                            },
                                            onFailure = { error ->
                                                "Check failed · " + (error.message ?: "Invalid add-on")
                                            }
                                        )
                                    }
                                }
                            }) { Text("Check") }
                            Switch(
                                modifier = Modifier.focusOutline(),
                                checked = source.enabled,
                                onCheckedChange = { enabled ->
                                    val index = sources.indexOfFirst { it.id == source.id }
                                    if (index >= 0) sources[index] = sources[index].copy(enabled = enabled)
                                    persist()
                                }
                            )
                            TextButton(modifier = Modifier.focusOutline(), onClick = {
                                sources.removeAll { it.id == source.id }
                                persist()
                            }) { Text("Remove", color = Color(0xFFFF8A80)) }
                        }
                    }
                } }
            }
        }
        Spacer(Modifier.height(12.dp))
        Text(
            "Security: StreamHub saves source URLs but does not execute downloaded scripts or install arbitrary code. Provider-specific adapters and manifest validation are required before a source can supply playable streams.",
            color = Color(0xFF999999),
            style = MaterialTheme.typography.bodySmall
        )
    }

    if (showAddDialog) {
        AlertDialog(
            onDismissRequest = { showAddDialog = false; validationError = null },
            title = { Text("Add a source") },
            text = {
                Column(modifier = Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = sourceName, onValueChange = { sourceName = it; validationError = null }, label = { Text("Name") }, singleLine = true)
                    OutlinedTextField(value = sourceUrl, onValueChange = { sourceUrl = it; validationError = null }, label = { Text("Manifest or source URL") }, placeholder = { Text("https://example.com/manifest.json") }, singleLine = true)
                    Text("Source type", style = MaterialTheme.typography.labelLarge)
                    listOf("Add-on manifest", "Source repository", "Website adapter").forEach { kind ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(modifier = Modifier.focusOutline(), selected = sourceKind == kind, onClick = { sourceKind = kind })
                            Text(kind)
                        }
                    }
                    validationError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                }
            },
            confirmButton = {
                Button(modifier = Modifier.focusOutline(), onClick = {
                    val name = sourceName.trim()
                    val url = sourceUrl.trim()
                    when {
                        name.isBlank() -> validationError = "Enter a name."
                        !isValidSourceUrl(url) -> validationError = "Enter a valid HTTPS URL."
                        sources.any { it.url.equals(url, ignoreCase = true) } -> validationError = "This URL is already added."
                        else -> {
                            sources.add(StreamSource(UUID.randomUUID().toString(), name, url, sourceKind))
                            persist()
                            sourceName = ""
                            sourceUrl = ""
                            sourceKind = "Add-on manifest"
                            validationError = null
                            showAddDialog = false
                        }
                    }
                }) { Text("Add") }
            },
            dismissButton = { TextButton(modifier = Modifier.focusOutline(), onClick = { showAddDialog = false; validationError = null }) { Text("Cancel") } }
        )
    }
}
