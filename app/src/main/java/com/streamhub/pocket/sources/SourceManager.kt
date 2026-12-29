package com.streamhub.pocket.sources

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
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
private const val LEGACY_EXTENSION_PREFS = "streamhub_extensions"
private const val LEGACY_EXTENSIONS_KEY = "installed_extensions"

data class StreamSource(
    val id: String,
    val name: String,
    val url: String,
    val kind: String,
    val enabled: Boolean = true
)

private data class LegacyInstalledExtension(
    val id: String,
    val name: String,
    val manifestUrl: String,
    val kind: String,
    val enabled: Boolean = true
)

private fun loadSources(context: Context): List<StreamSource> {
    val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    val existing = runCatching {
        val json = prefs.getString(SOURCES_KEY, null)
        if (json.isNullOrBlank()) emptyList() else {
            val type = object : TypeToken<List<StreamSource>>() {}.type
            Gson().fromJson<List<StreamSource>>(json, type) ?: emptyList()
        }
    }.getOrDefault(emptyList())

    // Merge old separately-installed extensions into the unified provider list.
    val legacyJson = context.getSharedPreferences(LEGACY_EXTENSION_PREFS, Context.MODE_PRIVATE)
        .getString(LEGACY_EXTENSIONS_KEY, null)
    val legacy = runCatching {
        val type = object : TypeToken<List<LegacyInstalledExtension>>() {}.type
        Gson().fromJson<List<LegacyInstalledExtension>>(legacyJson, type).orEmpty().map {
            StreamSource(
                id = it.id,
                name = it.name,
                url = it.manifestUrl,
                kind = if (it.kind == ExtensionManifestRepository.KIND_PLUGIN) KIND_PLUGIN else KIND_STREMIO,
                enabled = it.enabled
            )
        }
    }.getOrDefault(emptyList())

    val merged = (existing + legacy).distinctBy { it.url.trimEnd('/').lowercase() }
    if (merged.size != existing.size || prefs.getString(SOURCES_KEY, null) == null) {
        prefs.edit().putString(SOURCES_KEY, Gson().toJson(merged)).apply()
    }
    return merged
}

/** Enabled Stremio add-ons used by title search and movie playback lookup. */
fun configuredStremioSources(context: Context): List<StreamSource> =
    loadSources(context).filter {
        it.enabled && (it.kind == KIND_STREMIO || it.kind == "Add-on manifest")
    }

private fun saveSources(context: Context, sources: List<StreamSource>) {
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        .edit().putString(SOURCES_KEY, Gson().toJson(sources)).apply()
}

private fun isValidHttpsUrl(value: String): Boolean = runCatching {
    val uri = URI(value.trim())
    uri.scheme.equals("https", true) && !uri.host.isNullOrBlank()
}.getOrDefault(false)

private const val KIND_STREMIO = "Stremio add-on"
private const val KIND_PLUGIN = "StreamHub plugin"
private const val KIND_WEBSITE = "Website source"

@Composable
fun SourceManagerContent(onBrowse: (String) -> Unit = {}) {
    val context = LocalContext.current
    val sources = remember(context) { mutableStateListOf<StreamSource>().apply { addAll(loadSources(context)) } }
    var showAddDialog by remember { mutableStateOf(false) }
    var sourceName by remember { mutableStateOf("") }
    var sourceUrl by remember { mutableStateOf("") }
    var sourceKind by remember { mutableStateOf(KIND_STREMIO) }
    var validationError by remember { mutableStateOf<String?>(null) }
    var isAdding by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val checkStates = remember { mutableStateMapOf<String, String>() }

    fun persist() = saveSources(context, sources.toList())

    Column(modifier = Modifier.fillMaxWidth().padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("SOURCES & EXTENSIONS", style = MaterialTheme.typography.headlineSmall, color = Color.White)
        Text(
            "Manage everything StreamHub connects to in one place. Sources are websites you can open. Extensions are add-ons or plugins that can provide catalogue information or streams.",
            style = MaterialTheme.typography.bodyMedium, color = Color.LightGray
        )
        Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF202020))) {
            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("What does each type do?", color = Color.White, style = MaterialTheme.typography.titleMedium)
                Text("Website source · Opens a website inside StreamHub. It does not automatically provide searchable streams.", color = Color.LightGray, style = MaterialTheme.typography.bodySmall)
                Text("Stremio add-on · Can provide movie/series catalogues and stream links. Only supported features shown by its manifest will work.", color = Color.LightGray, style = MaterialTheme.typography.bodySmall)
                Text("StreamHub plugin · A plugin manifest that can describe provider scrapers. Plugin execution is not yet connected to title search or playback.", color = Color.LightGray, style = MaterialTheme.typography.bodySmall)
            }
        }
        Button(onClick = { validationError = null; showAddDialog = true }, modifier = Modifier.focusOutline()) {
            Text("＋  Add source or extension")
        }

        if (sources.isEmpty()) {
            Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF202020))) {
                Column(Modifier.padding(18.dp)) {
                    Text("Nothing connected yet", color = Color.White, style = MaterialTheme.typography.titleMedium)
                    Text("Add a website, Stremio add-on or StreamHub plugin above. You only need to add each item once.", color = Color.LightGray)
                }
            }
        } else {
            Text("${sources.size} CONNECTED", color = Color.LightGray, style = MaterialTheme.typography.labelMedium)
            sources.toList().forEach { source -> key(source.id) {
                Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF202020))) {
                    Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(source.name, color = Color.White, style = MaterialTheme.typography.titleMedium)
                                Text(source.kind, color = Color(0xFFE50914), style = MaterialTheme.typography.labelSmall)
                            }
                            Switch(
                                modifier = Modifier.focusOutline(),
                                checked = source.enabled,
                                onCheckedChange = { enabled ->
                                    val index = sources.indexOfFirst { it.id == source.id }
                                    if (index >= 0) sources[index] = sources[index].copy(enabled = enabled)
                                    persist()
                                }
                            )
                        }
                        Text(source.url, color = Color.LightGray, style = MaterialTheme.typography.bodySmall)
                        checkStates[source.id]?.let { status ->
                            Text(status, color = if (status.startsWith("Connected")) Color(0xFF81C784) else Color(0xFFFFB74D), style = MaterialTheme.typography.bodySmall)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (source.kind == KIND_WEBSITE) {
                                TextButton(modifier = Modifier.focusOutline(), onClick = { onBrowse(source.url) }) { Text("Open website") }
                            } else {
                                TextButton(modifier = Modifier.focusOutline(), onClick = {
                                    checkStates[source.id] = "Checking connection…"
                                    scope.launch {
                                        val result = if (source.kind == KIND_PLUGIN) {
                                            ExtensionManifestRepository.inspect(source.url, ExtensionManifestRepository.KIND_PLUGIN)
                                        } else {
                                            StremioAddonRepository.inspect(source.url).map { info ->
                                                ExtensionManifestInfo(
                                                    kind = KIND_STREMIO, id = info.manifest.id, name = info.manifest.name,
                                                    version = info.manifest.version, description = info.manifest.description.orEmpty(),
                                                    capabilities = buildList {
                                                        addAll(info.manifest.resources.map { "Resource: $it" })
                                                        add("Types: ${info.manifest.types.joinToString().ifBlank { "not declared" }}")
                                                        add("Catalogues: ${info.catalogCount}")
                                                        add("Title search: ${if (info.manifest.catalogs.any { c -> c.extra.any { it.name.equals("search", true) } }) "yes" else "not declared"}")
                                                    }
                                                )
                                            }
                                        }
                                        checkStates[source.id] = result.fold(
                                            onSuccess = { info -> "Connected · ${info.name} v${info.version} · ${info.capabilities.joinToString(" · ")}" },
                                            onFailure = { error -> "Check failed · ${error.message ?: "connection error"}" }
                                        )
                                    }
                                }) { Text("Check connection") }
                            }
                            TextButton(modifier = Modifier.focusOutline(), onClick = {
                                sources.removeAll { it.id == source.id }
                                checkStates.remove(source.id)
                                persist()
                            }) { Text("Remove", color = Color(0xFFFF8A80)) }
                        }
                    }
                }
            } }
        }
        Text("Enabled Stremio add-ons are automatically used by title search and the movie stream checker. Disabling an add-on here removes it from those searches. Website sources only open in the built-in browser.", color = Color(0xFF999999), style = MaterialTheme.typography.bodySmall)
    }

    if (showAddDialog) {
        AlertDialog(
            onDismissRequest = { if (!isAdding) { showAddDialog = false; validationError = null } },
            title = { Text("Add source or extension") },
            text = {
                Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Choose what you are adding", style = MaterialTheme.typography.labelLarge)
                    listOf(KIND_STREMIO, KIND_PLUGIN, KIND_WEBSITE).forEach { kind ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(modifier = Modifier.focusOutline(), selected = sourceKind == kind, onClick = { sourceKind = kind; validationError = null })
                            Column {
                                Text(kind, color = Color.White)
                                Text(
                                    when (kind) {
                                        KIND_STREMIO -> "Manifest URL for catalogue and stream providers"
                                        KIND_PLUGIN -> "StreamHub plugin manifest URL"
                                        else -> "Website address to open in StreamHub"
                                    },
                                    color = Color.LightGray, style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                    }
                    OutlinedTextField(value = sourceName, onValueChange = { sourceName = it; validationError = null }, label = { Text("Name (optional for extensions)") }, singleLine = true)
                    OutlinedTextField(
                        value = sourceUrl, onValueChange = { sourceUrl = it; validationError = null },
                        label = { Text(if (sourceKind == KIND_WEBSITE) "Website address" else "Manifest URL") },
                        placeholder = { Text(if (sourceKind == KIND_WEBSITE) "https://example.com" else "https://example.com/manifest.json") },
                        singleLine = true
                    )
                    validationError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                    if (isAdding) Text("Checking and adding…", color = Color.LightGray)
                }
            },
            confirmButton = {
                Button(modifier = Modifier.focusOutline(), enabled = !isAdding, onClick = {
                    val url = sourceUrl.trim()
                    if (!isValidHttpsUrl(url)) {
                        validationError = "Enter a valid HTTPS URL."
                    } else if (sources.any { it.url.equals(url, ignoreCase = true) }) {
                        validationError = "This URL is already connected."
                    } else {
                        isAdding = true
                        scope.launch {
                            val result = when (sourceKind) {
                                KIND_STREMIO -> StremioAddonRepository.inspect(url).map { it.manifest.name }
                                KIND_PLUGIN -> ExtensionManifestRepository.inspect(url, ExtensionManifestRepository.KIND_PLUGIN).map { it.name }
                                else -> Result.success(sourceName.trim().ifBlank { URI(url).host ?: "Website" })
                            }
                            result.fold(
                                onSuccess = { detectedName ->
                                    val finalName = sourceName.trim().ifBlank { detectedName }
                                    val normalizedUrl = if (sourceKind == KIND_WEBSITE || url.endsWith("/manifest.json", true)) url
                                        else "${url.trimEnd('/')}/manifest.json"
                                    sources.add(StreamSource(UUID.randomUUID().toString(), finalName, normalizedUrl, sourceKind))
                                    persist()
                                    sourceName = ""
                                    sourceUrl = ""
                                    sourceKind = KIND_STREMIO
                                    showAddDialog = false
                                    validationError = null
                                },
                                onFailure = { error -> validationError = error.message ?: "Could not connect to this manifest." }
                            )
                            isAdding = false
                        }
                    }
                }) { Text("Add") }
            },
            dismissButton = { TextButton(modifier = Modifier.focusOutline(), enabled = !isAdding, onClick = { showAddDialog = false; validationError = null }) { Text("Cancel") } }
        )
    }
}
