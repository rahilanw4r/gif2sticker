package com.rahilanwar.gif2sticker

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.media.MediaMetadataRetriever
import android.net.Uri
import pl.droidsonroids.gif.GifDrawable
import com.aureusapps.android.webpandroid.encoder.WebPAnimEncoder
import com.aureusapps.android.webpandroid.encoder.WebPAnimEncoderOptions
import com.aureusapps.android.webpandroid.encoder.WebPConfig
import com.aureusapps.android.webpandroid.encoder.WebPMuxAnimParams
import com.aureusapps.android.webpandroid.encoder.WebPPreset
import java.io.File

/** Creates real animated WebP stickers with native libwebp, not single-frame Bitmap.compress output. */
object AnimatedStickerEngine {
    private const val SIZE = 512
    private const val MAX_BYTES = 500 * 1024L
    private const val MAX_DURATION_MS = 10_000
    private const val MIN_DURATION_MS = 200
    private const val MAX_FRAMES = 24

    fun encode(context: Context, source: File, mime: String, output: File): File {
        require(source.isFile && source.length() > 0L) { "Source media is missing or empty." }
        output.parentFile?.mkdirs()
        val gif = isGif(source, mime)
        val video = isVideo(source, mime)
        val sourceDuration = when {
            gif -> gifDuration(source)
            video -> videoDuration(source)
            else -> 1_000
        }
        val duration = sourceDuration.coerceIn(MIN_DURATION_MS, MAX_DURATION_MS)
        val preferred = minOf(MAX_FRAMES, maxOf(2, duration / 100))
        val frameCounts = listOf(preferred, 16, 12, 8, 6, 4, 2).distinct().filter { it <= preferred || it == 2 }
        var lastSize = 0L
        var lastError: Throwable? = null

        for (count in frameCounts) {
            val frames = try {
                decodeFrames(source, mime, duration, count)
            } catch (error: Throwable) {
                lastError = error
                continue
            }
            try {
                for (quality in listOf(72f, 58f, 45f, 32f, 22f)) {
                    output.delete()
                    try {
                        encodeFrames(context, frames, duration, quality, output)
                        lastSize = output.length()
                        validateAnimatedWebp(output)
                        if (lastSize in 1..MAX_BYTES) return output
                    } catch (error: Throwable) {
                        lastError = error
                        output.delete()
                    }
                }
            } finally {
                frames.forEach { if (!it.isRecycled) it.recycle() }
            }
        }
        output.delete()
        if (lastSize > MAX_BYTES) {
            error("The clip is still ${lastSize / 1024} KB after compression. Trim it to a shorter clip and retry.")
        }
        error("Could not create an animated sticker: ${lastError?.message ?: "unsupported or corrupted media"}")
    }

    private fun encodeFrames(context: Context, frames: List<Bitmap>, durationMs: Int, quality: Float, output: File) {
        val encoder = WebPAnimEncoder(
            context = context,
            width = SIZE,
            height = SIZE,
            options = WebPAnimEncoderOptions(
                minimizeSize = true,
                allowMixed = true,
                animParams = WebPMuxAnimParams(backgroundColor = Color.TRANSPARENT, loopCount = 0)
            )
        )
        try {
            encoder.configure(
                config = WebPConfig(
                    lossless = WebPConfig.COMPRESSION_LOSSY,
                    quality = quality,
                    method = 6,
                    alphaQuality = 100,
                    exact = true,
                    threadLevel = 1
                ),
                preset = WebPPreset.WEBP_PRESET_PICTURE
            )
            frames.forEachIndexed { index, bitmap ->
                val timestampMs = index.toLong() * durationMs / frames.size
                encoder.addFrame(timestampMs, bitmap)
            }
            encoder.assemble(durationMs.toLong(), Uri.fromFile(output))
        } finally {
            encoder.release()
        }
    }

    private fun gifDuration(file: File): Int {
        val drawable = try { GifDrawable(file) } catch (error: Exception) {
            throw IllegalArgumentException("This GIF is invalid or cannot be decoded.", error)
        }
        return try { drawable.duration.takeIf { it > 0 } ?: 1_000 } finally { drawable.recycle() }
    }

    private fun videoDuration(file: File): Int {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            val duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            require(duration > 0L) { "Android could not read this video's duration." }
            duration.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        } catch (error: Exception) {
            throw IllegalArgumentException("This video could not be opened. Import the original MP4 and retry.", error)
        } finally {
            retriever.release()
        }
    }

    private fun decodeFrames(file: File, mime: String, durationMs: Int, count: Int): List<Bitmap> {
        val frames = ArrayList<Bitmap>(count)
        try {
            when {
                isGif(file, mime) -> {
                    val drawable = GifDrawable(file)
                    try {
                        repeat(count) { index ->
                            val timeMs = (index.toLong() * durationMs / count).toInt()
                            frames += normalize(drawable.seekToPositionAndGet(timeMs))
                        }
                    } finally { drawable.recycle() }
                }
                isVideo(file, mime) -> {
                    val retriever = MediaMetadataRetriever()
                    try {
                        retriever.setDataSource(file.absolutePath)
                        repeat(count) { index ->
                            val timeMs = (index.toLong() * durationMs / count)
                                .coerceAtMost((durationMs - 1).coerceAtLeast(0).toLong())
                            val timeUs = timeMs * 1_000L
                            val decoded = listOf(
                                MediaMetadataRetriever.OPTION_CLOSEST,
                                MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                                MediaMetadataRetriever.OPTION_PREVIOUS_SYNC
                            ).asSequence().mapNotNull { option ->
                                runCatching { retriever.getFrameAtTime(timeUs, option) }.getOrNull()
                            }.firstOrNull()
                                ?: error("Android could not decode a frame at ${timeMs}ms. Try a standard H.264 MP4.")
                            try { frames += centerCrop(decoded) } finally { decoded.recycle() }
                        }
                    } finally { retriever.release() }
                }
                else -> {
                    val bitmap = BitmapFactory.decodeFile(file.absolutePath)
                        ?: error("Unsupported image. Import a GIF, PNG, JPG, WebP or MP4.")
                    try {
                        val first = centerCrop(bitmap)
                        frames += first
                        frames += first.copy(Bitmap.Config.ARGB_8888, false)
                    } finally { bitmap.recycle() }
                }
            }
            require(frames.size >= 2) { "The source did not contain enough frames to animate." }
            return frames
        } catch (error: Throwable) {
            frames.forEach { if (!it.isRecycled) it.recycle() }
            throw error
        }
    }

    private fun normalize(source: Bitmap): Bitmap {
        val target = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(target)
        canvas.drawColor(Color.TRANSPARENT, android.graphics.PorterDuff.Mode.CLEAR)
        val scale = minOf(SIZE.toFloat() / source.width.coerceAtLeast(1), SIZE.toFloat() / source.height.coerceAtLeast(1))
        val width = (source.width * scale).toInt().coerceAtLeast(1)
        val height = (source.height * scale).toInt().coerceAtLeast(1)
        val left = (SIZE - width) / 2
        val top = (SIZE - height) / 2
        canvas.drawBitmap(source, null, Rect(left, top, left + width, top + height),
            Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
        return target
    }

    private fun centerCrop(source: Bitmap): Bitmap {
        val side = minOf(source.width, source.height)
        val left = (source.width - side) / 2
        val top = (source.height - side) / 2
        val target = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(target)
        canvas.drawColor(Color.TRANSPARENT, android.graphics.PorterDuff.Mode.CLEAR)
        canvas.drawBitmap(source, Rect(left, top, left + side, top + side), Rect(0, 0, SIZE, SIZE),
            Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
        return target
    }

    /** Verify RIFF/WEBP + ANIM + at least two ANMF frames before saving. */
    private fun validateAnimatedWebp(file: File) {
        val length = file.length()
        require(length >= 40L) { "The encoder returned an empty or incomplete WebP." }
        file.inputStream().use { input ->
            val header = ByteArray(12)
            require(input.read(header) == 12 &&
                String(header, 0, 4, Charsets.US_ASCII) == "RIFF" &&
                String(header, 8, 4, Charsets.US_ASCII) == "WEBP") {
                "The encoder did not create a WebP file."
            }
            var offset = 12L
            var animation = false
            var frameCount = 0
            while (offset + 8L <= length) {
                input.channel.position(offset)
                val chunk = ByteArray(8)
                if (input.read(chunk) != 8) break
                val type = String(chunk, 0, 4, Charsets.US_ASCII)
                val size = (chunk[4].toLong() and 255) or
                    ((chunk[5].toLong() and 255) shl 8) or
                    ((chunk[6].toLong() and 255) shl 16) or
                    ((chunk[7].toLong() and 255) shl 24)
                require(size >= 0 && offset + 8L + size <= length) { "Corrupt WebP chunk." }
                if (type == "ANIM") animation = true
                if (type == "ANMF") frameCount++
                offset += 8L + size + (size and 1L)
            }
            require(animation && frameCount >= 2) {
                "The encoder produced a still image, not an animated WebP. The sticker was not saved."
            }
        }
        require(length <= MAX_BYTES) { "Animated WebP exceeds the 500 KB sticker limit." }
    }

    private fun isGif(file: File, mime: String): Boolean =
        mime.equals("image/gif", true) || file.extension.equals("gif", true) || runCatching {
            file.inputStream().use { input ->
                val header = ByteArray(6)
                input.read(header) == 6 && String(header, Charsets.US_ASCII) in setOf("GIF87a", "GIF89a")
            }
        }.getOrDefault(false)

    private fun isVideo(file: File, mime: String): Boolean =
        mime.startsWith("video/", true) || file.extension.lowercase() in setOf("mp4", "webm", "m4v", "3gp", "mov")
}
