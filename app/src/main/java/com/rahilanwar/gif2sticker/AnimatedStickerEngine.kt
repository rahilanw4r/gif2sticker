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
import android.media.MediaCodec
import android.media.MediaCodec.BufferInfo
import android.media.Image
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
 * Bounded-work animated WebP conversion. Decode once, then use a fixed quality fallback ladder.
 */
object AnimatedStickerEngine {
    private const val SIZE = 512
    private const val MAX_BYTES = 500 * 1024L
    private const val MAX_DURATION_MS = 10_000
    private const val MIN_DURATION_MS = 200
    // Keep substantially more temporal samples than the old 12-frame cap.
    // Bounded frame budget: up to 20 fps for short clips, capped for WhatsApp's 10s limit.
    private const val MAX_FRAMES = 60
    private const val VIDEO_FPS = 20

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
            // Bounded quality passes keep frame timing fixed while trying to meet the 500 KB limit.
            for (quality in listOf(64f, 48f, 32f, 20f)) {
                output.delete()
                try {
                    encodeFrames(context, frames, duration, quality, output)
                    lastSize = output.length()
                    validateAnimatedWebp(output)
                    if (lastSize in 1..MAX_BYTES) return output
                    lastError = IllegalArgumentException("Animated WebP is larger than 500 KB.")
                } catch (error: Exception) {
                    lastError = error
                    break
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
                    method = 3,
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
        runCatching {
            MediaMetadataRetriever().let { retriever ->
                try {
                    retriever.setDataSource(file.absolutePath)
                    val duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                        ?.toLongOrNull() ?: 0L
                    if (duration > 0L) return duration.coerceAtMost(MAX_DURATION_MS.toLong()).toInt()
                } finally { retriever.release() }
            }
        }.onFailure { failures += it }

        // Read the MP4 track directly. A valid track can exist even when the
        // container omits duration metadata, so do not reject it prematurely.
        runCatching {
            MediaExtractor().let { extractor ->
                try {
                    extractor.setDataSource(file.absolutePath)
                    for (index in 0 until extractor.trackCount) {
                        val format = extractor.getTrackFormat(index)
                        val mime = format.getString(MediaFormat.KEY_MIME).orEmpty()
                        if (!mime.startsWith("video/")) continue
                        val durationUs = if (format.containsKey(MediaFormat.KEY_DURATION))
                            format.getLong(MediaFormat.KEY_DURATION) else 0L
                        if (durationUs > 0L) {
                            return (durationUs / 1_000L).coerceIn(MIN_DURATION_MS.toLong(), MAX_DURATION_MS.toLong()).toInt()
                        }
                        extractor.selectTrack(index)
                        var lastSampleUs = 0L
                        var samples = 0
                        while (extractor.sampleTime >= 0L && samples < 2_000 && lastSampleUs < MAX_DURATION_MS * 1_000L) {
                            lastSampleUs = extractor.sampleTime
                            samples++
                            if (!extractor.advance()) break
                        }
                        if (lastSampleUs > 0L) {
                            return (lastSampleUs / 1_000L).coerceIn(MIN_DURATION_MS.toLong(), MAX_DURATION_MS.toLong()).toInt()
                        }
                        // Track metadata is enough to attempt MediaCodec decoding;
                        // some short X loops report no duration/sample timestamps.
                        return 2_000
                    }
                    throw IllegalArgumentException("MP4 container has no video track (tracks=${extractor.trackCount}).")
                } finally { extractor.release() }
            }
        }.onFailure { failures += it }

        val details = failures.joinToString("; ") { error ->
            "${error.javaClass.simpleName}: ${error.message ?: "no detail"}"
        }.ifBlank { "No video track metadata was available." }
        throw IllegalArgumentException(
            "Cannot inspect this downloaded video ( ${file.length()} bytes ). Decoder details: $details",
            failures.firstOrNull()
        )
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
        val retrieverFailure: Throwable
        val frames = ArrayList<TimedFrame>()
        try {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(file.absolutePath)
                val count = minOf(MAX_FRAMES, maxOf(2, durationMs * VIDEO_FPS / 1_000))
                var last: Bitmap? = null
                val safeDurationUs = (durationMs.toLong() * 1_000L - 40_000L).coerceAtLeast(0L)
                repeat(count) { index ->
                    val timestampUs = if (count > 1) index.toLong() * safeDurationUs / (count - 1) else 0L
                    val decoded = if (Build.VERSION.SDK_INT >= 28) {
                        runCatching { retriever.getScaledFrameAtTime(timestampUs, MediaMetadataRetriever.OPTION_CLOSEST, SIZE, SIZE) }
                            .getOrNull() ?: retriever.getFrameAtTime(timestampUs, MediaMetadataRetriever.OPTION_CLOSEST)
                    } else {
                        retriever.getFrameAtTime(timestampUs, MediaMetadataRetriever.OPTION_CLOSEST)
                            ?: retriever.getFrameAtTime(timestampUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    } ?: last?.copy(Bitmap.Config.ARGB_8888, true)
                    if (decoded != null) {
                        val cropped = centerCrop(decoded)
                        if (decoded !== cropped) decoded.recycle()
                        last = cropped
                        frames += TimedFrame(cropped, timestampUs / 1_000L)
                    }
                }
                if (frames.size >= 2) return frames
                frames.forEach { if (!it.bitmap.isRecycled) it.bitmap.recycle() }
                throw IllegalArgumentException("Android retriever returned fewer than two frames.")
            } finally { retriever.release() }
        } catch (error: Throwable) {
            frames.forEach { if (!it.bitmap.isRecycled) it.bitmap.recycle() }
            retrieverFailure = error
        }

        // Independent platform decoder path: MediaExtractor feeds MediaCodec,
        // and decoded YUV output images are converted to RGB bitmaps.
        return try {
            decodeVideoWithMediaCodec(file, durationMs)
        } catch (codecError: Throwable) {
            codecError.addSuppressed(retrieverFailure)
            throw IllegalArgumentException(
                "Video decoding failed. MediaCodec: ${codecError.javaClass.simpleName}: ${codecError.message}; " +
                    "MediaMetadataRetriever: ${retrieverFailure.javaClass.simpleName}: ${retrieverFailure.message}",
                codecError
            )
        }
    }

    private fun decodeVideoWithMediaCodec(file: File, durationMs: Int): List<TimedFrame> {
        val extractor = MediaExtractor()
        var decoder: MediaCodec? = null
        val frames = ArrayList<TimedFrame>()
        try {
            extractor.setDataSource(file.absolutePath)
            var track = -1
            var format: MediaFormat? = null
            for (index in 0 until extractor.trackCount) {
                val candidate = extractor.getTrackFormat(index)
                if (candidate.getString(MediaFormat.KEY_MIME).orEmpty().startsWith("video/")) {
                    track = index
                    format = candidate
                    break
                }
            }
            require(track >= 0) { "No decodable video track found in MP4." }
            val trackFormat = format ?: error("Video track format is unavailable.")
            val mime = trackFormat.getString(MediaFormat.KEY_MIME)!!
            val codec = MediaCodec.createDecoderByType(mime)
            decoder = codec
            codec.configure(trackFormat, null, null, 0)
            codec.start()
            extractor.selectTrack(track)

            val info = BufferInfo()
            var inputEnded = false
            var outputEnded = false
            var nextTargetUs = 0L
            val targetFrameCount = minOf(MAX_FRAMES, maxOf(2, durationMs * VIDEO_FPS / 1_000))
            val intervalUs = (durationMs.toLong() * 1_000L / (targetFrameCount - 1)).coerceAtLeast(1L)
            var iterations = 0
            while (!outputEnded && frames.size < targetFrameCount && iterations++ < 200_000) {
                if (!inputEnded) {
                    val inputIndex = codec.dequeueInputBuffer(10_000)
                    if (inputIndex >= 0) {
                        val input = codec.getInputBuffer(inputIndex)!!
                        input.clear()
                        val size = extractor.readSampleData(input, 0)
                        if (size < 0) {
                            codec.queueInputBuffer(inputIndex, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputEnded = true
                        } else {
                            codec.queueInputBuffer(inputIndex, 0, size, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }

                val outputIndex = codec.dequeueOutputBuffer(info, 10_000)
                when {
                    outputIndex >= 0 -> {
                        if (info.size > 0 && info.presentationTimeUs >= nextTargetUs && frames.size < MAX_FRAMES) {
                            val image = codec.getOutputImage(outputIndex)
                            if (image != null) {
                                try {
                                    val bitmap = imageToBitmap(image)
                                    frames += TimedFrame(centerCrop(bitmap).also { bitmap.recycle() }, info.presentationTimeUs / 1_000L)
                                    nextTargetUs = info.presentationTimeUs + intervalUs
                                } finally { image.close() }
                            }
                        }
                        outputEnded = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                        codec.releaseOutputBuffer(outputIndex, false)
                    }
                    outputIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> Unit
                }
            }
            require(frames.size >= 2) { "MediaCodec decoded only ${frames.size} usable frame(s) from $mime." }
            return frames
        } catch (error: Throwable) {
            frames.forEach { if (!it.bitmap.isRecycled) it.bitmap.recycle() }
            throw error
        } finally {
            runCatching { decoder?.stop() }
            runCatching { decoder?.release() }
            extractor.release()
        }
    }

    private fun imageToBitmap(image: Image): Bitmap {
        require(image.format == android.graphics.ImageFormat.YUV_420_888) {
            "Unsupported decoder output image format: ${image.format}."
        }
        val width = image.width
        val height = image.height
        val yPlane = image.planes[0]
        val uPlane = image.planes[1]
        val vPlane = image.planes[2]
        val yBuffer = yPlane.buffer
        val uBuffer = uPlane.buffer
        val vBuffer = vPlane.buffer
        val pixels = IntArray(width * height)
        for (row in 0 until height) {
            for (col in 0 until width) {
                val y = yBuffer.get(row * yPlane.rowStride + col * yPlane.pixelStride).toInt() and 0xff
                val uvRow = row / 2
                val uvCol = col / 2
                val u = (uBuffer.get(uvRow * uPlane.rowStride + uvCol * uPlane.pixelStride).toInt() and 0xff) - 128
                val v = (vBuffer.get(uvRow * vPlane.rowStride + uvCol * vPlane.pixelStride).toInt() and 0xff) - 128
                val yy = (y - 16).coerceAtLeast(0)
                val r = ((298 * yy + 409 * v + 128) shr 8).coerceIn(0, 255)
                val g = ((298 * yy - 100 * u - 208 * v + 128) shr 8).coerceIn(0, 255)
                val b = ((298 * yy + 516 * u + 128) shr 8).coerceIn(0, 255)
                pixels[row * width + col] = (0xff shl 24) or (r shl 16) or (g shl 8) or b
            }
        }
        return Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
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
