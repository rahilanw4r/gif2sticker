package com.rahilanwar.gif2sticker.data

import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import com.rahilanwar.gif2sticker.XMediaCandidate
import com.rahilanwar.gif2sticker.XMediaResolver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.RandomAccessFile
import java.net.HttpURLConnection
import java.net.URL
import java.nio.ByteBuffer

/**
 * Downloads media from public X posts (via FxTwitter with VXTwitter fallback)
 * as well as direct HTTPS GIF, image, or video URLs.
 */
class XMediaDownloader(
    private val context: Context,
    private val libraryStore: LibraryStore
) {
    private companion object {
        const val MAX_DOWNLOAD_BYTES = 100L * 1024L * 1024L
        const val MAX_REDIRECTS = 5
        const val API_USER_AGENT = "Gif2Sticker-Android/0.6"
        const val MEDIA_USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/124.0.0.0 Mobile Safari/537.36"
    }

    suspend fun downloadFromUrl(
        rawUrl: String,
        onStatus: (String) -> Unit = {}
    ): List<MediaItem> = withContext(Dispatchers.IO) {
        val url = rawUrl.trim()
        val tweetId = XMediaResolver.extractTweetId(url)
        if (tweetId != null) {
            downloadXPost(url, tweetId, onStatus)
        } else if (XMediaResolver.isDirectMediaUrl(url)) {
            onStatus("Downloading direct media…")
            val isGif = url.substringBefore('?').endsWith(".gif", ignoreCase = true)
            val isVideo = url.substringBefore('?').substringAfterLast('.').lowercase() in setOf("mp4", "webm", "mov", "m4v")
            val candidate = XMediaCandidate(url = url, isGif = isGif, isVideo = isVideo || isGif, mediaGroup = "direct")
            val fileNameHint = url.substringBefore('?').substringAfterLast('/').substringBeforeLast('.')
                .take(40).ifBlank { "media" }
            val item = downloadMediaFile(
                labelId = fileNameHint,
                candidate = candidate,
                mediaIndex = 0,
                isDirect = true,
                onStatus = onStatus
            )
            libraryStore.addMedia(listOf(item))
            listOf(item)
        } else {
            error("Paste a public X post URL or a direct GIF, image, or video link.")
        }
    }

    private suspend fun downloadXPost(
        postUrl: String,
        id: String,
        onStatus: (String) -> Unit
    ): List<MediaItem> {
        val errors = ArrayList<String>()

        // 1. Try FxTwitter v2 and v1 endpoints independently so if v2 returns
        //    a broken CDN variant we still attempt v1 before falling back.
        val fxEndpoints = listOf(
            "https://api.fxtwitter.com/2/status/$id",
            "https://api.fxtwitter.com/status/$id"
        )
        for (endpoint in fxEndpoints) {
            try {
                onStatus("Looking up X post…")
                val payload = fetchJsonPayload(endpoint, connectTimeoutMs = 12_000, readTimeoutMs = 18_000)
                val apiCode = payload.optInt("code", 200)
                if (apiCode !in 200..299) {
                    errors += "FxTwitter code $apiCode: ${payload.optString("message", "unavailable")}"
                    continue
                }
                val items = downloadFromPayload(id, payload, onStatus)
                if (items.isNotEmpty()) {
                    libraryStore.addMedia(items)
                    return items
                }
            } catch (error: Exception) {
                errors += "FxTwitter: ${error.message ?: error.javaClass.simpleName}"
            }
        }

        // 2. Fallback to VXTwitter endpoints.
        val handle = XMediaResolver.extractHandle(postUrl)
        val vxEndpoints = buildList {
            if (!handle.isNullOrBlank()) add("https://api.vxtwitter.com/$handle/status/$id")
            add("https://api.vxtwitter.com/i/status/$id")
        }.distinct()

        for (endpoint in vxEndpoints) {
            try {
                onStatus("Trying backup provider…")
                val payload = fetchJsonPayload(endpoint, connectTimeoutMs = 8_000, readTimeoutMs = 12_000)
                val items = downloadFromPayload(id, payload, onStatus)
                if (items.isNotEmpty()) {
                    libraryStore.addMedia(items)
                    return items
                }
            } catch (error: Exception) {
                errors += "VXTwitter: ${error.message ?: error.javaClass.simpleName}"
            }
        }

        throw IllegalStateException(
            errors.distinct().joinToString(" • ").ifBlank {
                "Could not download media from this X post. It may be private, deleted, or unavailable."
            }
        )
    }

    private fun downloadFromPayload(
        id: String,
        payload: JSONObject,
        onStatus: (String) -> Unit
    ): List<MediaItem> {
        val candidates = XMediaResolver.resolve(payload)
        if (candidates.isEmpty()) error("No downloadable media found in this post.")

        val downloaded = ArrayList<MediaItem>()
        var lastError: Throwable? = null
        val groups = candidates.groupBy { it.mediaGroup }.values
        var fileIndex = 0

        for (variants in groups) {
            for (candidate in variants) {
                try {
                    val label = if (candidate.isGif) "GIF" else if (candidate.isVideo) "video" else "photo"
                    onStatus("Downloading $label ${fileIndex + 1} of ${groups.size}…")
                    downloaded += downloadMediaFile(
                        labelId = id,
                        candidate = candidate,
                        mediaIndex = fileIndex,
                        isDirect = false,
                        onStatus = onStatus
                    )
                    fileIndex++
                    break
                } catch (error: Exception) {
                    lastError = error
                }
            }
        }

        if (downloaded.isEmpty()) {
            throw IllegalStateException(
                lastError?.message ?: "Every media URL failed validation.",
                lastError
            )
        }
        return downloaded
    }

    private fun fetchJsonPayload(
        endpoint: String,
        connectTimeoutMs: Int,
        readTimeoutMs: Int
    ): JSONObject {
        val connection = openFollowingRedirects(endpoint, connectTimeoutMs, readTimeoutMs) {
            setRequestProperty("User-Agent", API_USER_AGENT)
            setRequestProperty("Accept", "application/json")
        }
        try {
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
                        "API response was unexpectedly large."
                    }
                    result.append(buffer, 0, count)
                }
                result.toString()
            }.orEmpty()
            if (code !in 200..299 || body.isBlank()) {
                error("HTTP $code (${contentType.ifBlank { "empty" }})")
            }
            if (!contentType.contains("json") && !body.trimStart().startsWith("{")) {
                error("Non-JSON response (HTTP $code)")
            }
            return JSONObject(body)
        } finally {
            connection.disconnect()
        }
    }

    private fun downloadMediaFile(
        labelId: String,
        candidate: XMediaCandidate,
        mediaIndex: Int,
        isDirect: Boolean,
        onStatus: (String) -> Unit
    ): MediaItem {
        val mediaDir = File(context.filesDir, "media").apply { mkdirs() }
        val temp = File(mediaDir, "dl_${labelId}_${mediaIndex}_${System.nanoTime()}.tmp")
        var target: File? = null

        val connection = openFollowingRedirects(candidate.url, 15_000, 45_000) {
            setRequestProperty("User-Agent", MEDIA_USER_AGENT)
            setRequestProperty("Accept", "image/gif,video/mp4,video/webm,video/*;q=0.9,image/*;q=0.8,*/*;q=0.5")
            setRequestProperty("Accept-Encoding", "identity")
            if (!isDirect) setRequestProperty("Referer", "https://x.com/")
        }

        try {
            val code = connection.responseCode
            if (code !in 200..299) error("Server returned HTTP $code.")

            val contentType = connection.contentType?.substringBefore(';')?.lowercase().orEmpty()
            val contentRange = connection.getHeaderField("Content-Range").orEmpty()

            if (code == HttpURLConnection.HTTP_PARTIAL) {
                val match = Regex("""bytes\s+(\d+)-(\d+)/(\d+)""", RegexOption.IGNORE_CASE).find(contentRange)
                val start = match?.groupValues?.get(1)?.toLongOrNull()
                val end = match?.groupValues?.get(2)?.toLongOrNull()
                val total = match?.groupValues?.get(3)?.toLongOrNull()
                if (start != 0L || end == null || total == null || end != total - 1L) {
                    error("Server returned an incomplete HTTP 206 range ($contentRange).")
                }
            }

            if (contentType.contains("mpegurl") || candidate.url.substringBefore('?').endsWith(".m3u8", true)) {
                error("HLS streams (.m3u8) are not supported; a direct GIF, MP4, or WebM is required.")
            }
            if (contentType.contains("html") || contentType.contains("json") ||
                contentType.startsWith("text/") || contentType.contains("xml")
            ) {
                error("Server returned $contentType instead of media.")
            }

            val expected = connection.contentLengthLong
            if (expected > MAX_DOWNLOAD_BYTES) error("Media exceeds the 100 MB download limit.")
            if (expected in 1L..128L) error("Server returned only $expected bytes.")

            connection.inputStream.use { input ->
                temp.outputStream().use { output ->
                    val buffer = ByteArray(32 * 1024)
                    var total = 0L
                    var lastReport = 0L
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        total += read
                        if (total > MAX_DOWNLOAD_BYTES) error("Media exceeds the 100 MB download limit.")
                        output.write(buffer, 0, read)
                        if (expected > 0L && total - lastReport >= 128 * 1024L) {
                            lastReport = total
                            val pct = ((total * 100L) / expected).coerceIn(0L, 100L)
                            onStatus("Downloading… $pct%")
                        }
                    }
                }
            }

            require(temp.length() > 256L) {
                "Server returned only ${temp.length()} bytes instead of media."
            }
            if (expected > 0L && temp.length() != expected) {
                error("Incomplete download: ${temp.length()} of $expected bytes.")
            }

            val detected = MediaInspector.detectMediaMime(temp)
            val finalMime = detected ?: when {
                contentType.startsWith("image/") || contentType.startsWith("video/") -> contentType
                else -> error("Downloaded file is not a recognized GIF, image, or video ($contentType).")
            }

            // CRITICAL FIX: Accept real `image/gif` files even when a candidate
            // originated from a GIF/video slot (X/VX/direct links can serve real GIFs).
            val allowedForAnimatedSlot = setOf("image/gif", "video/mp4", "video/webm", "video/quicktime")
            if (candidate.isGif && finalMime !in allowedForAnimatedSlot) {
                error("Expected a GIF or playable video, but server returned $finalMime.")
            }
            if (!candidate.isGif && candidate.isVideo && !finalMime.startsWith("video/") && finalMime != "image/gif") {
                error("Expected a playable video, but server returned $finalMime.")
            }

            if (finalMime.startsWith("video/")) {
                validateDownloadedVideo(
                    temp,
                    "HTTP $code; type=${contentType.ifBlank { "unknown" }}; host=${runCatching { connection.url.host }.getOrDefault("unknown")}"
                )
            }

            val actualExt = MediaInspector.extensionForMime(finalMime)
            val targetFile = File(mediaDir, "media_${labelId}_${mediaIndex}_${System.nanoTime()}.$actualExt")
            target = targetFile
            if (!temp.renameTo(targetFile)) {
                temp.copyTo(targetFile, overwrite = true)
                temp.delete()
            }

            val authorPrefix = candidate.author?.let { "@$it · " }.orEmpty()
            val displayName = when {
                isDirect -> "$labelId.$actualExt"
                candidate.isGif -> "${authorPrefix}GIF ${mediaIndex + 1}"
                candidate.isVideo -> "${authorPrefix}Video ${mediaIndex + 1}"
                else -> "${authorPrefix}Photo ${mediaIndex + 1}"
            }
            return MediaItem(displayName, targetFile.absolutePath, finalMime, targetFile.length())
        } catch (error: Exception) {
            temp.delete()
            target?.delete()
            throw error
        } finally {
            connection.disconnect()
        }
    }

    private fun openFollowingRedirects(
        startUrl: String,
        connectTimeoutMs: Int,
        readTimeoutMs: Int,
        configure: HttpURLConnection.() -> Unit
    ): HttpURLConnection {
        var currentUrl = startUrl
        repeat(MAX_REDIRECTS) {
            val connection = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = connectTimeoutMs
                readTimeout = readTimeoutMs
                instanceFollowRedirects = false
                configure()
            }
            val code = connection.responseCode
            if (code in setOf(301, 302, 303, 307, 308)) {
                val location = connection.getHeaderField("Location")
                connection.disconnect()
                if (location.isNullOrBlank()) error("Redirect response missing Location header.")
                currentUrl = URL(URL(currentUrl), location).toString()
            } else {
                return connection
            }
        }
        error("Too many HTTP redirects.")
    }

    private fun validateDownloadedVideo(file: File, responseInfo: String) {
        val extractor = MediaExtractor()
        var extractorError: String? = null
        try {
            extractor.setDataSource(file.absolutePath)
            var videoTrack = -1
            var videoMime = ""
            for (index in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(index)
                val mime = format.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("video/")) {
                    videoTrack = index
                    videoMime = mime
                    break
                }
            }
            if (videoTrack >= 0) {
                val format = extractor.getTrackFormat(videoTrack)
                extractor.selectTrack(videoTrack)
                runCatching { extractor.seekTo(0L, MediaExtractor.SEEK_TO_CLOSEST_SYNC) }
                val advertisedBuffer = runCatching {
                    if (format.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) {
                        format.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE).toLong()
                    } else 0L
                }.getOrDefault(0L)
                val bufferSize = advertisedBuffer.coerceIn(64L * 1024L, 8L * 1024L * 1024L).toInt()
                val sample = ByteBuffer.allocateDirect(bufferSize)
                val sampleSize = extractor.readSampleData(sample, 0)
                if (sampleSize > 0) return
                extractorError = "Video track ($videoMime) returned no sample at offset 0."
            } else {
                val boxes = inspectMp4TopLevelBoxes(file)
                extractorError = "No video track in container (${file.length()} bytes). Response: $responseInfo. Boxes: $boxes"
            }
        } catch (error: Exception) {
            extractorError = error.message ?: error.javaClass.simpleName
        } finally {
            extractor.release()
        }

        // Secondary validation using MediaMetadataRetriever so valid short X loops
        // that confuse MediaExtractor on certain devices are not falsely rejected.
        val retrieverValid = runCatching {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(file.absolutePath)
                val frame = retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                val ok = frame != null
                frame?.recycle()
                ok
            } finally {
                runCatching { retriever.release() }
            }
        }.getOrDefault(false)

        if (!retrieverValid) {
            throw IllegalArgumentException(
                "Downloaded video is not playable. ${extractorError ?: responseInfo}"
            )
        }
    }

    private fun inspectMp4TopLevelBoxes(file: File): String = runCatching {
        RandomAccessFile(file, "r").use { raf ->
            val output = ArrayList<String>()
            val containerTypes = setOf("moov", "trak", "mdia", "minf", "stbl", "edts", "dinf", "mvex")
            fun scan(start: Long, end: Long, depth: Int) {
                if (depth > 4 || output.size >= 40) return
                var position = start
                while (position + 8L <= end && output.size < 40) {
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
                        output += "$type(bad:$boxSize)"
                        break
                    }
                    val payloadStart = position + headerSize
                    val boxEnd = position + boxSize
                    output += "$type:$boxSize"
                    if (type in containerTypes && payloadStart < boxEnd) {
                        scan(payloadStart, boxEnd, depth + 1)
                    }
                    position = boxEnd
                }
            }
            scan(0L, raf.length(), 0)
            output.joinToString(" | ").ifBlank { "none" }
        }
    }.getOrDefault("unreadable")
}
