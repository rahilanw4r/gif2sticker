package com.rahilanwar.gif2sticker

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.DecimalFormat

data class MediaItem(val name: String, val path: String, val mimeType: String, val size: Long)

class MainActivity : ComponentActivity() {
    private val preferences by lazy { getSharedPreferences("gif2sticker_library", MODE_PRIVATE) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    Gif2StickerHome(::loadItems, ::copyImportedMedia, ::deleteMedia, ::shareMedia)
                }
            }
        }
    }

    private fun loadItems(): List<MediaItem> {
        val array = JSONArray(preferences.getString("items", "[]"))
        return buildList {
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue
                val media = MediaItem(item.optString("name"), item.optString("path"), item.optString("mimeType"), item.optLong("size"))
                if (File(media.path).exists()) add(media)
            }
        }.reversed()
    }

    private fun persistItems(items: List<MediaItem>) {
        val array = JSONArray()
        items.forEach { item ->
            array.put(JSONObject().apply {
                put("name", item.name); put("path", item.path)
                put("mimeType", item.mimeType); put("size", item.size)
            })
        }
        preferences.edit().putString("items", array.toString()).apply()
    }

    private fun copyImportedMedia(uri: Uri): MediaItem {
        val mime = contentResolver.getType(uri) ?: "application/octet-stream"
        require(mime.startsWith("image/") || mime.startsWith("video/")) { "Please select an image or video file." }
        val displayName = contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null } ?: "imported_media"
        val extension = displayName.substringAfterLast('.', "").lowercase()
            .takeIf { it.matches(Regex("[a-z0-9]{1,8}")) }
            ?: when (mime) {
                "image/gif" -> "gif"
                "video/mp4" -> "mp4"
                "video/webm" -> "webm"
                "image/webp" -> "webp"
                else -> "media"
            }
        val directory = File(filesDir, "media").apply { mkdirs() }
        val destination = File(directory, "media_${System.currentTimeMillis()}.$extension")
        contentResolver.openInputStream(uri)?.use { input ->
            destination.outputStream().use { output -> input.copyTo(output) }
        } ?: error("Unable to read the selected file.")
        val item = MediaItem(displayName, destination.absolutePath, mime, destination.length())
        persistItems(loadItems() + item)
        return item
    }

    private fun deleteMedia(item: MediaItem) {
        File(item.path).delete()
        persistItems(loadItems().filterNot { it.path == item.path })
    }

    private fun shareMedia(item: MediaItem) {
        val file = File(item.path)
        val uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = item.mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        startActivity(Intent.createChooser(intent, "Share media"))
    }
}

@Composable
private fun Gif2StickerHome(
    loadItems: () -> List<MediaItem>,
    importMedia: (Uri) -> MediaItem,
    deleteMedia: (MediaItem) -> Unit,
    shareMedia: (MediaItem) -> Unit
) {
    val mediaItems = remember { mutableStateListOf<MediaItem>() }
    var status by remember { mutableStateOf("Import a GIF or video to get started.") }
    var postUrl by remember { mutableStateOf("") }
    LaunchedEffect(Unit) { mediaItems.addAll(loadItems()) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching { importMedia(uri) }
                .onSuccess {
                    mediaItems.clear(); mediaItems.addAll(loadItems())
                    status = "Imported ${it.name}"
                }
                .onFailure { status = it.message ?: "Import failed. Try another file." }
        }
    }

    Column(
        Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("Gif2Sticker", style = MaterialTheme.typography.headlineLarge)
        Text("Turn your favourite animations into WhatsApp stickers.", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)

        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Import from your device", style = MaterialTheme.typography.titleMedium)
                Text("Choose a GIF, image, or video stored on your phone.")
                Button(onClick = { picker.launch(arrayOf("image/*", "video/*")) }, modifier = Modifier.fillMaxWidth()) {
                    Text("Import media")
                }
            }
        }

        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Import from X", style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(
                    value = postUrl, onValueChange = { postUrl = it },
                    modifier = Modifier.fillMaxWidth(), singleLine = true,
                    label = { Text("X post URL") }, placeholder = { Text("https://x.com/...") }
                )
                Text("X post extraction is not connected yet. Local media importing is available in this build.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("My media", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.weight(1f))
            Text("${mediaItems.size} saved", style = MaterialTheme.typography.labelMedium)
        }
        Text(status, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

        if (mediaItems.isEmpty()) {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Your library is empty", style = MaterialTheme.typography.titleMedium)
                    Text("Imported files will be stored privately on this device.")
                }
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(mediaItems, key = { it.path }) { item ->
                    Card(Modifier.fillMaxWidth()) {
                        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(item.name, style = MaterialTheme.typography.titleSmall, maxLines = 2)
                                Text("${item.mimeType} • ${formatBytes(item.size)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            IconButton(onClick = { shareMedia(item) }) {
                                Icon(Icons.Default.Share, contentDescription = "Share")
                            }
                            IconButton(onClick = {
                                deleteMedia(item); mediaItems.remove(item); status = "Deleted ${item.name}"
                            }) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete")
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun formatBytes(bytes: Long): String {
    if (bytes < 1024) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024) return "${DecimalFormat("0.0").format(kb)} KB"
    return "${DecimalFormat("0.0").format(kb / 1024.0)} MB"
}
