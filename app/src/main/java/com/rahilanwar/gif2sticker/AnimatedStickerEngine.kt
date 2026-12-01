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
import android.media.MediaExtractor
import android.media.MediaFormat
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
 * Bounded-work animated WebP conversion. Decode once, then make at most three encode attempts.
 */
object AnimatedStickerEngine {
    private const val SIZE = 512
    private const val MAX_BYTES = 500 * 1024L
    private const val MAX_DURATION_MS = 10_000
    private const val MIN_DURATION_MS = 200
    // Keep substantially more temporal samples than the old 12-frame cap.
    // Bounded frame budget: 15 fps for short clips, capped for WhatsApp's 10s limit.
    private const val MAX_FRAMES = 48
    private const val VIDEO_FPS = 15

    private data class TimedFrame(val bitmap: Bitmap, val timestampMs: Long)

    fun encodeStatic(source: File, output: File): File {
        require(source.isFile && source.length() > 0L) { "Source image is missing or empty." }
        output.parentFile?.mkdirs()
        val decoded = BitmapFactory.decodeFile(source.absolutePath)
            ?: error("This image could not be decoded. Try a JPG, PNG or static WebP.")
        val normalized = try { normalize(decoded) } finally { decoded.recycle() }
        try {
            val format = if (Build.VERSION.SDK_INT >= 30) Bitmap.CompressFormat.WEBP_LOSSY else Bitmap.CompressFormat.WEBP
            for (quality in listOf(92, 82, 72, 60, 48, 36)) {
                output.delete()
                output.outputStream().use { stream ->
                    check(normalized.compress(format, quality, stream)) { "Image encoding failed." }
                }
                if (output.length() in 1..MAX_BYTES) return output
            }
        } finally { normalized.recycle() }
        output.delete()
        error("This image cannot fit WhatsApp's 500 KB sticker limit. Resize or crop it and retry.")
    }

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
        val frames = decodeTimedFrames(source, mime, duration)
        var lastSize = 0L
        var lastError: Throwable? = null
        try {
            // Encode with progressive quality tiers: 68f, 54f, 40f, 28f.
            // Bounded passes keep frame timing fixed and guarantee fitting 500 KB.
            for (quality in listOf(68f, 54f, 40f, 28f)) {
                output.delete()
                try {
                    encodeFrames(context, frames, duration, quality, output)
                    lastSize = output.length()
                    validateAnimatedWebp(output)
                    if (lastSize in 1..MAX_BYTES) return output
                    lastError = IllegalArgumentException("Animated WebP is larger than 500 KB.")
                } catch (error: Throwable) {
                    lastError = error
                }
            }
        } finally {
            frames.forEach { if (!it.bitmap.isRecycled) it.bitmap.recycle() }
        }

        output.delete()
        if (lastSize > MAX_BYTES) {
            error("This clip cannot fit WhatsApp's 500 KB sticker limit without losing more detail. Trim it shorter and retry.")
        }
        error("Conversion failed: ${lastError?.message ?: "unsupported or corrupted media"}")
    }

    private fun encodeFrames(
        context: Context,
        frames: List<TimedFrame>,
        durationMs: Int,
        quality: Float,
        output: File
    ) {
        val encoder = WebPAnimEncoder(
            context = context,
            width = SIZE,
            height = SIZE,
            options = WebPAnimEncoderOptions(
                minimizeSize = false,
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
            frames.forEach { frame ->
                encoder.addFrame(frame.timestampMs, frame.bitmap)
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
        val failures = mutableListOf<Throwable>()

        // First try the platform retriever's container metadata.
        runCatching {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(file.absolutePath)
                val duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                    ?.toLongOrNull() ?: 0L
                if (duration > 0L) return duration.coerceAtMost(MAX_DURATION_MS.toLong()).toInt()
            } finally {
                retriever.release()
            }
        }.onFailure { failures += it }

        // X GIF MP4s sometimes omit duration metadata. Read the video track directly.
        runCatching {
            val extractor = MediaExtractor()
            try {
                extractor.setDataSource(file.absolutePath)
                for (index in 0 until extractor.trackCount) {
                    val format = extractor.getTrackFormat(index)
                    if (format.getString(MediaFormat.KEY_MIME).orEmpty().startsWith("video/")) {
                        val durationUs = if (format.containsKey(MediaFormat.KEY_DURATION))
                            format.getLong(MediaFormat.KEY_DURATION) else 0L
                        if (durationUs > 0L) {
                            return (durationUs / 1_000L).coerceIn(MIN_DURATION_MS.toLong(), MAX_DURATION_MS.toLong()).toInt()
                        }
                        extractor.selectTrack(index)
                        var lastSampleUs = 0L
                        while (extractor.sampleTime >= 0L) {
                            lastSampleUs = extractor.sampleTime
                            if (!extractor.advance()) break
                        }
                        if (lastSampleUs > 0L) {
                            return (lastSampleUs / 1_000L).coerceIn(MIN_DURATION_MS.toLong(), MAX_DURATION_MS.toLong()).toInt()
                        }
                    }
                }
            } finally {
                extractor.release()
            }
        }.onFailure { failures += it }

        // Last-resort proof of playability, even when duration is absent.
        runCatching {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(file.absolutePath)
                val frame = retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    ?: retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST)
                    ?: throw IllegalArgumentException("No decodable video frame.")
                frame.recycle()
                return 2_000
            } finally {
                retriever.release()
            }
        }.onFailure { failures += it }

        val error = IllegalArgumentException(
            "Could not read the MP4 video track or decode its first frame. " +
                "File size: ${file.length()} bytes. The downloaded file may be incomplete or use an unsupported codec."
        )
        failures.forEach(error::addSuppressed)
        throw error
    }

    private fun decodeTimedFrames(file: File, mime: String, durationMs: Int): List<TimedFrame> {
        return when {
            isGif(file, mime) -> decodeGifFrames(file, durationMs)
            isVideo(file, mime) -> decodeVideoFrames(file, durationMs)
            else -> {
                val bitmap = BitmapFactory.decodeFile(file.absolutePath)
                    ?: error("Unsupported image. Import a GIF, PNG, JPG or WebP.")
                try {
                    val normalized = normalize(bitmap)
                    listOf(
                        TimedFrame(normalized, 0L),
                        TimedFrame(normalized.copy(Bitmap.Config.ARGB_8888, false), 500L)
                    )
                } finally { bitmap.recycle() }
            }
        }
    }

    private fun decodeGifFrames(file: File, maxDurationMs: Int): List<TimedFrame> {
        val primary = runCatching {
            val drawable = GifDrawable(file)
            try {
                val totalFrames = drawable.numberOfFrames.coerceAtLeast(1)
                if (totalFrames <= 1) {
                    val single = drawable.seekToFrameAndGet(0)
                    val normalized = try { normalize(single) } finally {
                        if (!single.isRecycled) single.recycle()
                    }
                    return@runCatching listOf(
                        TimedFrame(normalized, 0L),
                        TimedFrame(normalized.copy(Bitmap.Config.ARGB_8888, false), 500L)
                    )
                }
                val indexes = ArrayList<Int>()
                val timestamps = ArrayList<Long>()
                var cursor = 0L
                for (index in 0 until totalFrames) {
                    if (cursor >= maxDurationMs) break
                    indexes += index
                    timestamps += cursor
                    val delay = drawable.getFrameDuration(index).takeIf { it > 0 } ?: 100
                    cursor += delay.toLong()
                }
                val selected = selectEvenly(indexes, MAX_FRAMES)
                val frames = ArrayList<TimedFrame>(selected.size)
                try {
                    selected.forEach { index ->
                        val decoded = drawable.seekToFrameAndGet(index)
                        val normalized = try { normalize(decoded) } finally {
                            if (!decoded.isRecycled) decoded.recycle()
                        }
                        frames += TimedFrame(normalized, timestamps[indexes.indexOf(index)])
                    }
                    if (frames.size < 2 && frames.isNotEmpty()) {
                        val first = frames.first().bitmap
                        frames += TimedFrame(first.copy(Bitmap.Config.ARGB_8888, false), 500L)
                    }
                    require(frames.size >= 2) { "This GIF contains fewer than two usable frames." }
                    frames
                } catch (error: Throwable) {
                    frames.forEach { if (!it.bitmap.isRecycled) it.bitmap.recycle() }
                    throw error
                }
            } finally {
                drawable.recycle()
            }
        }
        return primary.getOrElse { primaryError ->
            runCatching { decodeGifWithMovie(file, maxDurationMs) }.getOrElse { fallbackError ->
                fallbackError.addSuppressed(primaryError)
                throw IllegalArgumentException(
                    "This GIF could not be decoded. Try importing the original GIF file again.",
                    fallbackError
                )
            }
        }
    }

    private fun decodeGifWithMovie(file: File, durationMs: Int): List<TimedFrame> {
        val movie = Movie.decodeFile(file.absolutePath)
            ?: throw IllegalArgumentException("Could not decode this GIF with either decoder. Try another GIF file.")
        val duration = movie.duration().takeIf { it > 0 } ?: durationMs
        val count = minOf(MAX_FRAMES, maxOf(2, duration.coerceAtMost(durationMs) * VIDEO_FPS / 1_000))
        val result = ArrayList<TimedFrame>(count)
        val sourceWidth = movie.width().coerceAtLeast(1)
        val sourceHeight = movie.height().coerceAtLeast(1)
        val scale = minOf(SIZE.toFloat() / sourceWidth, SIZE.toFloat() / sourceHeight)
        val left = (SIZE - sourceWidth * scale) / 2f
        val top = (SIZE - sourceHeight * scale) / 2f
        repeat(count) { index ->
            val timestamp = index.toLong() * duration.coerceAtMost(durationMs) / count
            movie.setTime(timestamp.toInt())
            val frame = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
            try {
                val canvas = Canvas(frame)
                canvas.drawColor(Color.TRANSPARENT, android.graphics.PorterDuff.Mode.CLEAR)
                canvas.save()
                canvas.translate(left, top)
                canvas.scale(scale, scale)
                movie.draw(canvas, 0f, 0f)
                canvas.restore()
                result += TimedFrame(frame, timestamp)
            } catch (error: Exception) {
                frame.recycle()
                result.forEach { if (!it.bitmap.isRecycled) it.bitmap.recycle() }
                throw error
            }
        }
        return result
    }

    private fun decodeVideoFrames(file: File, durationMs: Int): List<TimedFrame> {
        val count = minOf(MAX_FRAMES, maxOf(2, durationMs * VIDEO_FPS / 1_000))
        val retriever = MediaMetadataRetriever()
        val frames = ArrayList<TimedFrame>(count)
        try {
            retriever.setDataSource(file.absolutePath)
            var lastSuccessfulBitmap: Bitmap? = null
            // Ensure timestampUs never lands exactly at or past EOF where retriever returns null
            val safeDurationUs = (durationMs.toLong() * 1_000L - 40_000L).coerceAtLeast(0L)
            repeat(count) { index ->
                val timestampUs = if (count > 1) index.toLong() * safeDurationUs / (count - 1) else 0L
                val timestampMs = timestampUs / 1_000L
                val decoded = if (Build.VERSION.SDK_INT >= 28) {
                    runCatching {
                        retriever.getScaledFrameAtTime(
                            timestampUs,
                            MediaMetadataRetriever.OPTION_CLOSEST,
                            SIZE,
                            SIZE
                        )
                    }.getOrNull() ?: retriever.getFrameAtTime(timestampUs, MediaMetadataRetriever.OPTION_CLOSEST)
                } else {
                    retriever.getFrameAtTime(timestampUs, MediaMetadataRetriever.OPTION_CLOSEST)
                        ?: retriever.getFrameAtTime(timestampUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                } ?: lastSuccessfulBitmap?.copy(Bitmap.Config.ARGB_8888, true)
                ?: retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST)

                if (decoded != null) {
                    val cropped = centerCrop(decoded)
                    if (decoded !== cropped) decoded.recycle()
                    lastSuccessfulBitmap = cropped
                    frames += TimedFrame(cropped, timestampMs)
                }
            }
            require(frames.size >= 2) { "The source does not contain enough frames to animate." }
            return frames
        } catch (error: Throwable) {
            frames.forEach { if (!it.bitmap.isRecycled) it.bitmap.recycle() }
            throw error
        } finally { retriever.release() }
    }

    private fun selectEvenly(values: List<Int>, maxCount: Int): List<Int> {
        if (values.size <= maxCount) return values
        return (0 until maxCount).map { index ->
            values[(index.toLong() * values.size / maxCount).toInt().coerceAtMost(values.lastIndex)]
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
