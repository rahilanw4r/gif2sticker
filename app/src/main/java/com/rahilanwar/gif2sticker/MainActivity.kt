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
import android.media.MediaExtractor
import android.media.MediaFormat
import android.widget.ImageView
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Share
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
data class StickerItem(val name: String, val path: String, val size: Long, val animated: Boolean = true)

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
                        importMedia = { uris -> copyImportedMedia(uris) },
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
        items.forEach { array.put(JSONObject().put("name", it.name).put("path", it.path).put("animated", it.animated)) }
        preferences.edit().putString("stickers", array.toString()).apply()
        // Notify WhatsApp that the local sticker library has changed.
        val base = Uri.parse("content://$packageName.stickercontentprovider")
        contentResolver.notifyChange(base.buildUpon().appendPath("metadata").build(), null)
        contentResolver.notifyChange(base.buildUpon().appendPath("stickers").appendPath("animated_library").build(), null)
        contentResolver.notifyChange(base.buildUpon().appendPath("stickers").appendPath("static_library").build(), null)
    }

    private fun loadMedia(): List<MediaItem> = readItems("media_items").mapNotNull {
        val path = it.optString("path")
        val file = File(path)
        if (file.isFile) MediaItem(it.optString("name"), path, it.optString("mime", guessMime(path)), file.length()) else null
    }.reversed()

    private fun loadStickers(): List<StickerItem> = readItems("stickers").mapNotNull {
        val path = it.optString("path")
        val file = File(path)
        if (file.isFile) StickerItem(it.optString("name"), path, file.length(), it.optBoolean("animated", true)) else null
    }.reversed()

    private fun copyImportedMedia(uris: List<Uri>): List<MediaItem> {
        val imported = ArrayList<MediaItem>()
        val errors = ArrayList<String>()
        uris.forEach { uri ->
            runCatching { copyImportedMedia(uri) }
                .onSuccess { imported += it }
                .onFailure { errors += (it.message ?: "Import failed") }
        }
        if (imported.isEmpty() && errors.isNotEmpty()) error(errors.first())
        return imported
    }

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
        val target = File(File(filesDir, "media").apply { mkdirs() }, "source_${System.nanoTime()}.$ext")
        try {
            contentResolver.openInputStream(uri)?.use { input ->
                target.outputStream().use { output ->
                    val buffer = ByteArray(32 * 1024)
                    var total = 0L
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        total += read
                        require(total <= MAX_DOWNLOAD_BYTES) { "Media exceeds the 100 MB import limit." }
                        output.write(buffer, 0, read)
                    }
                }
            } ?: error("Could not read this file.")
            require(target.length() > 0L) { "The selected file is empty." }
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

    private suspend fun downloadXMedia(postUrl: String): List<MediaItem> = withContext(Dispatchers.IO) {
        val id = Regex("""(?:status|statuses)/(\d+)""", RegexOption.IGNORE_CASE)
            .find(postUrl.trim())?.groupValues?.get(1)
            ?: error("Paste a valid public X post URL.")

        suspend fun downloadFromPayload(payload: JSONObject): List<MediaItem> {
            val candidates = XMediaResolver.resolve(payload)
            if (candidates.isEmpty()) error("This API response contains no downloadable media URLs.")
            val downloaded = ArrayList<MediaItem>()
            var lastError: Throwable? = null
            var fileIndex = 0
            candidates.groupBy { it.mediaGroup }.values.forEach { variants ->
                for (candidate in variants) {
                    try {
                        downloaded += downloadMediaFile(id, candidate, fileIndex)
                        fileIndex++
                        break
                    } catch (error: Exception) {
                        lastError = error
                    }
                }
            }
            if (downloaded.isEmpty()) {
                throw IllegalStateException(
                    lastError?.message ?: "Every media URL returned by this service failed validation.",
                    lastError
                )
            }
            return downloaded
        }

        // First use FxTwitter. Crucially, a non-empty metadata response is
        // not considered success: the actual media file must also download
        // and pass MediaExtractor validation.
        var fxError: Exception? = null
        try {
            return@withContext downloadFromPayload(fetchXPostPayload(id))
        } catch (error: Exception) {
            fxError = error
        }

        // Independent fallback is attempted after a real CDN/download failure,
        // not merely when the first API returns an empty media array.
        try {
            val vxPayload = fetchVxPostPayload(postUrl, id)
            return@withContext downloadFromPayload(vxPayload)
        } catch (vxError: Exception) {
            throw IllegalStateException(
                "X media download failed through both media providers. FxTwitter: ${fxError?.message ?: "unavailable"}. VXTwitter: ${vxError.message ?: "unavailable"}.",
                vxError
            )
        }
    }

    private fun fetchXPostPayload(id: String): JSONObject {
        val endpoints = listOf(
            "https://api.fxtwitter.com/2/status/$id",
            "https://api.fxtwitter.com/status/$id"
        )
        var lastError: Exception? = null
        for (endpoint in endpoints) {
            var connection: HttpURLConnection? = null
            try {
                connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 12_000
                    readTimeout = 18_000
                    setRequestProperty("User-Agent", "Gif2Sticker-Android/0.6")
                    setRequestProperty("Accept", "application/json")
                }
                val code = connection.responseCode
                val contentType = connection.contentType?.substringBefore(';')?.lowercase().orEmpty()
                val stream = if (code in 200..299) connection.inputStream else connection.errorStream
                val body = stream?.bufferedReader()?.use { reader ->
                    val result = StringBuilder()
                    val buffer = CharArray(8 * 1024)
                    while (true) {
                        val count = reader.read(buffer)
                        if (count < 0) break
                        require(result.length + count <= 2 * 1024 * 1024) {
                            "X lookup response is unexpectedly large. Try again later."
                        }
                        result.append(buffer, 0, count)
                    }
                    result.toString()
                }.orEmpty()
                if (code in 200..299 && body.isNotBlank()) {
                    if (!contentType.contains("json") && !body.trimStart().startsWith("{")) {
                        lastError = IllegalStateException("X lookup returned a non-JSON response (HTTP $code, $contentType).")
                        continue
                    }
                    val json = JSONObject(body)
                    val apiCode = json.optInt("code", code)
                    if (apiCode !in 200..299) {
                        lastError = IllegalStateException("FxTwitter API returned code $apiCode: ${json.optString("message", "post unavailable")}.")
                        continue
                    }
                    if (XMediaResolver.resolve(json).isNotEmpty()) return json
                    lastError = IllegalStateException("X post was found, but its response contains no downloadable media variants.")
                } else {
                    lastError = IllegalStateException("X media lookup returned HTTP $code (${contentType.ifBlank { "unknown content type" }}).")
                }
            } catch (error: Exception) {
                lastError = error
            } finally {
                connection?.disconnect()
            }
        }
        throw lastError ?: IllegalStateException("X lookup failed. The post may be private, deleted, or unavailable.")
    }

    private fun fetchVxPostPayload(postUrl: String, id: String): JSONObject {
        val handle = Regex(
            """(?:https?://)?(?:www\.)?(?:x\.com|twitter\.com)/([A-Za-z0-9_]{1,15})/status/$id""",
            RegexOption.IGNORE_CASE
        ).find(postUrl.trim())?.groupValues?.get(1)
        val endpoints = buildList {
            if (!handle.isNullOrBlank()) add("https://api.vxtwitter.com/$handle/status/$id")
            add("https://api.vxtwitter.com/i/status/$id")
        }.distinct()
        var lastError: Exception? = null
        for (endpoint in endpoints) {
            var connection: HttpURLConnection? = null
            try {
                connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 8_000
                    readTimeout = 12_000
                    setRequestProperty("User-Agent", "Gif2Sticker-Android/0.6")
                    setRequestProperty("Accept", "application/json")
                }
                val code = connection.responseCode
                val contentType = connection.contentType?.substringBefore(';')?.lowercase().orEmpty()
                val stream = if (code in 200..299) connection.inputStream else connection.errorStream
                val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
                if (code !in 200..299 || body.isBlank()) {
                    lastError = IllegalStateException("VXTwitter returned HTTP $code.")
                    continue
                }
                if (!contentType.contains("json") && !body.trimStart().startsWith("{")) {
                    lastError = IllegalStateException("VXTwitter returned a non-JSON response.")
                    continue
                }
                val json = JSONObject(body)
                if (XMediaResolver.resolve(json).isNotEmpty()) return json
                lastError = IllegalStateException("VXTwitter returned no downloadable media URLs.")
            } catch (error: Exception) {
                lastError = error
            } finally {
                connection?.disconnect()
            }
        }
        throw lastError ?: IllegalStateException("VXTwitter could not resolve this post.")
    }

    private suspend fun downloadMediaFile(id: String, candidate: XMediaCandidate, mediaIndex: Int): MediaItem {
        val temp = File(File(filesDir, "media").apply { mkdirs() }, "x_${id}_${mediaIndex}_${System.nanoTime()}.download")
        var target: File? = null
        val connection = (URL(candidate.url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 45_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/120.0.0.0 Mobile Safari/537.36")
            setRequestProperty("Accept", "video/mp4,video/*;q=0.9,image/*;q=0.7,*/*;q=0.5")
            setRequestProperty("Accept-Encoding", "identity")
            setRequestProperty("Referer", "https://x.com/")
        }
        try {
            val code = connection.responseCode
            if (code !in 200..299) error("Media server returned HTTP $code.")
            val contentType = connection.contentType?.substringBefore(';')?.lowercase().orEmpty()
            val contentRange = connection.getHeaderField("Content-Range").orEmpty()
            // Never save an unexpected partial CDN response as a complete video.
            if (code == HttpURLConnection.HTTP_PARTIAL) {
                val match = Regex("""bytes\s+(\d+)-(\d+)/(\d+)""", RegexOption.IGNORE_CASE).find(contentRange)
                val start = match?.groupValues?.get(1)?.toLongOrNull()
                val end = match?.groupValues?.get(2)?.toLongOrNull()
                val total = match?.groupValues?.get(3)?.toLongOrNull()
                if (start != 0L || end == null || total == null || end != total - 1L) {
                    error("The media server returned an incomplete HTTP 206 range ($contentRange), not a complete video.")
                }
            }
            if (contentType.contains("mpegurl") || candidate.url.substringBefore('?').endsWith(".m3u8", true)) {
                error("This post only returned an HLS stream. A direct MP4 or GIF file is required.")
            }
            if (contentType.contains("html") || contentType.contains("json") ||
                contentType.startsWith("text/") || contentType.contains("xml")) {
                error("The media server returned $contentType instead of a video/image. The X media URL may have expired or been blocked.")
            }
            val expected = connection.contentLengthLong
            if (expected > MAX_DOWNLOAD_BYTES) error("Media exceeds the 100 MB download limit.")
            if (expected in 1L..128L) error("The media server returned only $expected bytes; this is not a valid media file.")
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
            require(temp.length() > 512L) {
                "The media server returned only ${temp.length()} bytes. It may have returned an error response instead of the GIF."
            }
            if (expected > 0L && temp.length() != expected) {
                error("Incomplete media download: received ${temp.length()} of $expected bytes.")
            }
            val detected = detectMediaMime(temp)
            val finalMime = when {
                detected != null -> detected
                candidate.isGif || candidate.isVideo ->
                    error("Downloaded X media is not a valid MP4/WebM file (HTTP $code, $contentType, ${temp.length()} bytes).")
                contentType.startsWith("image/") ->
                    error("Downloaded image has an unsupported or invalid file signature ($contentType).")
                else -> error("Downloaded response is not a recognized image or video ($contentType).")
            }
            if ((candidate.isGif || candidate.isVideo) && finalMime !in setOf("video/mp4", "video/webm")) {
                error("X returned ${finalMime}, but this post requires a playable MP4/WebM video.")
            }
            // An MP4 ftyp header alone does not prove that the file contains
            // playable video. X/CDN error or placeholder responses can still
            // pass signature detection while exposing zero tracks. Validate
            // the actual container before adding it to the user's library.
            if (candidate.isGif || candidate.isVideo) {
                validateDownloadedVideo(temp, "HTTP $code; type=${contentType.ifBlank { "unknown" }}; finalHost=${runCatching { connection.url.host }.getOrDefault("unknown")}; contentRange=${contentRange.ifBlank { "none" }}")
            }
            val actualExt = when (finalMime) {
                "image/gif" -> "gif"
                "image/webp" -> "webp"
                "image/jpeg" -> "jpg"
                "image/png" -> "png"
                "video/webm" -> "webm"
                else -> "mp4"
            }
            val targetFile = File(temp.parentFile, "x_${id}_${mediaIndex}_${System.nanoTime()}.$actualExt")
            target = targetFile
            if (!temp.renameTo(targetFile)) {
                temp.copyTo(targetFile, overwrite = true)
                temp.delete()
            }
            val displayName = when {
                candidate.isGif -> "X GIF $id ${mediaIndex + 1}"
                candidate.isVideo -> "X video $id ${mediaIndex + 1}"
                else -> "X photo $id ${mediaIndex + 1}"
            }
            val item = MediaItem(displayName, targetFile.absolutePath, finalMime, targetFile.length())
            withContext(Dispatchers.Main) { saveMedia(loadMedia().reversed() + item) }
            return item
        } catch (error: Exception) {
            temp.delete()
            target?.delete()
            throw error
        } finally {
            connection.disconnect()
        }
    }

    private fun validateDownloadedVideo(file: File, responseInfo: String = "response details unavailable") {
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(file.absolutePath)
            var videoTrack = -1
            var videoMime = ""
            val trackDetails = ArrayList<String>()
            for (index in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(index)
                val mime = format.getString(MediaFormat.KEY_MIME).orEmpty()
                val durationUs = runCatching {
                    if (format.containsKey(MediaFormat.KEY_DURATION)) format.getLong(MediaFormat.KEY_DURATION) else -1L
                }.getOrDefault(-1L)
                trackDetails += "track$index=$mime durationUs=$durationUs"
                if (mime.startsWith("video/")) {
                    videoTrack = index
                    videoMime = mime
                }
            }
            require(videoTrack >= 0) {
                val signature = runCatching {
                    file.inputStream().use { input ->
                        val bytes = ByteArray(16)
                        val count = input.read(bytes)
                        bytes.take(count.coerceAtLeast(0)).joinToString(" ") { "%02X".format(it) }
                    }
                }.getOrDefault("unavailable")
                val boxes = inspectMp4TopLevelBoxes(file)
                "Downloaded response has no readable video track (${file.length()} bytes). " +
                    "Extractor tracks: ${extractor.trackCount} [${trackDetails.joinToString("; ").ifBlank { "none" }}]. " +
                    "Response: $responseInfo. Signature: $signature. MP4 boxes: $boxes. No broken item was saved."
            }
            val format = extractor.getTrackFormat(videoTrack)
            extractor.selectTrack(videoTrack)
            val advertisedBuffer = runCatching {
                if (format.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE))
                    format.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE).toLong() else 0L
            }.getOrDefault(0L)
            val bufferSize = advertisedBuffer.coerceIn(64L * 1024L, 8L * 1024L * 1024L).toInt()
            val sample = java.nio.ByteBuffer.allocateDirect(bufferSize)
            val sampleSize = extractor.readSampleData(sample, 0)
            require(sampleSize > 0) {
                "X returned a video container with a $videoMime track but no video frames. No broken item was saved."
            }
        } catch (error: IllegalArgumentException) {
            throw error
        } catch (error: Exception) {
            throw IllegalArgumentException(
                "The downloaded X file is not a readable video container (${file.length()} bytes): ${error.message ?: error.javaClass.simpleName}. No broken item was saved.",
                error
            )
        } finally {
            extractor.release()
        }
    }

    /** Reads MP4 top-level box headers for diagnostics without loading the file into memory. */
    private fun inspectMp4TopLevelBoxes(file: File): String = runCatching {
        java.io.RandomAccessFile(file, "r").use { raf ->
            val output = ArrayList<String>()
            val containerTypes = setOf("moov", "trak", "mdia", "minf", "stbl", "edts", "dinf", "mvex")
            fun scan(start: Long, end: Long, depth: Int) {
                if (depth > 6 || output.size >= 80) return
                var position = start
                while (position + 8L <= end && output.size < 80) {
                    raf.seek(position)
                    val size32 = raf.readInt().toLong() and 0xffffffffL
                    val typeBytes = ByteArray(4)
                    raf.readFully(typeBytes)
                    val type = String(typeBytes, Charsets.US_ASCII)
                    val headerSize: Long
                    val boxSize: Long
                    if (size32 == 1L && position + 16L <= end) {
                        boxSize = raf.readLong()
                        headerSize = 16L
                    } else {
                        headerSize = 8L
                        boxSize = if (size32 == 0L) end - position else size32
                    }
                    if (boxSize < headerSize || position + boxSize > end) {
                        output += "${"  ".repeat(depth)}$type(invalid-size:$boxSize)"
                        break
                    }
                    val payloadStart = position + headerSize
                    val boxEnd = position + boxSize
                    val detail = when (type) {
                        "hdlr" -> runCatching {
                            raf.seek(payloadStart + 8L)
                            val handler = ByteArray(4)
                            raf.readFully(handler)
                            " handler=" + String(handler, Charsets.US_ASCII)
                        }.getOrDefault(" handler=unreadable")
                        "stsd" -> runCatching {
                            raf.seek(payloadStart + 8L)
                            val entrySize = raf.readInt().toLong() and 0xffffffffL
                            val entryType = ByteArray(4)
                            raf.readFully(entryType)
                            " sampleEntry=" + String(entryType, Charsets.US_ASCII) + " size=" + entrySize
                        }.getOrDefault(" sampleEntry=unreadable")
                        else -> ""
                    }
                    output += "  ".repeat(depth) + type + ":" + boxSize + detail
                    if (type in containerTypes) {
                        // FullBox containers have a version/flags prefix before children.
                        val childStart = if (type in setOf("meta")) payloadStart + 4L else payloadStart
                        if (childStart < boxEnd) scan(childStart, boxEnd, depth + 1)
                    }
                    position = boxEnd
                }
            }
            scan(0L, raf.length(), 0)
            output.joinToString(" | ").ifBlank { "no MP4 boxes" }
        }
    }.getOrDefault("unreadable")

    private suspend fun convertToSticker(item: MediaItem): StickerItem = withContext(Dispatchers.IO) {
        val output = File(File(filesDir, "stickers").apply { mkdirs() }, "sticker_${System.nanoTime()}.webp")
        val animated = item.mimeType.equals("image/gif", true) || item.mimeType.startsWith("video/", true) || File(item.path).extension.lowercase() in setOf("gif", "mp4", "webm", "m4v", "3gp", "mov")
        if (animated) AnimatedStickerEngine.encode(this@MainActivity, File(item.path), item.mimeType, output) else AnimatedStickerEngine.encodeStatic(File(item.path), output)
        val sticker = StickerItem(item.name, output.absolutePath, output.length(), animated)
        withContext(Dispatchers.Main) { saveStickers(loadStickers().reversed() + sticker) }
        sticker
    }

    private fun addToWhatsApp(animated: Boolean) {
        val packId = if (animated) "animated_library" else "static_library"
        val packName = if (animated) "My Animated Stickers" else "My Photo Stickers"
        val stickerCount = loadStickers().count { it.animated == animated }
        if (stickerCount < 3) {
            Toast.makeText(this, "Create at least 3 stickers for this pack first.", Toast.LENGTH_LONG).show()
            return
        }
        val base = Intent("com.whatsapp.intent.action.ENABLE_STICKER_PACK").apply {
            putExtra("sticker_pack_id", packId)
            putExtra("sticker_pack_authority", "$packageName.stickercontentprovider")
            putExtra("sticker_pack_name", packName)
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
    importMedia: (List<Uri>) -> List<MediaItem>,
    downloadX: suspend (String) -> List<MediaItem>,
    convert: suspend (MediaItem) -> StickerItem,
    deleteMedia: (MediaItem) -> Unit,
    deleteSticker: (StickerItem) -> Unit,
    shareSticker: (StickerItem) -> Unit,
    addToWhatsApp: (Boolean) -> Unit
) {
    var tab by remember { mutableStateOf(0) }
    val media = remember { mutableStateListOf<MediaItem>() }
    val stickers = remember { mutableStateListOf<StickerItem>() }
    var xUrl by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("Paste a public X post link or import media from your device.") }
    var busy by remember { mutableStateOf(false) }
    var previewSticker by remember { mutableStateOf<StickerItem?>(null) }
    var showAbout by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    LaunchedEffect(Unit) { media.addAll(loadMedia()); stickers.addAll(loadStickers()) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) {
            runCatching { importMedia(uris) }
                .onSuccess { imported ->
                    media.clear()
                    media.addAll(loadMedia())
                    message = "Imported ${imported.size} file(s). Select Convert all to create stickers."
                }
                .onFailure { message = it.message ?: "Import failed." }
        }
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
                Spacer(Modifier.weight(1f))
                IconButton(onClick = { showAbout = true }) {
                    Text("ⓘ", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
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
                Text("Turn X posts, GIFs, videos and photos into WhatsApp stickers.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.extraLarge,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f))
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("Download from X", style = MaterialTheme.typography.titleLarge)
                        OutlinedTextField(
                            value = xUrl, onValueChange = { xUrl = it }, modifier = Modifier.fillMaxWidth(),
                            placeholder = { Text("Paste X post link") }, singleLine = true,
                            leadingIcon = { Text("𝕏", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(start = 6.dp)) },
                            shape = MaterialTheme.shapes.large,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                            trailingIcon = {
                                if (xUrl.isNotEmpty()) IconButton(onClick = {
                                    xUrl = ""
                                    message = "Link cleared. Paste another X post link."
                                }) { Icon(Icons.Default.Close, contentDescription = "Clear X link") }
                                else IconButton(onClick = {
                                    val pasted = clipboard.getText()?.text.orEmpty()
                                    if (pasted.isNotBlank()) { xUrl = pasted.trim(); message = "Link pasted. Ready to download." }
                                    else Toast.makeText(context, "Clipboard is empty.", Toast.LENGTH_SHORT).show()
                                }) { Text("▣", style = MaterialTheme.typography.headlineSmall) }
                            }
                        )
                        Button(
                            enabled = !busy && xUrl.isNotBlank(),
                            onClick = {
                                scope.launch {
                                    busy = true
                                    message = "Finding media in the X post…"
                                    runCatching { downloadX(xUrl) }
                                        .onSuccess { downloaded ->
                                            media.clear()
                                            media.addAll(loadMedia())
                                            xUrl = ""
                                            message = "Downloaded ${downloaded.size} media item(s). Convert them below."
                                        }
                                        .onFailure { message = it.message ?: "X download failed." }
                                    busy = false
                                }
                            }, modifier = Modifier.fillMaxWidth().height(52.dp),
                            shape = MaterialTheme.shapes.large
                        ) { Text(if (busy) "Working…" else "Download media") }
                    }
                }
                if (message != "Paste a public X post link or import media from your device.") {
                    val isError = listOf("failed", "invalid", "unsupported", "could not", "no downloadable", "error").any { message.contains(it, true) }
                    Card(colors = CardDefaults.cardColors(containerColor = if (isError) MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f) else MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.35f))) {
                        Text(message, Modifier.padding(12.dp), style = MaterialTheme.typography.bodySmall, color = if (isError) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSecondaryContainer)
                    }
                }
                HorizontalDivider()
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Your media", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    TextButton(onClick = { picker.launch(arrayOf("image/*", "video/*")) }) { Icon(Icons.Default.Add, null); Text("Import multiple") }
                }
                if (media.size > 1) {
                    Button(
                        enabled = !busy,
                        onClick = {
                            scope.launch {
                                busy = true
                                var completed = 0
                                var failed = 0
                                media.toList().forEach { item ->
                                    message = "Creating stickers… ${completed + failed + 1}/${media.size}"
                                    runCatching { convert(item) }
                                        .onSuccess { completed++ }
                                        .onFailure { failed++ }
                                }
                                stickers.clear()
                                stickers.addAll(loadStickers())
                                message = if (failed == 0) "Created $completed stickers." else "Created $completed stickers; $failed failed."
                                busy = false
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Convert all (${media.size})") }
                }
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(media, key = { it.path }) { item ->
                        Card {
                            Row(Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                val thumbnail = remember(item.path) { loadMediaThumbnail(item.path) }
                                if (thumbnail != null) {
                                    Image(thumbnail.asImageBitmap(), contentDescription = item.name, modifier = Modifier.size(68.dp), contentScale = ContentScale.Crop)
                                } else {
                                    Box(Modifier.size(68.dp), contentAlignment = Alignment.Center) { Text(if (item.mimeType.startsWith("video/")) "▶" else "▧", style = MaterialTheme.typography.headlineMedium) }
                                }
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(item.name, maxLines = 1, style = MaterialTheme.typography.titleSmall)
                                    Text(formatBytes(item.size), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                TextButton(enabled = !busy, onClick = {
                                    scope.launch {
                                        busy = true
                                        message = "Encoding animated WebP…"
                                        runCatching { convert(item) }
                                            .onSuccess { stickers.clear(); stickers.addAll(loadStickers()); message = if (it.animated) "Animated sticker saved to your library." else "Photo sticker saved to your library." }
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
                val animatedCount = stickers.count { it.animated }
                val staticCount = stickers.count { !it.animated }
                Button(onClick = { addToWhatsApp(true) }, enabled = animatedCount >= 3, modifier = Modifier.fillMaxWidth()) {
                    Text("Add animated pack ($animatedCount/3)")
                }
                OutlinedButton(onClick = { addToWhatsApp(false) }, enabled = staticCount >= 3, modifier = Modifier.fillMaxWidth()) {
                    Text("Add photo pack ($staticCount/3)")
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
                    }
                }
                if (stickers.isEmpty()) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("Your sticker library is empty.") }
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(stickers, key = { it.path }) { item ->
                            Card {
                                Row(Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                    val thumbnail = remember(item.path) { loadMediaThumbnail(item.path) }
                                    if (thumbnail != null) {
                                        Image(thumbnail.asImageBitmap(), contentDescription = item.name, modifier = Modifier.size(68.dp), contentScale = ContentScale.Crop)
                                    } else {
                                        Box(Modifier.size(68.dp), contentAlignment = Alignment.Center) { Text("✦", style = MaterialTheme.typography.headlineMedium) }
                                    }
                                    Spacer(Modifier.width(10.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(item.name, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                                        Text("${formatBytes(item.size)} • ${if (item.animated) "Animated" else "Static"} WebP • 512 × 512", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    TextButton(onClick = { previewSticker = item }) { Text("Preview") }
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
    if (showAbout) {
        AboutGif2StickerDialog(onDismiss = { showAbout = false })
    }
    previewSticker?.let { item ->
        AnimatedStickerPreviewDialog(file = File(item.path), title = item.name, onDismiss = { previewSticker = null })
    }
}

@Composable
private fun AboutGif2StickerDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    var showPrivacy by remember { mutableStateOf(false) }

    fun openUrl(url: String) {
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        }.onFailure {
            Toast.makeText(context, "No app could open this link.", Toast.LENGTH_SHORT).show()
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("About Gif2Sticker") },
        text = {
            Column(
                Modifier.fillMaxWidth().heightIn(max = 460.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    "Turn your favourite moments into WhatsApp stickers.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                HorizontalDivider()
                Text("What you can do", style = MaterialTheme.typography.titleSmall)
                Text("• Download supported media from public X posts")
                Text("• Import photos, GIFs and videos from your device")
                Text("• Create, preview and manage WebP stickers")
                Text("• Add sticker packs to WhatsApp")
                HorizontalDivider()
                Text("Privacy", style = MaterialTheme.typography.titleSmall)
                Text(
                    "No account, ads or tracking. Your selected media and stickers stay in app storage. " +
                        "X downloads use a third-party service; details are explained in the Privacy Policy.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                TextButton(onClick = { showPrivacy = true }, contentPadding = PaddingValues(0.dp)) {
                    Text("Read Privacy Policy")
                }
                HorizontalDivider()
                Text("Made by Rahil Anwar", style = MaterialTheme.typography.titleSmall)
                Text("Android & open-source developer", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                TextButton(onClick = { openUrl("https://t.me/RahilAnw4r") }, contentPadding = PaddingValues(0.dp)) {
                    Text("Contact the developer")
                }
                HorizontalDivider()
                Text("Project", style = MaterialTheme.typography.titleSmall)
                TextButton(onClick = { openUrl("https://github.com/rahilanw4r/gif2sticker") }, contentPadding = PaddingValues(0.dp)) {
                    Text("View source code on GitHub")
                }
                TextButton(onClick = { openUrl("https://github.com/rahilanw4r/gif2sticker/issues") }, contentPadding = PaddingValues(0.dp)) {
                    Text("Report an issue or request a feature")
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } }
    )

    if (showPrivacy) {
        PrivacyPolicyDialog(onDismiss = { showPrivacy = false })
    }
}

@Composable
private fun PrivacyPolicyDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Privacy Policy") },
        text = {
            Column(
                Modifier.fillMaxWidth().heightIn(max = 460.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Your media stays yours", style = MaterialTheme.typography.titleSmall)
                Text(
                    "Gif2Sticker does not operate a server that stores your files or personal information. " +
                        "We do not require an account, collect analytics, show ads, or sell personal data."
                )
                Text("What is stored on your device", style = MaterialTheme.typography.titleSmall)
                Text(
                    "Only the media you choose to import or download, the stickers you create, and a small local library index " +
                        "(file names, file paths and media type) are stored in the app's private storage. " +
                        "You can delete these items in the app. Uninstalling the app removes its private app data."
                )
                Text("When you use X download", style = MaterialTheme.typography.titleSmall)
                Text(
                    "The X post ID is sent to the third-party FxTwitter service to find public post media. " +
                        "Your device then downloads the returned media directly from its hosting server. " +
                        "Those services can receive standard connection information such as your IP address and request details. " +
                        "They are not operated by the Gif2Sticker developer and have their own privacy practices."
                )
                Text("Media access and sharing", style = MaterialTheme.typography.titleSmall)
                Text(
                    "The app uses Android's system file picker and can access only the files you select. " +
                        "It does not scan your gallery or upload your local files to a Gif2Sticker server. " +
                        "If you choose to add a sticker pack to WhatsApp or share a sticker, the selected sticker files are " +
                        "provided to the app you chose."
                )
                Text("Network access", style = MaterialTheme.typography.titleSmall)
                Text("Internet access is used for X post lookup and media downloads. Sticker conversion itself happens on your device.")
                Text(
                    "In short: we do not collect or keep your personal data on our servers because Gif2Sticker has no such server. " +
                        "Third-party services used for X downloads are outside our control.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                TextButton(
                    onClick = {
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/rahilanw4r/gif2sticker/blob/main/PRIVACY.md")))
                        }.onFailure {
                            Toast.makeText(context, "Could not open the full policy.", Toast.LENGTH_SHORT).show()
                        }
                    },
                    contentPadding = PaddingValues(0.dp)
                ) {
                    Text("View full policy online")
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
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


private fun loadMediaThumbnail(path: String): android.graphics.Bitmap? = runCatching {
    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(path, options)
    options.inSampleSize = when {
        options.outWidth > 3000 || options.outHeight > 3000 -> 8
        options.outWidth > 1500 || options.outHeight > 1500 -> 4
        options.outWidth > 700 || options.outHeight > 700 -> 2
        else -> 1
    }
    options.inJustDecodeBounds = false
    BitmapFactory.decodeFile(path, options)
}.getOrNull()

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
