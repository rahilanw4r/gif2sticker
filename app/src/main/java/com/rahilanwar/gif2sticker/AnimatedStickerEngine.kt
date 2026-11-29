package com.rahilanwar.gif2sticker

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Movie
import android.graphics.Rect
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import pl.droidsonroids.gif.GifDrawable
import com.aureusapps.android.webpandroid.encoder.WebPAnimEncoder
import com.aureusapps.android.webpandroid.encoder.WebPAnimEncoderOptions
import com.aureusapps.android.webpandroid.encoder.WebPConfig
import com.aureusapps.android.webpandroid.encoder.WebPMuxAnimParams
import com.aureusapps.android.webpandroid.encoder.WebPPreset
import java.io.File

/**
 * Bounded-work animated WebP conversion. Decode once, then make at most
 * nine encode attempts (3 frame budgets x 3 quality levels).
 */
object AnimatedStickerEngine {
    private const val SIZE = 512
    private const val MAX_BYTES = 500 * 1024L
    private const val MAX_DURATION_MS = 10_000
    private const val MIN_DURATION_MS = 200
    private const val FRAME_BUDGETS = 12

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
        val frameCount = if (gif || video) {
            minOf(FRAME_BUDGETS, maxOf(2, duration / 100))
        } else 2

        val frames = decodeFrames(source, mime, duration, frameCount)
        var lastSize = 0L
        var lastError: Throwable? = null
        try {
            // Reduce quality first, then reduce frame count. Never re-decode
            // the source for each compression attempt.
            val attempts = listOf(
                12 to 62f, 12 to 45f, 12 to 30f,
                8 to 38f, 8 to 25f,
                5 to 28f, 5 to 18f,
                2 to 22f
            ).distinct().filter { it.first <= frames.size }

            for ((budget, quality) in attempts) {
                output.delete()
                val selected = selectFrames(frames, budget)
                try {
                    encodeFrames(context, selected, duration, quality, output)
                    lastSize = output.length()
                    validateAnimatedWebp(output)
                    if (lastSize in 1..MAX_BYTES) return output
                    lastError = IllegalArgumentException("Animated WebP is larger than 500 KB.")
                } catch (error: Throwable) {
                    lastError = error
                }
            }
        } finally {
            frames.forEach { if (!it.isRecycled) it.recycle() }
        }

        output.delete()
        if (lastSize > MAX_BYTES) {
            error("This clip is too detailed for the 500 KB sticker limit. Try a shorter clip.")
        }
        error("Conversion failed: ${lastError?.message ?: "unsupported or corrupted media"}")
    }

    private fun selectFrames(frames: List<Bitmap>, count: Int): List<Bitmap> {
        if (count >= frames.size) return frames
        return (0 until count).map { index ->
            frames[(index.toLong() * frames.size / count).toInt().coerceAtMost(frames.lastIndex)]
        }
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
                    method = 4,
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
        runCatching {
            val drawable = GifDrawable(file)
            try { drawable.duration.takeIf { it > 0 } ?: 1_000 }
            finally { drawable.recycle() }
        }.getOrNull()?.let { return it }
        val movie = Movie.decodeFile(file.absolutePath)
            ?: throw IllegalArgumentException("This GIF is invalid or cannot be decoded.")
        return movie.duration().takeIf { it > 0 } ?: 1_000
    }

    private fun videoDuration(file: File): Int {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            val duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            require(duration > 0L) { "The downloaded video has no readable video track. Try downloading the post again." }
            duration.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        } catch (error: Exception) {
            throw IllegalArgumentException("The downloaded video is invalid or uses an unsupported codec.", error)
        } finally {
            retriever.release()
        }
    }

    private fun decodeFrames(file: File, mime: String, durationMs: Int, count: Int): List<Bitmap> {
        val frames = ArrayList<Bitmap>(count)
        try {
            when {
                isGif(file, mime) -> {
                    val primaryDecode = runCatching {
                        val drawable = GifDrawable(file)
                        try {
                            repeat(count) { index ->
                                val timeMs = (index.toLong() * durationMs / count).toInt()
                                val decoded = drawable.seekToPositionAndGet(timeMs)
                                try { frames += normalize(decoded) }
                                finally { if (!decoded.isRecycled) decoded.recycle() }
                            }
                        } finally { drawable.recycle() }
                    }
                    if (primaryDecode.isFailure) {
                        frames.forEach { if (!it.isRecycled) it.recycle() }
                        frames.clear()
                        decodeGifWithAndroidMovie(file, durationMs, count).forEach { frames += it }
                    }
                }
                isVideo(file, mime) -> {
                    val retriever = MediaMetadataRetriever()
                    try {
                        retriever.setDataSource(file.absolutePath)
                        repeat(count) { index ->
                            val timeMs = (index.toLong() * durationMs / count)
                                .coerceAtMost((durationMs - 1).coerceAtLeast(0).toLong())
                            val timeUs = timeMs * 1_000L
                            val decoded = if (Build.VERSION.SDK_INT >= 28) {
                                runCatching {
                                    retriever.getScaledFrameAtTime(
                                        timeUs, MediaMetadataRetriever.OPTION_CLOSEST,
                                        SIZE, SIZE
                                    )
                                }.getOrNull() ?: retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                            } else {
                                retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                                    ?: retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST)
                            } ?: error("Could not decode video frame at ${timeMs}ms.")
                            try { frames += centerCrop(decoded) } finally { decoded.recycle() }
                        }
                    } finally { retriever.release() }
                }
                else -> {
                    val bitmap = BitmapFactory.decodeFile(file.absolutePath)
                        ?: error("Unsupported image. Import a GIF, PNG, JPG or WebP.")
                    try {
                        val first = centerCrop(bitmap)
                        frames += first
                        frames += first.copy(Bitmap.Config.ARGB_8888, false)
                    } finally { bitmap.recycle() }
                }
            }
            require(frames.size >= 2) { "The source does not contain enough frames to animate." }
            return frames
        } catch (error: Throwable) {
            frames.forEach { if (!it.isRecycled) it.recycle() }
            throw error
        }
    }

    /** Secondary GIF decoder using Android's built-in Movie implementation. */
    private fun decodeGifWithAndroidMovie(file: File, durationMs: Int, count: Int): List<Bitmap> {
        val movie = Movie.decodeFile(file.absolutePath)
            ?: throw IllegalArgumentException("Could not decode this GIF with either decoder. Try another GIF file.")
        val sourceWidth = movie.width().coerceAtLeast(1)
        val sourceHeight = movie.height().coerceAtLeast(1)
        val scale = minOf(SIZE.toFloat() / sourceWidth, SIZE.toFloat() / sourceHeight)
        val drawWidth = sourceWidth * scale
        val drawHeight = sourceHeight * scale
        val left = (SIZE - drawWidth) / 2f
        val top = (SIZE - drawHeight) / 2f
        val result = ArrayList<Bitmap>(count)
        try {
            repeat(count) { index ->
                val timeMs = (index.toLong() * durationMs / count).toInt()
                movie.setTime(timeMs)
                val frame = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
                try {
                    val canvas = Canvas(frame)
                    canvas.drawColor(Color.TRANSPARENT, android.graphics.PorterDuff.Mode.CLEAR)
                    canvas.save()
                    canvas.translate(left, top)
                    canvas.scale(scale, scale)
                    movie.draw(canvas, 0f, 0f)
                    canvas.restore()
                    result += frame
                } catch (error: Exception) {
                    frame.recycle()
                    throw error
                }
            }
            require(result.size >= 2) { "The GIF did not contain enough animation frames." }
            return result
        } catch (error: Exception) {
            result.forEach { if (!it.isRecycled) it.recycle() }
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
                "Encoder output was a still image, not an animated WebP."
            }
        }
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
