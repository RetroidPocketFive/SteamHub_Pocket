package com.streamhub.pocket.sources

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.streamhub.pocket.focusOutline
import kotlinx.coroutines.launch
import java.util.UUID

private const val EXTENSION_PREFS = "streamhub_extensions"
private const val INSTALLED_EXTENSIONS = "installed_extensions"

data class InstalledExtension(
    val id: String,
    val manifestId: String,
    val name: String,
    val version: String,
    val manifestUrl: String,
    val kind: String,
    val description: String,
    val capabilities: List<String>,
    val enabled: Boolean = true
)

private fun readInstalled(context: Context): List<InstalledExtension> {
    val json = context.getSharedPreferences(EXTENSION_PREFS, Context.MODE_PRIVATE)
        .getString(INSTALLED_EXTENSIONS, null) ?: return emptyList()
    return runCatching {
        val type = object : TypeToken<List<InstalledExtension>>() {}.type
        Gson().fromJson<List<InstalledExtension>>(json, type) ?: emptyList()
    }.getOrDefault(emptyList())
}

private fun writeInstalled(context: Context, items: List<InstalledExtension>) {
    context.getSharedPreferences(EXTENSION_PREFS, Context.MODE_PRIVATE).edit()
        .putString(INSTALLED_EXTENSIONS, Gson().toJson(items)).apply()
}

@Composable
fun ExtensionsScreen(onPlay: (String, Map<String, String>) -> Unit = { _, _ -> }) {
    val context = LocalContext.current
    val installed = remember(context) { mutableStateListOf<InstalledExtension>().apply { addAll(readInstalled(context)) } }
    val scope = rememberCoroutineScope()
    val status = remember { mutableStateMapOf<String, String>() }
    var showInstallDialog by remember { mutableStateOf(false) }
    var manifestUrl by remember { mutableStateOf("") }
    var selectedKind by remember { mutableStateOf(ExtensionManifestRepository.KIND_STREMIO) }
    var validationError by remember { mutableStateOf<String?>(null) }
    var isInstalling by remember { mutableStateOf(false) }

    fun persist() = writeInstalled(context, installed.toList())

    Column(Modifier.fillMaxWidth().padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("EXTENSIONS", style = MaterialTheme.typography.headlineSmall, color = Color.White)
        Text(
            "Install Stremio add-ons and StreamHub plugins using their manifest URLs. Installed entries are saved on this device.",
            style = MaterialTheme.typography.bodyMedium,
            color = Color.LightGray
        )
        Button(onClick = { showInstallDialog = true }, modifier = Modifier.focusOutline()) {
            Text("＋  Install from manifest URL")
        }
        if (installed.isEmpty()) {
            Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF202020))) {
                Column(Modifier.padding(18.dp)) {
                    Text("No extensions installed", color = Color.White, style = MaterialTheme.typography.titleMedium)
                    Text("Add an add-on or plugin manifest URL to register it here.", color = Color.LightGray)
                }
            }
        } else {
            Text("${installed.size} INSTALLED", color = Color.LightGray, style = MaterialTheme.typography.labelMedium)
            installed.toList().forEach { extension -> key(extension.id) {
                Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF202020))) {
                    Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(extension.name, color = Color.White, style = MaterialTheme.typography.titleMedium)
                                Text("${extension.kind} · v${extension.version}", color = Color(0xFFE50914), style = MaterialTheme.typography.labelSmall)
                            }
                            Switch(
                                modifier = Modifier.focusOutline(),
                                checked = extension.enabled,
                                onCheckedChange = { enabled ->
                                    val index = installed.indexOfFirst { it.id == extension.id }
                                    if (index >= 0) installed[index] = installed[index].copy(enabled = enabled)
                                    persist()
                                }
                            )
                        }
                        if (extension.description.isNotBlank()) Text(extension.description, color = Color.LightGray, style = MaterialTheme.typography.bodySmall)
                        if (extension.kind == ExtensionManifestRepository.KIND_STREMIO) {
                            StremioAddonRuntimePanel(extension, onPlay)
                        }
                        extension.capabilities.forEach { Text("• $it", color = Color(0xFFBBBBBB), style = MaterialTheme.typography.bodySmall) }
                        Text(extension.manifestUrl, color = Color(0xFF888888), style = MaterialTheme.typography.bodySmall)
                        status[extension.id]?.let { Text(it, color = Color(0xFFFFB74D), style = MaterialTheme.typography.bodySmall) }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(modifier = Modifier.focusOutline(), onClick = {
                                status[extension.id] = "Checking for manifest updates…"
                                scope.launch {
                                    ExtensionManifestRepository.inspect(extension.manifestUrl, extension.kind).fold(
                                        onSuccess = { info ->
                                            val index = installed.indexOfFirst { it.id == extension.id }
                                            if (index >= 0) {
                                                installed[index] = extension.copy(
                                                    manifestId = info.id, name = info.name, version = info.version,
                                                    description = info.description, capabilities = info.capabilities
                                                )
                                                persist()
                                            }
                                            status[extension.id] = "Manifest is valid · ${info.name} v${info.version}"
                                        },
                                        onFailure = { error -> status[extension.id] = "Update check failed · ${error.message ?: "Invalid manifest"}" }
                                    )
                                }
                            }) { Text("Check / update") }
                            TextButton(modifier = Modifier.focusOutline(), onClick = {
                                installed.removeAll { it.id == extension.id }
                                status.remove(extension.id)
                                persist()
                            }) { Text("Uninstall", color = Color(0xFFFF8A80)) }
                        }
                    }
                }
            } }
        }
        Text(
            "Security and compatibility: manifests are validated and stored, but remote JavaScript provider files are not executed. Stremio catalogue/stream calls and the StreamHub plugin runtime must be connected before installed extensions can return playable sources.",
            color = Color(0xFF999999),
            style = MaterialTheme.typography.bodySmall
        )
    }

    if (showInstallDialog) {
        AlertDialog(
            onDismissRequest = { if (!isInstalling) { showInstallDialog = false; validationError = null } },
            title = { Text("Install extension") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Extension type", style = MaterialTheme.typography.labelLarge)
                    listOf(ExtensionManifestRepository.KIND_STREMIO, ExtensionManifestRepository.KIND_PLUGIN).forEach { kind ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(modifier = Modifier.focusOutline(), selected = selectedKind == kind, onClick = { selectedKind = kind; validationError = null })
                            Text(kind)
                        }
                    }
                    OutlinedTextField(
                        value = manifestUrl,
                        onValueChange = { manifestUrl = it; validationError = null },
                        label = { Text("Manifest URL") },
                        placeholder = { Text("https://example.com/manifest.json") },
                        singleLine = true
                    )
                    validationError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                    if (isInstalling) Text("Validating manifest…", color = Color.LightGray)
                }
            },
            confirmButton = {
                Button(modifier = Modifier.focusOutline(), enabled = !isInstalling, onClick = {
                    val url = manifestUrl.trim()
                    if (url.isBlank()) {
                        validationError = "Enter a manifest URL."
                    } else if (installed.any { it.manifestUrl.equals(url, ignoreCase = true) }) {
                        validationError = "This manifest is already installed."
                    } else {
                        isInstalling = true
                        validationError = null
                        scope.launch {
                            ExtensionManifestRepository.inspect(url, selectedKind).fold(
                                onSuccess = { info ->
                                    val normalizedUrl = if (url.endsWith("/manifest.json", true)) url else "${url.trimEnd('/')}/manifest.json"
                                    installed.add(
                                        InstalledExtension(
                                            id = UUID.randomUUID().toString(), manifestId = info.id,
                                            name = info.name, version = info.version, manifestUrl = normalizedUrl,
                                            kind = info.kind, description = info.description, capabilities = info.capabilities
                                        )
                                    )
                                    persist()
                                    manifestUrl = ""
                                    showInstallDialog = false
                                },
                                onFailure = { error -> validationError = error.message ?: "Manifest validation failed." }
                            )
                            isInstalling = false
                        }
                    }
                }) { Text("Install") }
            },
            dismissButton = {
                TextButton(modifier = Modifier.focusOutline(), enabled = !isInstalling, onClick = { showInstallDialog = false; validationError = null }) { Text("Cancel") }
            }
        )
    }
}


@Composable
private fun StremioAddonRuntimePanel(
    extension: InstalledExtension,
    onPlay: (String, Map<String, String>) -> Unit
) {
    var mediaType by remember(extension.id) { mutableStateOf("movie") }
    var catalogId by remember(extension.id) { mutableStateOf("top") }
    var selectedItemId by remember(extension.id) { mutableStateOf("") }
    var runtimeMessage by remember(extension.id) { mutableStateOf("") }
    var catalogItems by remember(extension.id) { mutableStateOf<List<StremioCatalogItem>>(emptyList()) }
    var playableStreams by remember(extension.id) { mutableStateOf<List<StremioPlayableStream>>(emptyList()) }
    var busy by remember(extension.id) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("STREMIO CATALOG & STREAM TEST", color = Color.White, style = MaterialTheme.typography.labelMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                modifier = Modifier.weight(1f),
                value = mediaType,
                onValueChange = { mediaType = it; runtimeMessage = "" },
                label = { Text("Type") },
                singleLine = true
            )
            OutlinedTextField(
                modifier = Modifier.weight(1f),
                value = catalogId,
                onValueChange = { catalogId = it; runtimeMessage = "" },
                label = { Text("Catalog ID") },
                singleLine = true
            )
        }
        Button(
            modifier = Modifier.focusOutline(),
            enabled = !busy && extension.enabled && mediaType.isNotBlank() && catalogId.isNotBlank(),
            onClick = {
                busy = true
                runtimeMessage = "Loading catalog…"
                playableStreams = emptyList()
                scope.launch {
                    StremioAddonRuntime.catalog(extension.manifestUrl, mediaType.trim(), catalogId.trim()).fold(
                        onSuccess = { items ->
                            catalogItems = items
                            runtimeMessage = if (items.isEmpty()) "Catalog returned no items." else "Loaded ${items.size} catalog items."
                        },
                        onFailure = { error -> runtimeMessage = "Catalog failed: ${error.message ?: "request error"}" }
                    )
                    busy = false
                }
            }
        ) { Text("Load catalog") }

        catalogItems.take(12).forEach { item ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(1f)) {
                    Text(item.name, color = Color.White, style = MaterialTheme.typography.bodyMedium)
                    Text(listOfNotNull(item.type, item.releaseInfo, item.id).joinToString(" · "), color = Color.LightGray, style = MaterialTheme.typography.bodySmall)
                }
                TextButton(
                    modifier = Modifier.focusOutline(),
                    enabled = !busy,
                    onClick = {
                        selectedItemId = item.id
                        busy = true
                        runtimeMessage = "Looking for streams for ${item.name}…"
                        scope.launch {
                            StremioAddonRuntime.streams(extension.manifestUrl, item.type, item.id).fold(
                                onSuccess = { streams ->
                                    playableStreams = streams
                                    runtimeMessage = if (streams.isEmpty()) "No direct playable HTTP(S) streams returned for ${item.name}." else "${streams.size} direct streams available."
                                },
                                onFailure = { error -> runtimeMessage = "Stream request failed: ${error.message ?: "request error"}" }
                            )
                            busy = false
                        }
                    }
                ) { Text("Find streams") }
            }
        }
        if (selectedItemId.isNotBlank() && playableStreams.isNotEmpty()) {
            Text("AVAILABLE STREAMS", color = Color.White, style = MaterialTheme.typography.labelMedium)
            playableStreams.forEach { stream ->
                stream.url?.let { directUrl ->
                    Button(
                        modifier = Modifier.fillMaxWidth().focusOutline(),
                        enabled = !busy && extension.enabled,
                        onClick = { onPlay(directUrl, emptyMap()) }
                    ) { Text("▶  ${stream.title}", maxLines = 1) }
                }
                stream.description?.let { Text(it, color = Color.LightGray, style = MaterialTheme.typography.bodySmall) }
            }
        }
        if (runtimeMessage.isNotBlank()) {
            Text(runtimeMessage, color = Color(0xFFFFB74D), style = MaterialTheme.typography.bodySmall)
        }
        Text(
            "Catalog IDs vary by add-on. Enter a catalog ID declared by its manifest. Only direct HTTP(S) stream URLs are sent to the player; external links and torrent/hash-only results are not handled here.",
            color = Color(0xFF999999),
            style = MaterialTheme.typography.bodySmall
        )
    }
}
