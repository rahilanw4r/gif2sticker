package com.rahilanwar.gif2sticker

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Movie
import android.media.MediaMetadataRetriever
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import java.io.File
import java.text.DecimalFormat

private const val MAX_STICKER_BYTES = 500 * 1024L
private const val STICKER_SIZE = 512

data class MediaItem(val name: String, val path: String, val mimeType: String, val size: Long)
data class StickerItem(val name: String, val path: String, val size: Long)

class MainActivity : ComponentActivity() {
    private val preferences by lazy { getSharedPreferences("gif2sticker_library", MODE_PRIVATE) }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = androidx.compose.ui.graphics.Color(0xFF79B8FF),
                    background = androidx.compose.ui.graphics.Color(0xFF101318),
                    surface = androidx.compose.ui.graphics.Color(0xFF191E25)
                )
            ) {
                Surface(Modifier.fillMaxSize()) {
                    Gif2StickerHome(
                        loadMedia = ::loadMedia,
                        loadStickers = ::loadStickers,
                        importMedia = ::copyImportedMedia,
                        convert = ::convertToSticker,
                        deleteMedia = ::deleteMedia,
                        deleteSticker = ::deleteSticker,
                        shareSticker = ::shareSticker
                    )
                }
            }
        }
    }

    private fun loadMedia(): List<MediaItem> = readItems("media_items").mapNotNull {
        val path = it.optString("path")
        if (File(path).isFile) MediaItem(it.optString("name"), path, it.optString("mime", guessMime(path)), File(path).length()) else null
    }.reversed()

    private fun loadStickers(): List<StickerItem> = readItems("stickers").mapNotNull {
        val path = it.optString("path")
        if (File(path).isFile) StickerItem(it.optString("name"), path, File(path).length()) else null
    }.reversed()

    private fun readItems(key: String): List<org.json.JSONObject> {
        val array = org.json.JSONArray(preferences.getString(key, "[]"))
        return (0 until array.length()).mapNotNull { array.optJSONObject(it) }
    }

    private fun saveItems(key: String, items: List<Pair<String, String>>) {
        val array = org.json.JSONArray()
        items.forEach { (name, path) -> array.put(org.json.JSONObject().put("name", name).put("path", path).put("mime", guessMime(path))) }
        preferences.edit().putString(key, array.toString()).apply()
    }

    private fun copyImportedMedia(uri: Uri): MediaItem {
        val mime = contentResolver.getType(uri) ?: "application/octet-stream"
        require(mime.startsWith("image/") || mime.startsWith("video/")) { "Choose an image, GIF, or video." }
        val name = contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { if (it.moveToFirst()) it.getString(0) else null } ?: "Imported media"
        val ext = name.substringAfterLast('.', "bin").lowercase().takeIf { it.matches(Regex("[a-z0-9]{1,8}")) } ?: "bin"
        val dir = File(filesDir, "media").apply { mkdirs() }
        val target = File(dir, "source_${System.currentTimeMillis()}.$ext")
        contentResolver.openInputStream(uri)?.use { input -> target.outputStream().use(input::copyTo) }
            ?: error("Could not read this file.")
        val all = loadMedia().map { it.name to it.path } + (name to target.absolutePath)
        saveItems("media_items", all)
        return MediaItem(name, target.absolutePath, mime, target.length())
    }

    private fun decodeFrame(file: File, mime: String): Bitmap {
        if (mime == "image/gif" || file.extension.equals("gif", true)) {
            val movie = Movie.decodeFile(file.absolutePath) ?: error("This GIF could not be decoded.")
            val bitmap = Bitmap.createBitmap(movie.width().coerceAtLeast(1), movie.height().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
            val canvas = android.graphics.Canvas(bitmap)
            movie.setTime(0)
            movie.draw(canvas, 0f, 0f)
            return bitmap
        }
        if (mime.startsWith("video/")) {
            val retriever = MediaMetadataRetriever()
            return try {
                retriever.setDataSource(file.absolutePath)
                retriever.getFrameAtTime(0, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    ?: error("Could not read a frame from this video.")
            } finally { retriever.release() }
        }
        return BitmapFactory.decodeFile(file.absolutePath) ?: error("This image format is not supported.")
    }

    private fun convertToSticker(item: MediaItem): StickerItem {
        val source = File(item.path)
        val frame = decodeFrame(source, item.mimeType)
        val square = centerCrop(frame)
        frame.recycle()
        val output = File(File(filesDir, "stickers").apply { mkdirs() }, "sticker_${System.currentTimeMillis()}.webp")
        val quality = (90 downTo 35 step 5).firstNotNullOfOrNull { q ->
            output.outputStream().use { stream ->
                @Suppress("DEPRECATION")
                val format = if (android.os.Build.VERSION.SDK_INT >= 30) Bitmap.CompressFormat.WEBP_LOSSY else Bitmap.CompressFormat.WEBP
                square.compress(format, q, stream)
            }
            if (output.length() <= MAX_STICKER_BYTES) q else null
        }
        square.recycle()
        require(quality != null) { "Could not compress this sticker below 500 KB. Try a simpler image." }
        val all = loadStickers().map { it.name to it.path } + (item.name to output.absolutePath)
        saveItems("stickers", all)
        return StickerItem(item.name, output.absolutePath, output.length())
    }

    private fun centerCrop(source: Bitmap): Bitmap {
        val side = minOf(source.width, source.height)
        val x = (source.width - side) / 2
        val y = (source.height - side) / 2
        val cropped = Bitmap.createBitmap(source, x, y, side, side)
        val result = Bitmap.createScaledBitmap(cropped, STICKER_SIZE, STICKER_SIZE, true)
        if (cropped !== source) cropped.recycle()
        return result
    }

    private fun deleteMedia(item: MediaItem) {
        File(item.path).delete()
        saveItems("media_items", loadMedia().filterNot { it.path == item.path }.map { it.name to it.path })
    }

    private fun deleteSticker(item: StickerItem) {
        File(item.path).delete()
        saveItems("stickers", loadStickers().filterNot { it.path == item.path }.map { it.name to it.path })
    }

    private fun shareSticker(item: StickerItem) {
        val uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", File(item.path))
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "image/webp"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        startActivity(Intent.createChooser(intent, "Share sticker"))
    }
}

@Composable
private fun Gif2StickerHome(
    loadMedia: () -> List<MediaItem>,
    loadStickers: () -> List<StickerItem>,
    importMedia: (Uri) -> MediaItem,
    convert: (MediaItem) -> StickerItem,
    deleteMedia: (MediaItem) -> Unit,
    deleteSticker: (StickerItem) -> Unit,
    shareSticker: (StickerItem) -> Unit
) {
    var tab by remember { mutableStateOf(0) }
    val media = remember { mutableStateListOf<MediaItem>() }
    val stickers = remember { mutableStateListOf<StickerItem>() }
    var message by remember { mutableStateOf("GIFs and videos are converted from their first frame in this build.") }
    var busy by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { media.addAll(loadMedia()); stickers.addAll(loadStickers()) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) runCatching { importMedia(uri) }
            .onSuccess { media.clear(); media.addAll(loadMedia()); message = "Imported ${it.name}" }
            .onFailure { message = it.message ?: "Import failed." }
    }

    Scaffold(
        topBar = {
            Column(Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 18.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    androidx.compose.foundation.Image(
                        painter = androidx.compose.ui.res.painterResource(com.rahilanwar.gif2sticker.R.drawable.ic_logo),
                        contentDescription = "Gif2Sticker logo",
                        modifier = Modifier.size(42.dp)
                    )
                    Column {
                        Text("Gif2Sticker", style = MaterialTheme.typography.headlineSmall)
                        Text("Make it a sticker.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(selected = tab == 0, onClick = { tab = 0 }, icon = { Icon(Icons.Default.Add, null) }, label = { Text("Create") })
                NavigationBarItem(selected = tab == 1, onClick = { tab = 1 }, icon = { Icon(Icons.Default.Share, null) }, label = { Text("Stickers") })
            }
        }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            if (tab == 0) {
                Text("Create a sticker", style = MaterialTheme.typography.titleLarge)
                Text("Import a GIF, image, or short video from your phone.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                Button(onClick = { picker.launch(arrayOf("image/*", "video/*")) }, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Default.Add, null); Spacer(Modifier.width(8.dp)); Text("Choose media")
                }
                Text(message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                HorizontalDivider()
                Text("Recent imports", style = MaterialTheme.typography.titleMedium)
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(media, key = { it.path }) { item ->
                        Card {
                            Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(item.name, maxLines = 1, style = MaterialTheme.typography.titleSmall)
                                    Text(formatBytes(item.size), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                TextButton(enabled = !busy, onClick = {
                                    busy = true
                                    runCatching { convert(item) }
                                        .onSuccess { stickers.clear(); stickers.addAll(loadStickers()); message = "Sticker saved to your library." }
                                        .onFailure { message = it.message ?: "Conversion failed." }
                                    busy = false
                                }) { Text("Convert") }
                                IconButton(onClick = { deleteMedia(item); media.remove(item) }) { Icon(Icons.Default.Delete, "Delete source") }
                            }
                        }
                    }
                }
            } else {
                Text("My stickers", style = MaterialTheme.typography.titleLarge)
                Text("${stickers.size} saved on this device", color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (stickers.isEmpty()) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("Your sticker library is empty. Create your first sticker.")
                    }
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(stickers, key = { it.path }) { item ->
                            Card {
                                Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text(item.name, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                                        Text("${formatBytes(item.size)} • WebP • 512 × 512", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    IconButton(onClick = { shareSticker(item) }) { Icon(Icons.Default.Share, "Share sticker") }
                                    IconButton(onClick = { deleteSticker(item); stickers.remove(item) }) { Icon(Icons.Default.Delete, "Delete sticker") }
                                }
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


private fun guessMime(path: String): String = when (File(path).extension.lowercase()) {
    "gif" -> "image/gif"
    "webp" -> "image/webp"
    "png" -> "image/png"
    "jpg", "jpeg" -> "image/jpeg"
    "mp4", "m4v" -> "video/mp4"
    "webm" -> "video/webm"
    "3gp" -> "video/3gpp"
    else -> "application/octet-stream"
}
