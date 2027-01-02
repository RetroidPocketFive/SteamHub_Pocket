package com.streamhub.pocket.downloads

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

private const val PREFS = "downloads"
private const val TREE_URI = "default_tree_uri"

object DownloadFolder {
    fun uri(context: Context): Uri? {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(TREE_URI, null) ?: return null
        val uri = Uri.parse(raw)
        val permissions = context.contentResolver.persistedUriPermissions
        return uri.takeIf { candidate -> permissions.any { it.uri == candidate && it.isReadPermission && it.isWritePermission } }
    }

    fun save(context: Context, uri: Uri) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(TREE_URI, uri.toString()).apply()
    }

    fun displayName(context: Context): String? {
        val tree = uri(context) ?: return null
        return runCatching {
            val document = DocumentsContract.buildDocumentUriUsingTree(
                tree, DocumentsContract.getTreeDocumentId(tree)
            )
            context.contentResolver.query(
                document, arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME),
                null, null, null
            )?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        }.getOrNull()
    }
}

@Composable
fun DownloadFolderSettings() {
    val context = LocalContext.current
    var folderName by remember { mutableStateOf(DownloadFolder.displayName(context)) }
    val picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { selected ->
        if (selected != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    selected,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or
                        android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
                DownloadFolder.save(context, selected)
                folderName = DownloadFolder.displayName(context) ?: "Selected folder"
            }.onFailure {
                folderName = null
            }
        }
    }

    Column {
        Text("Default download folder")
        Spacer(Modifier.height(6.dp))
        Text(folderName ?: "No folder selected. Downloads are unavailable.")
        Spacer(Modifier.height(8.dp))
        Button(onClick = { picker.launch(null) }, modifier = Modifier) {
            Text(if (folderName == null) "Select download folder" else "Change download folder")
        }
    }
}
