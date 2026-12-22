package com.rahilanwar.gif2sticker.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.media.MediaMetadataRetriever
import android.os.Build
import android.util.LruCache
import com.rahilanwar.gif2sticker.AnimatedStickerEngine
import pl.droidsonroids.gif.GifDrawable
import java.io.File
import java.text.DecimalFormat

data class MediaMetadata(
    val width: Int = 0,
    val height: Int = 0,
    val durationMs: Long = 0L,
    val frameCount: Int = 0,
    val animated: Boolean = false
)

/**
 * Reliable file-signature detection, metadata inspection, and cached
 * thumbnail extraction for images, GIFs, WebP stickers, and videos.
 */
object MediaInspector {

    private const val MAX_THUMB_PX = 256
    private val IMAGE_FTYP_BRANDS = setOf("avif", "avis", "heic", "heix", "hevc", "hevx", "mif1", "msf1")

    private val thumbnailCache = object : LruCache<String, Bitmap>(16 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = (value.byteCount / 1024).coerceAtLeast(1)
    }

    /**
     * Inspects magic bytes to determine the true MIME type, distinguishing
     * HEIC/AVIF `ftyp` containers from MP4 videos.
     */
    fun detectMediaMime(file: File): String? {
        if (!file.isFile || file.length() < 4L) return null
        val header = ByteArray(16)
        val count = runCatching { file.inputStream().use { it.read(header) } }.getOrDefault(0)
        if (count >= 6 && String(header, 0, 6, Charsets.US_ASCII) in setOf("GIF87a", "GIF89a")) {
            return "image/gif"
        }
        if (count >= 8 &&
            header[0] == 0x89.toByte() && header[1] == 0x50.toByte() &&
            header[2] == 0x4E.toByte() && header[3] == 0x47.toByte() &&
            header[4] == 0x0D.toByte() && header[5] == 0x0A.toByte() &&
            header[6] == 0x1A.toByte() && header[7] == 0x0A.toByte()
        ) {
            return "image/png"
        }
        if (count >= 3 && header[0] == 0xFF.toByte() && header[1] == 0xD8.toByte() && header[2] == 0xFF.toByte()) {
            return "image/jpeg"
        }
        if (count >= 12 &&
            String(header, 0, 4, Charsets.US_ASCII) == "RIFF" &&
            String(header, 8, 4, Charsets.US_ASCII) == "WEBP"
        ) {
            return "image/webp"
        }
        if (count >= 12 && String(header, 4, 4, Charsets.US_ASCII) == "ftyp") {
            val brand = String(header, 8, 4, Charsets.US_ASCII).lowercase()
            return when {
                brand == "avif" || brand == "avis" -> "image/avif"
                brand in IMAGE_FTYP_BRANDS -> "image/heic"
                brand == "qt  " -> "video/quicktime"
                else -> "video/mp4"
            }
        }
        if (count >= 8 && String(header, 4, 4, Charsets.US_ASCII) == "ftyp") {
            return "video/mp4"
        }
        if (count >= 4 &&
            header[0] == 0x1A.toByte() && header[1] == 0x45.toByte() &&
            header[2] == 0xDF.toByte() && header[3] == 0xA3.toByte()
        ) {
            return "video/webm"
        }
        return null
    }

    fun guessMime(path: String): String = when (File(path).extension.lowercase()) {
        "gif" -> "image/gif"
        "webp" -> "image/webp"
        "png" -> "image/png"
        "jpg", "jpeg" -> "image/jpeg"
        "heic", "heif" -> "image/heic"
        "avif" -> "image/avif"
        "mp4", "m4v" -> "video/mp4"
        "mov" -> "video/quicktime"
        "webm" -> "video/webm"
        "3gp" -> "video/3gpp"
        else -> "application/octet-stream"
    }

    fun extensionForMime(mime: String): String = when (mime.lowercase()) {
        "image/gif" -> "gif"
        "image/webp" -> "webp"
        "image/jpeg" -> "jpg"
        "image/png" -> "png"
        "image/heic" -> "heic"
        "image/avif" -> "avif"
        "video/webm" -> "webm"
        "video/quicktime" -> "mov"
        "video/3gpp" -> "3gp"
        else -> "mp4"
    }

    fun loadThumbnail(path: String): Bitmap? {
        val file = File(path)
        if (!file.isFile) return null
        val cacheKey = "$path:${file.lastModified()}:${file.length()}"
        thumbnailCache.get(cacheKey)?.takeIf { !it.isRecycled }?.let { return it }

        val mime = detectMediaMime(file) ?: guessMime(path)
        val bitmap = when {
            mime.startsWith("video/", true) -> extractVideoThumbnail(file)
            mime == "image/gif" -> extractGifThumbnail(file) ?: decodeImageThumbnail(file)
            else -> decodeImageThumbnail(file)
        }
        if (bitmap != null && !bitmap.isRecycled) {
            thumbnailCache.put(cacheKey, bitmap)
        }
        return bitmap
    }

    private fun extractVideoThumbnail(file: File): Bitmap? {
        val fromRetriever = runCatching {
            val retriever = MediaMetadataRetriever()
            try {
                runCatching { java.io.FileInputStream(file).use { retriever.setDataSource(it.fd) } }
                    .onFailure { retriever.setDataSource(file.absolutePath) }
                val raw = if (Build.VERSION.SDK_INT >= 27) {
                    runCatching {
                        retriever.getScaledFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, MAX_THUMB_PX, MAX_THUMB_PX)
                    }.getOrNull() ?: retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                } else {
                    retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                } ?: return@runCatching null
                scaleDown(raw, MAX_THUMB_PX)
            } finally {
                runCatching { retriever.release() }
            }
        }.getOrNull()
        return fromRetriever ?: AnimatedStickerEngine.decodeThumbnailWithMp4Demuxer(file, MAX_THUMB_PX)
    }

    private fun extractGifThumbnail(file: File): Bitmap? = runCatching {
        val drawable = GifDrawable(file)
        try {
            val frame = drawable.seekToFrameAndGet(0)
            scaleDown(frame, MAX_THUMB_PX)
        } finally {
            drawable.recycle()
        }
    }.getOrNull()

    private fun decodeImageThumbnail(file: File): Bitmap? = runCatching {
        if (Build.VERSION.SDK_INT >= 28) {
            val source = ImageDecoder.createSource(file)
            ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val maxSide = maxOf(info.size.width, info.size.height)
                if (maxSide > MAX_THUMB_PX) {
                    val sample = (maxSide.toFloat() / MAX_THUMB_PX).toInt().coerceAtLeast(1)
                    decoder.setTargetSampleSize(sample)
                }
            }
        } else {
            val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, options)
            val maxSide = maxOf(options.outWidth, options.outHeight)
            options.inSampleSize = when {
                maxSide > 2048 -> 8
                maxSide > 1024 -> 4
                maxSide > 512 -> 2
                else -> 1
            }
            options.inJustDecodeBounds = false
            BitmapFactory.decodeFile(file.absolutePath, options)
        }
    }.getOrNull()

    private fun scaleDown(source: Bitmap, maxDim: Int): Bitmap {
        val maxSide = maxOf(source.width, source.height)
        if (maxSide <= maxDim) return source
        val scale = maxDim.toFloat() / maxSide
        val w = (source.width * scale).toInt().coerceAtLeast(1)
        val h = (source.height * scale).toInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(source, w, h, true)
        if (scaled !== source) source.recycle()
        return scaled
    }

    fun readMediaMetadata(file: File, mimeHint: String = ""): MediaMetadata {
        if (!file.isFile) return MediaMetadata()
        val mime = detectMediaMime(file) ?: mimeHint.ifBlank { guessMime(file.absolutePath) }
        return when {
            mime == "image/gif" -> runCatching {
                val drawable = GifDrawable(file)
                try {
                    MediaMetadata(
                        width = drawable.intrinsicWidth,
                        height = drawable.intrinsicHeight,
                        durationMs = drawable.duration.toLong().coerceAtLeast(0L),
                        frameCount = drawable.numberOfFrames,
                        animated = drawable.numberOfFrames > 1
                    )
                } finally {
                    drawable.recycle()
                }
            }.getOrDefault(MediaMetadata(animated = true))

            mime.startsWith("video/", true) -> runCatching {
                val retriever = MediaMetadataRetriever()
                val base = try {
                    runCatching { java.io.FileInputStream(file).use { retriever.setDataSource(it.fd) } }
                        .onFailure { retriever.setDataSource(file.absolutePath) }
                    val w = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
                    val h = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
                    val dur = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                    MediaMetadata(width = w, height = h, durationMs = dur, animated = true)
                } finally {
                    runCatching { retriever.release() }
                }
                if (base.width > 0 && base.height > 0 && base.durationMs > 0L) {
                    base
                } else {
                    val mp4 = Mp4Demuxer.inspect(file)
                    MediaMetadata(
                        width = base.width.takeIf { it > 0 } ?: mp4.width,
                        height = base.height.takeIf { it > 0 } ?: mp4.height,
                        durationMs = base.durationMs.takeIf { it > 0L } ?: mp4.durationMs,
                        frameCount = mp4.samples.size,
                        animated = true
                    )
                }
            }.getOrElse {
                val mp4 = Mp4Demuxer.inspect(file)
                MediaMetadata(
                    width = mp4.width,
                    height = mp4.height,
                    durationMs = mp4.durationMs,
                    frameCount = mp4.samples.size,
                    animated = true
                )
            }

            mime == "image/webp" -> {
                val info = AnimatedStickerEngine.readWebpInfo(file)
                MediaMetadata(
                    width = info.width,
                    height = info.height,
                    frameCount = info.frameCount,
                    animated = info.animated
                )
            }

            else -> runCatching {
                val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(file.absolutePath, opts)
                MediaMetadata(width = opts.outWidth, height = opts.outHeight, animated = false)
            }.getOrDefault(MediaMetadata())
        }
    }

    fun formatBytes(bytes: Long): String {
        if (bytes < 1024L) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024.0) return "${DecimalFormat("0.0").format(kb)} KB"
        return "${DecimalFormat("0.0").format(kb / 1024.0)} MB"
    }

    fun formatDuration(ms: Long): String {
        val totalSeconds = (ms / 1000.0).coerceAtLeast(0.0)
        return if (totalSeconds < 10.0) {
            "${DecimalFormat("0.0").format(totalSeconds)}s"
        } else {
            val sec = ms / 1000L
            val m = sec / 60L
            val s = sec % 60L
            if (m > 0) "%d:%02d".format(m, s) else "${s}s"
        }
    }
}
