package com.rahilanwar.gif2sticker

import android.content.Intent
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.drawable.AnimatedImageDrawable
import android.os.Build
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.widget.Toast
import android.widget.ImageView
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.text.DecimalFormat

private const val MAX_DOWNLOAD_BYTES = 100L * 1024L * 1024L
private const val REQUEST_ADD_STICKER_PACK = 4102

data class MediaItem(val name: String, val path: String, val mimeType: String, val size: Long)
data class StickerItem(val name: String, val path: String, val size: Long)

class MainActivity : ComponentActivity() {
    private val preferences by lazy { getSharedPreferences("gif2sticker_library", MODE_PRIVATE) }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(
                primary = androidx.compose.ui.graphics.Color(0xFF79B8FF),
                background = androidx.compose.ui.graphics.Color(0xFF101318),
                surface = androidx.compose.ui.graphics.Color(0xFF191E25)
            )) {
                Surface(Modifier.fillMaxSize()) {
                    Gif2StickerHome(
                        loadMedia = ::loadMedia,
                        loadStickers = ::loadStickers,
                        importMedia = ::copyImportedMedia,
                        downloadX = ::downloadXMedia,
                        convert = ::convertToSticker,
                        deleteMedia = ::deleteMedia,
                        deleteSticker = ::deleteSticker,
                        shareSticker = ::shareSticker,
                        addToWhatsApp = ::addToWhatsApp
                    )
                }
            }
        }
    }

    private fun readItems(key: String): List<JSONObject> {
        val array = org.json.JSONArray(preferences.getString(key, "[]"))
        return (0 until array.length()).mapNotNull { array.optJSONObject(it) }
    }

    private fun saveMedia(items: List<MediaItem>) {
        val array = org.json.JSONArray()
        items.forEach { array.put(JSONObject().put("name", it.name).put("path", it.path).put("mime", it.mimeType)) }
        preferences.edit().putString("media_items", array.toString()).apply()
    }

    private fun saveStickers(items: List<StickerItem>) {
        val array = org.json.JSONArray()
        items.forEach { array.put(JSONObject().put("name", it.name).put("path", it.path)) }
        preferences.edit().putString("stickers", array.toString()).apply()
        // Notify WhatsApp that the local sticker library has changed.
        val base = Uri.parse("content://$packageName.stickercontentprovider")
        contentResolver.notifyChange(base.buildUpon().appendPath("metadata").build(), null)
        contentResolver.notifyChange(base.buildUpon().appendPath("stickers").appendPath("personal_library").build(), null)
    }

    private fun loadMedia(): List<MediaItem> = readItems("media_items").mapNotNull {
        val path = it.optString("path")
        val file = File(path)
        if (file.isFile) MediaItem(it.optString("name"), path, it.optString("mime", guessMime(path)), file.length()) else null
    }.reversed()

    private fun loadStickers(): List<StickerItem> = readItems("stickers").mapNotNull {
        val path = it.optString("path")
        val file = File(path)
        if (file.isFile) StickerItem(it.optString("name"), path, file.length()) else null
    }.reversed()

    private fun copyImportedMedia(uri: Uri): MediaItem {
        val name = contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { if (it.moveToFirst()) it.getString(0) else null } ?: "Imported media"
        val providerMime = contentResolver.getType(uri)?.lowercase().orEmpty()
        val guessedMime = guessMime(name)
        val mime = if (providerMime.startsWith("image/") || providerMime.startsWith("video/")) providerMime else guessedMime
        // Do not reject generic provider MIME types yet. Some document pickers
        // expose GIFs as application/octet-stream; inspect the copied bytes below.
        val ext = name.substringAfterLast('.', "bin").lowercase()
            .takeIf { it.matches(Regex("[a-z0-9]{1,8}")) } ?: when {
                mime == "image/gif" -> "gif"
                mime.startsWith("video/") -> "mp4"
                mime == "image/png" -> "png"
                mime == "image/jpeg" -> "jpg"
                else -> "bin"
            }
        val target = File(File(filesDir, "media").apply { mkdirs() }, "source_${System.currentTimeMillis()}.$ext")
        try {
            contentResolver.openInputStream(uri)?.use { input -> target.outputStream().use(input::copyTo) }
                ?: error("Could not read this file.")
            // Providers sometimes report GIFs as application/octet-stream. Detect
            // the file signature as a final fallback instead of rejecting them.
            val detectedMime = detectMediaMime(target)
            // Trust the file signature over a provider's MIME declaration.
            // Several Android document providers label animated GIFs as image/*,
            // application/octet-stream, or even image/png.
            val finalMime = detectedMime ?: mime
            require(finalMime.startsWith("image/") || finalMime.startsWith("video/")) {
                "This file is not a supported GIF, image, or video."
            }
            val item = MediaItem(name, target.absolutePath, finalMime, target.length())
            saveMedia(loadMedia().reversed() + item)
            return item
        } catch (error: Exception) {
            target.delete()
            throw error
        }
    }

    private data class XCandidate(
        val url: String,
        val isGif: Boolean,
        val isVideo: Boolean
    )

    private suspend fun downloadXMedia(postUrl: String): MediaItem = withContext(Dispatchers.IO) {
        val id = Regex("""(?:status|statuses)/(\d+)""", RegexOption.IGNORE_CASE)
            .find(postUrl.trim())?.groupValues?.get(1)
            ?: error("Paste a valid public X post URL.")

        val payload = fetchXPostPayload(id)
        val candidate = resolveXMedia(payload)
            ?: error("No downloadable video, GIF or photo was found in this X post.")

        downloadMediaFile(id, candidate)
    }

    private fun fetchXPostPayload(id: String): JSONObject {
        val endpoints = listOf(
            "https://api.fxtwitter.com/2/status/$id",
            "https://api.fxtwitter.com/status/$id"
        )
        var lastError: Exception? = null
        for (endpoint in endpoints) {
            try {
                val connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 12_000
                    readTimeout = 18_000
                    setRequestProperty("User-Agent", "Gif2Sticker-Android/0.5")
                    setRequestProperty("Accept", "application/json")
                }
                val code = connection.responseCode
                val stream = if (code in 200..299) connection.inputStream else connection.errorStream
                val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
                connection.disconnect()
                if (code in 200..299 && body.isNotBlank()) {
                    val json = JSONObject(body)
                    val status = json.optJSONObject("status") ?: json.optJSONObject("tweet") ?: json
                    if (status.has("media") || status.has("id")) {
                        return json
                    }
                }
            } catch (error: Exception) {
                lastError = error
            }
        }
        throw lastError ?: IllegalStateException("X lookup failed. The post may be private, deleted, or unavailable.")
    }

    private fun resolveXMedia(payload: JSONObject): XCandidate? {
        val status = payload.optJSONObject("status") ?: payload.optJSONObject("tweet") ?: payload
        val media = status.optJSONObject("media")

        var gifCandidate: XCandidate? = null
        var videoCandidate: XCandidate? = null
        var photoCandidate: XCandidate? = null

        // 1. Inspect 'videos' array
        val videos = media?.optJSONArray("videos")
        if (videos != null) {
            for (i in 0 until videos.length()) {
                val entry = videos.optJSONObject(i) ?: continue
                val cand = parseMediaEntry(entry) ?: continue
                if (cand.isGif && gifCandidate == null) gifCandidate = cand
                else if (cand.isVideo && videoCandidate == null) videoCandidate = cand
            }
        }

        // 2. Inspect 'all' array (many API versions place GIFs in media.all)
        val all = media?.optJSONArray("all")
        if (all != null) {
            for (i in 0 until all.length()) {
                val entry = all.optJSONObject(i) ?: continue
                val cand = parseMediaEntry(entry) ?: continue
                if (cand.isGif && gifCandidate == null) gifCandidate = cand
                else if (cand.isVideo && videoCandidate == null) videoCandidate = cand
                else if (!cand.isGif && !cand.isVideo && photoCandidate == null) photoCandidate = cand
            }
        }

        // 3. Inspect 'photos' array (Twitter/FxTwitter sometimes marks GIFs under photos)
        val photos = media?.optJSONArray("photos")
        if (photos != null) {
            for (i in 0 until photos.length()) {
                val entry = photos.optJSONObject(i) ?: continue
                val cand = parseMediaEntry(entry) ?: continue
                if (cand.isGif && gifCandidate == null) gifCandidate = cand
                else if (photoCandidate == null) photoCandidate = cand
            }
        }

        // 4. Fallback search: Check if any media entry or string has a tweet_video thumbnail
        if (gifCandidate == null) {
            val rawPayload = payload.toString()
            val thumbMatch = Regex("""tweet_video_thumb/([a-zA-Z0-9_-]+)\.(?:jpg|jpeg|png)""", RegexOption.IGNORE_CASE)
                .find(rawPayload)?.groupValues?.get(1)
            if (thumbMatch != null) {
                gifCandidate = XCandidate(
                    url = "https://video.twimg.com/tweet_video/$thumbMatch.mp4",
                    isGif = true,
                    isVideo = false
                )
            }
        }

        // Prioritize animated GIF > video > photo
        return gifCandidate ?: videoCandidate ?: photoCandidate
    }

    private fun parseMediaEntry(entry: JSONObject): XCandidate? {
        val type = entry.optString("type").lowercase()
        val formats = entry.optJSONArray("formats")
        val formatsList = (0 until (formats?.length() ?: 0)).mapNotNull { formats?.optJSONObject(it) }

        // Find best H.264 MP4 candidate from formats
        val mp4Candidates = formatsList.filter { candidate ->
            val container = candidate.optString("container").lowercase()
            val codec = candidate.optString("codec").lowercase()
            val url = candidate.optString("url")
            (container == "mp4" || url.contains(".mp4", true)) &&
                codec in setOf("", "h264", "avc1") &&
                url.startsWith("https://")
        }
        val bestMp4FromFormats = mp4Candidates.maxByOrNull { it.optInt("bitrate") }?.optString("url")
            ?.takeIf { it.startsWith("https://") }

        val directUrl = entry.optString("url")
        val transcodeUrl = entry.optString("transcode_url")
        val thumbnailUrl = entry.optString("thumbnail_url")

        val isTwitterGif = type == "gif" ||
            directUrl.contains("tweet_video") ||
            thumbnailUrl.contains("tweet_video_thumb") ||
            directUrl.contains("tweet_video_thumb")

        if (isTwitterGif) {
            // If it's a Twitter GIF, resolve the actual MP4 video loop
            val thumbMatch = Regex("""tweet_video_thumb/([a-zA-Z0-9_-]+)\.(?:jpg|jpeg|png)""", RegexOption.IGNORE_CASE)
                .find(if (thumbnailUrl.isNotBlank()) thumbnailUrl else directUrl)?.groupValues?.get(1)
            val gifVideoUrl = when {
                directUrl.contains("video.twimg.com/tweet_video/") && directUrl.startsWith("https://") -> directUrl
                bestMp4FromFormats != null -> bestMp4FromFormats
                thumbMatch != null -> "https://video.twimg.com/tweet_video/$thumbMatch.mp4"
                transcodeUrl.startsWith("https://") && (transcodeUrl.endsWith(".mp4", true) || transcodeUrl.endsWith(".gif", true)) -> transcodeUrl
                directUrl.startsWith("https://") && !directUrl.contains(".jpg", true) && !directUrl.contains(".png", true) -> directUrl
                else -> null
            }
            if (gifVideoUrl != null) {
                return XCandidate(url = gifVideoUrl, isGif = true, isVideo = false)
            }
        }

        // Standard video candidate
        if (type == "video" || directUrl.contains("/vid/") || directUrl.endsWith(".mp4", true)) {
            val videoUrl = bestMp4FromFormats
                ?: transcodeUrl.takeIf { it.startsWith("https://") && it.endsWith(".mp4", true) }
                ?: directUrl.takeIf { it.startsWith("https://") && !it.contains(".m3u8", true) }
            if (videoUrl != null) {
                return XCandidate(url = videoUrl, isGif = false, isVideo = true)
            }
        }

        // Photo candidate
        if (directUrl.startsWith("https://") && !directUrl.contains(".m3u8", true)) {
            return XCandidate(url = directUrl, isGif = false, isVideo = false)
        }

        return null
    }

    private suspend fun downloadMediaFile(id: String, candidate: XCandidate): MediaItem {
        val temp = File(File(filesDir, "media").apply { mkdirs() }, "x_${id}_${System.currentTimeMillis()}.download")
        val connection = (URL(candidate.url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 12_000
            readTimeout = 30_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "Mozilla/5.0 Gif2Sticker/0.5")
        }
        try {
            val code = connection.responseCode
            if (code !in 200..299) error("Media server returned HTTP $code.")
            val contentType = connection.contentType?.substringBefore(';')?.lowercase().orEmpty()
            if (contentType.contains("mpegurl") || candidate.url.substringBefore('?').endsWith(".m3u8", true)) {
                error("This post only returned an HLS stream. A direct MP4 or GIF file is required.")
            }
            if (contentType.contains("html")) {
                error("The server returned a web page instead of media. The media may be unavailable.")
            }
            val expected = connection.contentLengthLong
            if (expected > MAX_DOWNLOAD_BYTES) error("Media exceeds the 100 MB download limit.")
            connection.inputStream.use { input ->
                temp.outputStream().use { output ->
                    val buffer = ByteArray(32 * 1024)
                    var total = 0L
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        total += read
                        if (total > MAX_DOWNLOAD_BYTES) error("Media exceeds the 100 MB download limit.")
                        output.write(buffer, 0, read)
                    }
                }
            }
            require(temp.length() > 128L) { "The media download was empty or incomplete." }
            val detected = detectMediaMime(temp)
            val finalMime = when {
                detected != null -> detected
                candidate.isGif -> "video/mp4"
                contentType == "image/gif" -> "image/gif"
                contentType.startsWith("video/") -> contentType
                contentType.startsWith("image/") -> contentType
                else -> "video/mp4"
            }
            val actualExt = when (finalMime) {
                "image/gif" -> "gif"
                "image/webp" -> "webp"
                "image/jpeg" -> "jpg"
                "image/png" -> "png"
                "video/webm" -> "webm"
                else -> "mp4"
            }
            val target = File(temp.parentFile, "x_${id}_${System.currentTimeMillis()}.$actualExt")
            if (!temp.renameTo(target)) {
                temp.copyTo(target, overwrite = true)
                temp.delete()
            }
            val displayName = when {
                candidate.isGif -> "X GIF $id"
                candidate.isVideo -> "X video $id"
                else -> "X post $id"
            }
            val item = MediaItem(displayName, target.absolutePath, finalMime, target.length())
            withContext(Dispatchers.Main) { saveMedia(loadMedia().reversed() + item) }
            return item
        } catch (error: Exception) {
            temp.delete()
            throw error
        } finally {
            connection.disconnect()
        }
    }

    private suspend fun convertToSticker(item: MediaItem): StickerItem = withContext(Dispatchers.IO) {
        val output = File(File(filesDir, "stickers").apply { mkdirs() }, "sticker_${System.nanoTime()}.webp")
        AnimatedStickerEngine.encode(this@MainActivity, File(item.path), item.mimeType, output)
        val sticker = StickerItem(item.name, output.absolutePath, output.length())
        withContext(Dispatchers.Main) { saveStickers(loadStickers().reversed() + sticker) }
        sticker
    }

    private fun addToWhatsApp() {
        val stickerCount = loadStickers().size
        if (stickerCount < 3) {
            Toast.makeText(this, "Create at least 3 animated stickers first.", Toast.LENGTH_LONG).show()
            return
        }
        val base = Intent("com.whatsapp.intent.action.ENABLE_STICKER_PACK").apply {
            putExtra("sticker_pack_id", "personal_library")
            putExtra("sticker_pack_authority", "$packageName.stickercontentprovider")
            putExtra("sticker_pack_name", "My Stickers")
        }
        val targets = listOf("com.whatsapp", "com.whatsapp.w4b")
        for (target in targets) {
            val intent = Intent(base).setPackage(target)
            if (intent.resolveActivity(packageManager) != null) {
                try {
                    startActivityForResult(intent, REQUEST_ADD_STICKER_PACK)
                    return
                } catch (error: Exception) {
                    android.util.Log.e("Gif2Sticker", "Could not open sticker import in $target", error)
                }
            }
        }
        Toast.makeText(this, "WhatsApp was not found or does not support sticker import. Update WhatsApp and try again.", Toast.LENGTH_LONG).show()
    }

    @Deprecated("WhatsApp sticker import uses an activity result.")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != REQUEST_ADD_STICKER_PACK) return
        val validationError = data?.getStringExtra("validation_error")
        when {
            validationError != null -> {
                android.util.Log.e("Gif2Sticker", "WhatsApp rejected sticker pack: $validationError")
                Toast.makeText(this, "WhatsApp rejected this pack: $validationError", Toast.LENGTH_LONG).show()
            }
            data?.getBooleanExtra("add_successful", false) == true || data?.getBooleanExtra("already_added", false) == true ->
                Toast.makeText(this, "My Stickers is available in WhatsApp.", Toast.LENGTH_LONG).show()
            else -> Toast.makeText(this, "WhatsApp import was cancelled or not completed.", Toast.LENGTH_LONG).show()
        }
    }
    private fun deleteMedia(item: MediaItem) {
        File(item.path).delete()
        saveMedia(loadMedia().filterNot { it.path == item.path }.reversed())
    }

    private fun deleteSticker(item: StickerItem) {
        File(item.path).delete()
        saveStickers(loadStickers().filterNot { it.path == item.path }.reversed())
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
    downloadX: suspend (String) -> MediaItem,
    convert: suspend (MediaItem) -> StickerItem,
    deleteMedia: (MediaItem) -> Unit,
    deleteSticker: (StickerItem) -> Unit,
    shareSticker: (StickerItem) -> Unit,
    addToWhatsApp: () -> Unit
) {
    var tab by remember { mutableStateOf(0) }
    val media = remember { mutableStateListOf<MediaItem>() }
    val stickers = remember { mutableStateListOf<StickerItem>() }
    var xUrl by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("Paste a public X post link or import media from your device.") }
    var busy by remember { mutableStateOf(false) }
    var previewSticker by remember { mutableStateOf<StickerItem?>(null) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    LaunchedEffect(Unit) { media.addAll(loadMedia()); stickers.addAll(loadStickers()) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) runCatching { importMedia(uri) }
            .onSuccess { media.clear(); media.addAll(loadMedia()); message = "Imported ${it.name}" }
            .onFailure { message = it.message ?: "Import failed." }
    }

    Scaffold(
        topBar = {
            Row(Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                androidx.compose.foundation.Image(
                    painter = androidx.compose.ui.res.painterResource(com.rahilanwar.gif2sticker.R.drawable.ic_logo),
                    contentDescription = "Gif2Sticker logo", modifier = Modifier.size(42.dp)
                )
                Spacer(Modifier.width(12.dp))
                Column {
                    Text("Gif2Sticker", style = MaterialTheme.typography.headlineSmall)
                    Text("Make it a sticker.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
        Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (tab == 0) {
                Text("Create a sticker", style = MaterialTheme.typography.headlineSmall)
                Text("Turn a post or media file into an animated WhatsApp sticker.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("Download from X", style = MaterialTheme.typography.titleLarge)
                OutlinedTextField(
                    value = xUrl, onValueChange = { xUrl = it }, modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("Paste X post link") }, singleLine = true,
                    shape = MaterialTheme.shapes.large,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    trailingIcon = {
                        if (xUrl.isNotEmpty()) IconButton(onClick = {
                            xUrl = ""
                            message = "Link cleared. Paste another X post link."
                        }) { Icon(Icons.Default.Close, contentDescription = "Clear X link") }
                    }
                )
                Button(
                    enabled = !busy && xUrl.isNotBlank(),
                    onClick = {
                        scope.launch {
                            busy = true
                            message = "Finding media in the X post…"
                            runCatching { downloadX(xUrl) }
                                .onSuccess { media.clear(); media.addAll(loadMedia()); xUrl = ""; message = "Downloaded ${it.name}. Convert it below." }
                                .onFailure { message = it.message ?: "X download failed." }
                            busy = false
                        }
                    }, modifier = Modifier.fillMaxWidth()
                ) { Text(if (busy) "Working…" else "Download media") }
                Text(message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                HorizontalDivider()
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Your media", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    TextButton(onClick = { picker.launch(arrayOf("image/*", "video/*")) }) { Icon(Icons.Default.Add, null); Text("Import") }
                }
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(media, key = { it.path }) { item ->
                        Card {
                            Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(item.name, maxLines = 1, style = MaterialTheme.typography.titleSmall)
                                    Text(formatBytes(item.size), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                TextButton(enabled = !busy, onClick = {
                                    scope.launch {
                                        busy = true
                                        message = "Encoding animated WebP…"
                                        runCatching { convert(item) }
                                            .onSuccess { stickers.clear(); stickers.addAll(loadStickers()); message = "Animated sticker saved to your library." }
                                            .onFailure { message = it.message ?: "Conversion failed." }
                                        busy = false
                                    }
                                }) { Text("Make sticker") }
                                IconButton(onClick = { deleteMedia(item); media.remove(item) }) { Icon(Icons.Default.Delete, "Delete source") }
                            }
                        }
                    }
                }
            } else {
                Text("My stickers", style = MaterialTheme.typography.titleLarge)
                Text("${stickers.size} saved on this device", color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("WhatsApp imports stickers through a pack. Add at least 3 stickers, then use the button below. Export shares the WebP file separately.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Button(onClick = addToWhatsApp, enabled = stickers.size >= 3, modifier = Modifier.fillMaxWidth()) {
                    Text(if (stickers.size >= 3) "Add pack to WhatsApp" else "Create 3 stickers to enable WhatsApp")
                }
                Card(
                    modifier = Modifier.fillMaxWidth().clickable {
                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://whatsapp.com/channel/0029VbEV7ekADTOF6Zf64j1L"))) }
                            .onFailure { Toast.makeText(context, "Could not open WhatsApp channel.", Toast.LENGTH_SHORT).show() }
                    },
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                ) {
                    Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Share, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp))
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Sticker community", style = MaterialTheme.typography.titleSmall)
                            Text("Join our WhatsApp channel for sticker updates and packs.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        TextButton(onClick = {
                            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://whatsapp.com/channel/0029VbEV7ekADTOF6Zf64j1L"))) }
                                .onFailure { Toast.makeText(context, "Could not open WhatsApp channel.", Toast.LENGTH_SHORT).show() }
                        }) { Text("Join") }
                    }
                }
                if (stickers.isEmpty()) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("Your sticker library is empty.") }
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(stickers, key = { it.path }) { item ->
                            Card {
                                Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text(item.name, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                                        Text("${formatBytes(item.size)} • Animated WebP • 512 × 512", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    IconButton(onClick = { previewSticker = item }) { Icon(Icons.Default.Visibility, "Preview animated sticker") }
                                    IconButton(onClick = { shareSticker(item) }) { Icon(Icons.Default.Share, "Export WebP file") }
                                    IconButton(onClick = { deleteSticker(item); stickers.remove(item) }) { Icon(Icons.Default.Delete, "Delete sticker") }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    previewSticker?.let { item ->
        AnimatedStickerPreviewDialog(file = File(item.path), title = item.name, onDismiss = { previewSticker = null })
    }
}

@Composable
private fun AnimatedStickerPreviewDialog(file: File, title: String, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val imageView = remember(file.absolutePath) {
        ImageView(context).apply {
            adjustViewBounds = true
            scaleType = ImageView.ScaleType.FIT_CENTER
            setBackgroundColor(android.graphics.Color.TRANSPARENT)
        }
    }
    DisposableEffect(file.absolutePath) {
        try {
            if (Build.VERSION.SDK_INT >= 28) {
                val drawable = ImageDecoder.decodeDrawable(ImageDecoder.createSource(file))
                imageView.setImageDrawable(drawable)
                (drawable as? AnimatedImageDrawable)?.start()
            } else {
                imageView.setImageBitmap(BitmapFactory.decodeFile(file.absolutePath))
            }
        } catch (error: Exception) {
            android.util.Log.e("Gif2Sticker", "Sticker preview failed", error)
        }
        onDispose {
            (imageView.drawable as? AnimatedImageDrawable)?.stop()
            imageView.setImageDrawable(null)
        }
    }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier = Modifier.fillMaxWidth(0.88f),
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1)
                AndroidView(
                    factory = { imageView },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 220.dp, max = 360.dp)
                )
                Text("Animated WebP • 512 × 512", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                TextButton(onClick = onDismiss) { Text("Close") }
            }
        }
    }
}

private fun detectMediaMime(file: File): String? {
    val header = ByteArray(16)
    val count = file.inputStream().use { it.read(header) }
    if (count >= 6 && String(header, 0, 6, Charsets.US_ASCII) in listOf("GIF87a", "GIF89a")) return "image/gif"
    if (count >= 8 && header.take(8).map { it.toInt() and 0xff } == listOf(137, 80, 78, 71, 13, 10, 26, 10)) return "image/png"
    if (count >= 3 && header[0] == 0xff.toByte() && header[1] == 0xd8.toByte() && header[2] == 0xff.toByte()) return "image/jpeg"
    if (count >= 12 && String(header, 0, 4, Charsets.US_ASCII) == "RIFF" && String(header, 8, 4, Charsets.US_ASCII) == "WEBP") return "image/webp"
    if (count >= 8 && String(header, 4, 4, Charsets.US_ASCII) == "ftyp") return "video/mp4"
    if (count >= 4 && header[0] == 0x1a.toByte() && header[1] == 0x45.toByte() && header[2] == 0xdf.toByte() && header[3] == 0xa3.toByte()) return "video/webm"
    return null
}

private fun guessMime(path: String): String = when (File(path).extension.lowercase()) {
    "gif" -> "image/gif"
    "webp" -> "image/webp"
    "png" -> "image/png"
    "jpg", "jpeg" -> "image/jpeg"
    "mp4", "m4v", "mov" -> "video/mp4"
    "webm" -> "video/webm"
    "3gp" -> "video/3gpp"
    else -> "application/octet-stream"
}

private fun formatBytes(bytes: Long): String {
    if (bytes < 1024) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024) return "${DecimalFormat("0.0").format(kb)} KB"
    return "${DecimalFormat("0.0").format(kb / 1024.0)} MB"
}
