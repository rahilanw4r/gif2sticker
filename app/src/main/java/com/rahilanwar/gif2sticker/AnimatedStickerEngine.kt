package com.rahilanwar.gif2sticker

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.ImageFormat
import android.graphics.Movie
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.Rect
import android.media.Image
import android.media.MediaCodec
import android.media.MediaCodec.BufferInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import com.aureusapps.android.webpandroid.encoder.WebPAnimEncoder
import com.aureusapps.android.webpandroid.encoder.WebPAnimEncoderOptions
import com.aureusapps.android.webpandroid.encoder.WebPConfig
import com.aureusapps.android.webpandroid.encoder.WebPMuxAnimParams
import com.aureusapps.android.webpandroid.encoder.WebPPreset
import pl.droidsonroids.gif.GifDrawable
import java.io.File

enum class FramingMode(val label: String) {
    FIT("Fit"),
    CROP("Crop")
}

enum class QualityPreset(
    val label: String,
    val maxFrames: Int,
    val qualityLadder: List<Float>
) {
    HIGH("High detail", 60, listOf(68f, 48f, 32f)),
    BALANCED("Balanced", 48, listOf(58f, 38f, 24f)),
    COMPACT("Compact", 30, listOf(48f, 30f, 18f))
}

data class ConversionOptions(
    val framing: FramingMode = FramingMode.FIT,
    val videoDefaultCrop: Boolean = true,
    val quality: QualityPreset = QualityPreset.BALANCED,
    val trimStartMs: Long = 0L,
    val trimEndMs: Long = AnimatedStickerEngine.MAX_DURATION_MS.toLong()
)

data class WebpInfo(
    val width: Int = 0,
    val height: Int = 0,
    val frameCount: Int = 1,
    val animated: Boolean = false
)

/**
 * Fast, bounded-work animated and static WebP sticker conversion targeting
 * WhatsApp's 512x512, <= 500 KB, <= 10 s specification with adaptive size-ratio
 * quality fitting.
 */
object AnimatedStickerEngine {
    const val SIZE = 512
    const val MAX_BYTES = 500 * 1024L
    const val MAX_DURATION_MS = 10_000
    const val MIN_DURATION_MS = 200
    private const val MIN_FRAME_DURATION_MS = 8L
    private const val VIDEO_FPS = 20

    private data class TimedFrame(val bitmap: Bitmap, val timestampMs: Long)

    fun encodeStatic(
        source: File,
        output: File,
        framing: FramingMode = FramingMode.FIT
    ): File {
        require(source.isFile && source.length() > 0L) { "Source image is missing or empty." }
        output.parentFile?.mkdirs()

        val decoded = decodeStaticBitmap(source)
        val normalized = try {
            placeOnCanvas(decoded, framing)
        } finally {
            decoded.recycle()
        }
        try {
            val format = if (Build.VERSION.SDK_INT >= 30) {
                Bitmap.CompressFormat.WEBP_LOSSY
            } else {
                @Suppress("DEPRECATION")
                Bitmap.CompressFormat.WEBP
            }
            for (quality in listOf(94, 84, 74, 62, 50, 38, 26)) {
                output.delete()
                output.outputStream().use { stream ->
                    check(normalized.compress(format, quality, stream)) { "Image encoding failed." }
                }
                if (output.length() in 1..MAX_BYTES) return output
            }
        } finally {
            normalized.recycle()
        }
        output.delete()
        error("This image could not fit WhatsApp's 500 KB sticker limit. Try cropping it.")
    }

    fun encode(
        context: Context,
        source: File,
        mime: String,
        output: File,
        options: ConversionOptions = ConversionOptions(),
        isCancelled: () -> Boolean = { false },
        onProgress: (Float, String) -> Unit = { _, _ -> }
    ): File {
        require(source.isFile && source.length() > 0L) { "Source media is missing or empty." }
        output.parentFile?.mkdirs()

        val gif = isGif(source, mime)
        val video = !gif && isVideo(source, mime)
        val framing = if (video && options.videoDefaultCrop && options.framing == FramingMode.FIT) {
            FramingMode.CROP
        } else {
            options.framing
        }

        val sourceDuration = when {
            gif -> gifDuration(source)
            video -> videoDuration(source)
            else -> 1_000
        }

        val startMs = options.trimStartMs.coerceIn(0L, (sourceDuration - MIN_DURATION_MS).coerceAtLeast(0).toLong()).toInt()
        val endMs = options.trimEndMs
            .coerceAtMost(sourceDuration.toLong())
            .coerceAtMost((startMs + MAX_DURATION_MS).toLong())
            .coerceAtLeast((startMs + MIN_DURATION_MS).coerceAtMost(sourceDuration).toLong())
            .toInt()
        val duration = (endMs - startMs).coerceIn(MIN_DURATION_MS, MAX_DURATION_MS)

        if (isCancelled()) throw java.util.concurrent.CancellationException("Cancelled")
        onProgress(0.15f, "Decoding frames…")
        val maxFrames = options.quality.maxFrames
        val frames = decodeTimedFrames(source, mime, startMs, endMs, duration, framing, maxFrames)

        var lastSize = 0L
        var lastError: Throwable? = null

        try {
            // Fast bounded plan (max 5 passes instead of 30):
            // 1. Try full decoded frames at the preset's starting quality.
            // 2. If over 500 KB, jump quality proportionally using the size ratio.
            // 3. Only reduce frame count if full frames still exceed 500 KB.
            val startQuality = options.quality.qualityLadder.firstOrNull() ?: 58f
            val plan = mutableListOf(frames.size to startQuality)
            var index = 0
            while (index < plan.size) {
                if (isCancelled()) {
                    output.delete()
                    throw java.util.concurrent.CancellationException("Cancelled")
                }
                val (targetCount, quality) = plan[index]
                index++
                val subset = if (targetCount >= frames.size) frames else selectEvenlyItems(frames, targetCount)
                val pct = 0.25f + 0.70f * (index.toFloat() / 5f).coerceAtMost(1f)
                onProgress(pct.coerceAtMost(0.95f), "Encoding (${subset.size}f · q${quality.toInt()})…")
                output.delete()
                try {
                    encodeFrames(context, subset, duration, quality, output)
                    if (isCancelled()) {
                        output.delete()
                        throw java.util.concurrent.CancellationException("Cancelled")
                    }
                    lastSize = output.length()
                    validateAnimatedWebp(output)
                    if (lastSize in 1..MAX_BYTES) {
                        onProgress(1f, "Done")
                        return output
                    }
                    lastError = IllegalArgumentException("Animated WebP exceeded 500 KB (${lastSize / 1024} KB).")
                    // Add next adaptive step based on how far over 500 KB we landed.
                    if (plan.size == 1 && lastSize > MAX_BYTES) {
                        val ratio = MAX_BYTES.toFloat() / lastSize.toFloat()
                        val jumpedQ = (quality * ratio * 0.90f).coerceIn(18f, 44f)
                        plan += frames.size to jumpedQ
                        if (frames.size > 32) plan += 32 to 34f
                        if (frames.size > 22) plan += 22 to 22f
                        if (frames.size > 16) plan += 16 to 14f
                    }
                } catch (cancel: java.util.concurrent.CancellationException) {
                    output.delete()
                    throw cancel
                } catch (error: Exception) {
                    lastError = error
                    if (lastSize == 0L) break
                }
            }
        } finally {
            frames.forEach { if (!it.bitmap.isRecycled) it.bitmap.recycle() }
        }

        output.delete()
        if (lastSize > MAX_BYTES) {
            error("This clip exceeded WhatsApp's 500 KB limit even after compression. Try trimming it shorter.")
        }
        error("Conversion failed: ${lastError?.message ?: "unsupported or corrupted media"}")
    }

    /** Streaming RIFF/WEBP chunk parser that never loads the entire file into memory. */
    fun readWebpInfo(file: File): WebpInfo = runCatching {
        val length = file.length()
        if (length < 16L) return@runCatching WebpInfo()
        file.inputStream().use { input ->
            val header = ByteArray(12)
            if (input.read(header) != 12 ||
                String(header, 0, 4, Charsets.US_ASCII) != "RIFF" ||
                String(header, 8, 4, Charsets.US_ASCII) != "WEBP"
            ) {
                return@runCatching WebpInfo()
            }
            var offset = 12L
            var hasAnim = false
            var frameCount = 0
            var width = 0
            var height = 0
            val chunk = ByteArray(8)
            val vp8x = ByteArray(10)
            while (offset + 8L <= length) {
                input.channel.position(offset)
                if (input.read(chunk) != 8) break
                val type = String(chunk, 0, 4, Charsets.US_ASCII)
                val size = (chunk[4].toLong() and 0xFFL) or
                    ((chunk[5].toLong() and 0xFFL) shl 8) or
                    ((chunk[6].toLong() and 0xFFL) shl 16) or
                    ((chunk[7].toLong() and 0xFFL) shl 24)
                if (size < 0L || offset + 8L + size > length) break
                when (type) {
                    "VP8X" -> if (size >= 10L && input.read(vp8x) == 10) {
                        width = 1 + ((vp8x[4].toInt() and 0xFF) or ((vp8x[5].toInt() and 0xFF) shl 8) or ((vp8x[6].toInt() and 0xFF) shl 16))
                        height = 1 + ((vp8x[7].toInt() and 0xFF) or ((vp8x[8].toInt() and 0xFF) shl 8) or ((vp8x[9].toInt() and 0xFF) shl 16))
                    }
                    "ANIM" -> hasAnim = true
                    "ANMF" -> frameCount++
                }
                offset += 8L + size + (size and 1L)
            }
            if (width == 0 || height == 0) {
                val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(file.absolutePath, opts)
                width = opts.outWidth.coerceAtLeast(0)
                height = opts.outHeight.coerceAtLeast(0)
            }
            WebpInfo(
                width = width,
                height = height,
                frameCount = if (hasAnim) frameCount else 1,
                animated = hasAnim && frameCount >= 2
            )
        }
    }.getOrDefault(WebpInfo())

    fun isAnimatedWebp(file: File): Boolean = readWebpInfo(file).animated

    private fun decodeStaticBitmap(source: File): Bitmap {
        if (Build.VERSION.SDK_INT >= 28) {
            runCatching {
                val imageSource = ImageDecoder.createSource(source)
                return ImageDecoder.decodeBitmap(imageSource) { decoder, _, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    decoder.isMutableRequired = false
                }
            }
        }
        return BitmapFactory.decodeFile(source.absolutePath)
            ?: error("This image could not be decoded. Try a JPG, PNG, HEIC, or static WebP.")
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
                    method = 2,
                    alphaQuality = 85,
                    exact = false,
                    threadLevel = 1
                ),
                preset = WebPPreset.WEBP_PRESET_PICTURE
            )
            // Sort by presentation timestamp to eliminate B-frame jitter, then
            // normalize frame 0 to 0ms and enforce >= 8ms spacing (WhatsApp spec).
            val ordered = frames.sortedBy { it.timestampMs }
            val originMs = ordered.firstOrNull()?.timestampMs ?: 0L
            var lastTs = -MIN_FRAME_DURATION_MS
            ordered.forEachIndexed { index, frame ->
                val rel = (frame.timestampMs - originMs).coerceAtLeast(0L)
                val ts = if (index == 0) 0L else maxOf(rel, lastTs + MIN_FRAME_DURATION_MS)
                lastTs = ts
                encoder.addFrame(ts, frame.bitmap)
            }
            val avgDeltaMs = if (ordered.size > 1) {
                (lastTs / (ordered.size - 1)).coerceIn(MIN_FRAME_DURATION_MS, 250L)
            } else {
                100L
            }
            // Close the loop seamlessly right after the final frame instead of freezing on it.
            val finalDuration = (lastTs + avgDeltaMs).coerceAtLeast(MIN_DURATION_MS.toLong())
            encoder.assemble(finalDuration, Uri.fromFile(output))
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
        @Suppress("DEPRECATION")
        val movie = Movie.decodeFile(file.absolutePath)
            ?: throw IllegalArgumentException("This GIF is invalid or cannot be decoded.")
        return movie.duration().takeIf { it > 0 } ?: 1_000
    }

    private fun videoDuration(file: File): Int {
        val failures = mutableListOf<Throwable>()
        runCatching {
            val retriever = MediaMetadataRetriever()
            try {
                runCatching { java.io.FileInputStream(file).use { retriever.setDataSource(it.fd) } }
                    .onFailure { retriever.setDataSource(file.absolutePath) }
                val duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                    ?.toLongOrNull() ?: 0L
                if (duration > 0L) return duration.toInt()
            } finally {
                retriever.release()
            }
        }.onFailure { failures += it }

        runCatching {
            val extractor = MediaExtractor()
            try {
                runCatching { java.io.FileInputStream(file).use { extractor.setDataSource(it.fd) } }
                    .onFailure { extractor.setDataSource(file.absolutePath) }
                for (index in 0 until extractor.trackCount) {
                    val format = extractor.getTrackFormat(index)
                    val mime = format.getString(MediaFormat.KEY_MIME).orEmpty()
                    if (!mime.startsWith("video/")) continue
                    val durationUs = if (format.containsKey(MediaFormat.KEY_DURATION)) {
                        format.getLong(MediaFormat.KEY_DURATION)
                    } else 0L
                    if (durationUs > 0L) {
                        return (durationUs / 1_000L).coerceAtLeast(MIN_DURATION_MS.toLong()).toInt()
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
                        return (lastSampleUs / 1_000L).coerceAtLeast(MIN_DURATION_MS.toLong()).toInt()
                    }
                    return 2_000
                }
                throw IllegalArgumentException("Container has no video track.")
            } finally {
                extractor.release()
            }
        }.onFailure { failures += it }

        // Pure-Kotlin MP4 box fallback for valid X tweet_video loops whose
        // tracks Android's MediaMetadataRetriever/MediaExtractor fail to expose.
        val mp4 = com.rahilanwar.gif2sticker.data.Mp4Demuxer.inspect(file)
        if (mp4.durationMs > 0L) {
            return mp4.durationMs.toInt()
        }
        if (mp4.hasValidVideoStructure) {
            return 2_000
        }

        val diag = mp4.diagnosticSummary().ifBlank { "no MP4 video track" }
        throw IllegalArgumentException(
            "Cannot read video duration (${file.length()} bytes · $diag).",
            failures.firstOrNull()
        )
    }

    private fun decodeTimedFrames(
        file: File,
        mime: String,
        startMs: Int,
        endMs: Int,
        durationMs: Int,
        framing: FramingMode,
        maxFrames: Int
    ): List<TimedFrame> = when {
        isGif(file, mime) -> decodeGifFrames(file, startMs, endMs, framing, maxFrames)
        isVideo(file, mime) -> decodeVideoFrames(file, startMs, durationMs, framing, maxFrames)
        else -> {
            val bitmap = decodeStaticBitmap(file)
            try {
                val normalized = placeOnCanvas(bitmap, framing)
                listOf(
                    TimedFrame(normalized, 0L),
                    TimedFrame(normalized.copy(Bitmap.Config.ARGB_8888, false), 500L)
                )
            } finally {
                bitmap.recycle()
            }
        }
    }

    private fun decodeGifFrames(
        file: File,
        startMs: Int,
        endMs: Int,
        framing: FramingMode,
        maxFrames: Int
    ): List<TimedFrame> {
        val primary = runCatching {
            val drawable = GifDrawable(file)
            try {
                val totalFrames = drawable.numberOfFrames.coerceAtLeast(1)
                if (totalFrames <= 1) {
                    val single = drawable.seekToFrameAndGet(0)
                    val normalized = try { placeOnCanvas(single, framing) } finally {
                        if (!single.isRecycled) single.recycle()
                    }
                    return@runCatching listOf(
                        TimedFrame(normalized, 0L),
                        TimedFrame(normalized.copy(Bitmap.Config.ARGB_8888, false), 500L)
                    )
                }

                val entries = ArrayList<Pair<Int, Long>>()
                var cursor = 0L
                for (index in 0 until totalFrames) {
                    val delay = drawable.getFrameDuration(index).takeIf { it >= MIN_FRAME_DURATION_MS } ?: 100
                    if (cursor >= endMs) break
                    if (cursor >= startMs) {
                        entries += index to (cursor - startMs)
                    }
                    cursor += delay.toLong()
                }
                if (entries.isEmpty()) entries += 0 to 0L

                val selected = selectEvenlyItems(entries, maxFrames)
                val frames = ArrayList<TimedFrame>(selected.size)
                try {
                    selected.forEach { (index, relativeTs) ->
                        val decoded = drawable.seekToFrameAndGet(index)
                        val normalized = try { placeOnCanvas(decoded, framing) } finally {
                            if (!decoded.isRecycled) decoded.recycle()
                        }
                        frames += TimedFrame(normalized, relativeTs)
                    }
                    if (frames.size < 2) {
                        val first = frames.first().bitmap
                        frames += TimedFrame(first.copy(Bitmap.Config.ARGB_8888, false), 500L)
                    }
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
            runCatching { decodeGifWithMovie(file, startMs, endMs - startMs, framing, maxFrames) }.getOrElse { fallbackError ->
                fallbackError.addSuppressed(primaryError)
                throw IllegalArgumentException(
                    "This GIF could not be decoded. Try importing the original GIF file again.",
                    fallbackError
                )
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun decodeGifWithMovie(
        file: File,
        startMs: Int,
        durationMs: Int,
        framing: FramingMode,
        maxFrames: Int
    ): List<TimedFrame> {
        val movie = Movie.decodeFile(file.absolutePath)
            ?: throw IllegalArgumentException("Could not decode this GIF with either decoder.")
        val safeDuration = durationMs.coerceAtLeast(MIN_DURATION_MS)
        val count = minOf(maxFrames, maxOf(2, safeDuration * VIDEO_FPS / 1_000))
        val sourceWidth = movie.width().coerceAtLeast(1)
        val sourceHeight = movie.height().coerceAtLeast(1)
        val scale = if (framing == FramingMode.CROP) {
            maxOf(SIZE.toFloat() / sourceWidth, SIZE.toFloat() / sourceHeight)
        } else {
            minOf(SIZE.toFloat() / sourceWidth, SIZE.toFloat() / sourceHeight)
        }
        val left = (SIZE - sourceWidth * scale) / 2f
        val top = (SIZE - sourceHeight * scale) / 2f
        val result = ArrayList<TimedFrame>(count)
        repeat(count) { index ->
            val relTs = index.toLong() * safeDuration / count
            movie.setTime((startMs + relTs).toInt())
            val frame = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
            try {
                val canvas = Canvas(frame)
                canvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
                canvas.save()
                canvas.translate(left, top)
                canvas.scale(scale, scale)
                movie.draw(canvas, 0f, 0f)
                canvas.restore()
                result += TimedFrame(frame, relTs)
            } catch (error: Exception) {
                frame.recycle()
                result.forEach { if (!it.bitmap.isRecycled) it.bitmap.recycle() }
                throw error
            }
        }
        return result
    }

    private fun decodeVideoFrames(
        file: File,
        startMs: Int,
        durationMs: Int,
        framing: FramingMode,
        maxFrames: Int
    ): List<TimedFrame> {
        val retrieverFailure: Throwable
        val frames = ArrayList<TimedFrame>()
        try {
            val retriever = MediaMetadataRetriever()
            try {
                runCatching { java.io.FileInputStream(file).use { retriever.setDataSource(it.fd) } }
                    .onFailure { retriever.setDataSource(file.absolutePath) }
                val count = minOf(maxFrames, maxOf(2, durationMs * VIDEO_FPS / 1_000))
                var last: Bitmap? = null
                val startUs = startMs.toLong() * 1_000L
                val safeSpanUs = (durationMs.toLong() * 1_000L - 40_000L).coerceAtLeast(0L)
                repeat(count) { index ->
                    val relUs = if (count > 1) index.toLong() * safeSpanUs / (count - 1) else 0L
                    val timestampUs = startUs + relUs
                    val decoded = if (Build.VERSION.SDK_INT >= 28) {
                        runCatching {
                            retriever.getScaledFrameAtTime(timestampUs, MediaMetadataRetriever.OPTION_CLOSEST, SIZE, SIZE)
                        }.getOrNull() ?: retriever.getFrameAtTime(timestampUs, MediaMetadataRetriever.OPTION_CLOSEST)
                    } else {
                        retriever.getFrameAtTime(timestampUs, MediaMetadataRetriever.OPTION_CLOSEST)
                            ?: retriever.getFrameAtTime(timestampUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    } ?: last?.takeIf { !it.isRecycled }?.copy(Bitmap.Config.ARGB_8888, false)
                    if (decoded != null) {
                        val placed = placeOnCanvas(decoded, framing)
                        if (decoded !== placed) decoded.recycle()
                        last = placed
                        frames += TimedFrame(placed, relUs / 1_000L)
                    }
                }
                if (frames.size >= 2) return frames
                frames.forEach { if (!it.bitmap.isRecycled) it.bitmap.recycle() }
                throw IllegalArgumentException("Retriever returned fewer than two frames.")
            } finally {
                retriever.release()
            }
        } catch (error: Throwable) {
            frames.forEach { if (!it.bitmap.isRecycled) it.bitmap.recycle() }
            retrieverFailure = error
        }

        val extractorFailure: Throwable
        try {
            return decodeVideoWithMediaCodec(file, startMs, durationMs, framing, maxFrames)
        } catch (codecError: Throwable) {
            codecError.addSuppressed(retrieverFailure)
            extractorFailure = codecError
        }

        // Third independent decoding path: pure-Kotlin MP4 box demuxer feeding
        // MediaCodec directly, bypassing Android's MediaExtractor completely.
        return try {
            decodeVideoWithMp4Demuxer(file, startMs, durationMs, framing, maxFrames)
        } catch (demuxError: Throwable) {
            demuxError.addSuppressed(extractorFailure)
            val diag = com.rahilanwar.gif2sticker.data.Mp4Demuxer.inspect(file).diagnosticSummary()
            val detail = if (diag.isNotBlank()) " [$diag]" else ""
            throw IllegalArgumentException(
                "Video decoding failed: ${demuxError.message ?: extractorFailure.message}$detail",
                demuxError
            )
        }
    }

    private fun decodeVideoWithMp4Demuxer(
        file: File,
        startMs: Int,
        durationMs: Int,
        framing: FramingMode,
        maxFrames: Int
    ): List<TimedFrame> {
        val track = com.rahilanwar.gif2sticker.data.Mp4Demuxer.inspect(file)
        val mime = track.mediaCodecMime
            ?: error("Unsupported codec '${track.sampleEntry.ifBlank { "unknown" }}'")
        require(track.samples.isNotEmpty()) {
            "No readable samples found in MP4 (${track.diagnosticSummary()})"
        }
        val width = track.width.coerceAtLeast(16)
        val height = track.height.coerceAtLeast(16)

        val format = MediaFormat.createVideoFormat(mime, width, height).apply {
            track.csd0?.let { setByteBuffer("csd-0", java.nio.ByteBuffer.wrap(it)) }
            track.csd1?.let { setByteBuffer("csd-1", java.nio.ByteBuffer.wrap(it)) }
        }

        val codec = MediaCodec.createDecoderByType(mime)
        val raf = java.io.RandomAccessFile(file, "r")
        val frames = ArrayList<TimedFrame>()
        try {
            codec.configure(format, null, null, 0)
            codec.start()

            val startUs = startMs.toLong() * 1_000L
            val endUs = startUs + durationMs.toLong() * 1_000L
            val targetFrameCount = minOf(maxFrames, maxOf(2, durationMs * VIDEO_FPS / 1_000))
            // Keep all decoded frames in order (B-frames arrive out of display order),
            // then sort by true PTS and downsample evenly afterward.
            val maxRawDecode = maxOf(targetFrameCount * 2, 120)

            var sampleIndex = 0
            // Start from the nearest sync sample at or before startUs.
            if (startUs > 0L) {
                var lastSync = 0
                for (i in track.samples.indices) {
                    val s = track.samples[i]
                    if (s.presentationTimeUs > startUs) break
                    if (s.isSync) lastSync = i
                }
                sampleIndex = lastSync
            }

            val info = BufferInfo()
            var inputEnded = false
            var outputEnded = false
            var iterations = 0
            val useAnnexB = mime == "video/avc" || mime == "video/hevc"

            while (!outputEnded && frames.size < maxRawDecode && iterations++ < 200_000) {
                if (!inputEnded) {
                    val inputIndex = codec.dequeueInputBuffer(10_000)
                    if (inputIndex >= 0) {
                        if (sampleIndex >= track.samples.size) {
                            codec.queueInputBuffer(inputIndex, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputEnded = true
                        } else {
                            val sample = track.samples[sampleIndex++]
                            val raw = ByteArray(sample.size)
                            raf.seek(sample.offset)
                            raf.readFully(raw)
                            val payload = if (useAnnexB) {
                                com.rahilanwar.gif2sticker.data.Mp4Demuxer.toAnnexB(raw, track.nalLengthSize)
                            } else raw
                            val input = codec.getInputBuffer(inputIndex)!!
                            input.clear()
                            if (payload.size <= input.remaining()) {
                                input.put(payload)
                                val flags = if (sample.isSync) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0
                                codec.queueInputBuffer(inputIndex, 0, payload.size, sample.presentationTimeUs, flags)
                            } else {
                                codec.queueInputBuffer(inputIndex, 0, 0, sample.presentationTimeUs, 0)
                            }
                        }
                    }
                }
                val outputIndex = codec.dequeueOutputBuffer(info, 10_000)
                if (outputIndex >= 0) {
                    if (info.size > 0 && info.presentationTimeUs in startUs..endUs && frames.size < maxRawDecode) {
                        val image = codec.getOutputImage(outputIndex)
                        if (image != null) {
                            try {
                                val raw = imageToBitmap(image)
                                val placed = try { placeOnCanvas(raw, framing) } finally { raw.recycle() }
                                frames += TimedFrame(
                                    placed,
                                    ((info.presentationTimeUs - startUs) / 1_000L).coerceAtLeast(0L)
                                )
                            } finally {
                                image.close()
                            }
                        }
                    }
                    outputEnded = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                    codec.releaseOutputBuffer(outputIndex, false)
                }
            }
            require(frames.size >= 2) { "Demuxer decoded only ${frames.size} frame(s)." }
            val sorted = frames.sortedBy { it.timestampMs }
            if (sorted.size <= targetFrameCount) return sorted
            val selected = selectEvenlyItems(sorted, targetFrameCount)
            val keptBitmaps = selected.mapTo(HashSet()) { it.bitmap }
            sorted.forEach { if (it.bitmap !in keptBitmaps && !it.bitmap.isRecycled) it.bitmap.recycle() }
            return selected
        } catch (error: Throwable) {
            frames.forEach { if (!it.bitmap.isRecycled) it.bitmap.recycle() }
            throw error
        } finally {
            runCatching { codec.stop() }
            runCatching { codec.release() }
            runCatching { raf.close() }
        }
    }

    /**
     * Extracts the first decodable frame from an MP4 via our pure-Kotlin
     * demuxer + MediaCodec when Android's MediaMetadataRetriever fails.
     */
    fun decodeThumbnailWithMp4Demuxer(file: File, maxDim: Int = 256): Bitmap? = runCatching {
        val track = com.rahilanwar.gif2sticker.data.Mp4Demuxer.inspect(file)
        val mime = track.mediaCodecMime ?: return@runCatching null
        if (track.samples.isEmpty()) return@runCatching null
        val format = MediaFormat.createVideoFormat(
            mime,
            track.width.coerceAtLeast(16),
            track.height.coerceAtLeast(16)
        ).apply {
            track.csd0?.let { setByteBuffer("csd-0", java.nio.ByteBuffer.wrap(it)) }
            track.csd1?.let { setByteBuffer("csd-1", java.nio.ByteBuffer.wrap(it)) }
        }
        val codec = MediaCodec.createDecoderByType(mime)
        val raf = java.io.RandomAccessFile(file, "r")
        try {
            codec.configure(format, null, null, 0)
            codec.start()
            val info = BufferInfo()
            var sampleIndex = 0
            var inputEnded = false
            var outputEnded = false
            var iterations = 0
            val useAnnexB = mime == "video/avc" || mime == "video/hevc"
            val maxSamples = minOf(track.samples.size, 30)

            while (!outputEnded && iterations++ < 4_000) {
                if (!inputEnded) {
                    val inIdx = codec.dequeueInputBuffer(10_000)
                    if (inIdx >= 0) {
                        if (sampleIndex >= maxSamples) {
                            codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputEnded = true
                        } else {
                            val sample = track.samples[sampleIndex++]
                            val raw = ByteArray(sample.size)
                            raf.seek(sample.offset)
                            raf.readFully(raw)
                            val payload = if (useAnnexB) {
                                com.rahilanwar.gif2sticker.data.Mp4Demuxer.toAnnexB(raw, track.nalLengthSize)
                            } else raw
                            val input = codec.getInputBuffer(inIdx)!!
                            input.clear()
                            if (payload.size <= input.remaining()) {
                                input.put(payload)
                                val flags = if (sample.isSync) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0
                                codec.queueInputBuffer(inIdx, 0, payload.size, sample.presentationTimeUs, flags)
                            } else {
                                codec.queueInputBuffer(inIdx, 0, 0, sample.presentationTimeUs, 0)
                            }
                        }
                    }
                }
                val outIdx = codec.dequeueOutputBuffer(info, 10_000)
                if (outIdx >= 0) {
                    if (info.size > 0) {
                        val image = codec.getOutputImage(outIdx)
                        if (image != null) {
                            try {
                                val raw = imageToBitmap(image)
                                codec.releaseOutputBuffer(outIdx, false)
                                val maxSide = maxOf(raw.width, raw.height)
                                if (maxSide <= maxDim) return@runCatching raw
                                val scale = maxDim.toFloat() / maxSide
                                val scaled = Bitmap.createScaledBitmap(
                                    raw,
                                    (raw.width * scale).toInt().coerceAtLeast(1),
                                    (raw.height * scale).toInt().coerceAtLeast(1),
                                    true
                                )
                                if (scaled !== raw) raw.recycle()
                                return@runCatching scaled
                            } finally {
                                image.close()
                            }
                        }
                    }
                    outputEnded = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                    codec.releaseOutputBuffer(outIdx, false)
                }
            }
            null
        } finally {
            runCatching { codec.stop() }
            runCatching { codec.release() }
            runCatching { raf.close() }
        }
    }.getOrNull()

    private fun decodeVideoWithMediaCodec(
        file: File,
        startMs: Int,
        durationMs: Int,
        framing: FramingMode,
        maxFrames: Int
    ): List<TimedFrame> {
        val extractor = MediaExtractor()
        var decoder: MediaCodec? = null
        val frames = ArrayList<TimedFrame>()
        try {
            runCatching { java.io.FileInputStream(file).use { extractor.setDataSource(it.fd) } }
                .onFailure { extractor.setDataSource(file.absolutePath) }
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
            require(track >= 0) { "No decodable video track found." }
            val trackFormat = format ?: error("Video track format is unavailable.")
            val mime = trackFormat.getString(MediaFormat.KEY_MIME)!!
            val codec = MediaCodec.createDecoderByType(mime)
            decoder = codec
            codec.configure(trackFormat, null, null, 0)
            codec.start()
            extractor.selectTrack(track)
            if (startMs > 0) {
                extractor.seekTo(startMs.toLong() * 1_000L, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
            }

            val startUs = startMs.toLong() * 1_000L
            val endUs = startUs + durationMs.toLong() * 1_000L
            val info = BufferInfo()
            var inputEnded = false
            var outputEnded = false
            val targetFrameCount = minOf(maxFrames, maxOf(2, durationMs * VIDEO_FPS / 1_000))
            val maxRawDecode = maxOf(targetFrameCount * 2, 120)
            var iterations = 0

            while (!outputEnded && frames.size < maxRawDecode && iterations++ < 200_000) {
                if (!inputEnded) {
                    val inputIndex = codec.dequeueInputBuffer(10_000)
                    if (inputIndex >= 0) {
                        val input = codec.getInputBuffer(inputIndex)!!
                        input.clear()
                        val size = extractor.readSampleData(input, 0)
                        if (size < 0 || extractor.sampleTime > endUs) {
                            codec.queueInputBuffer(inputIndex, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputEnded = true
                        } else {
                            codec.queueInputBuffer(inputIndex, 0, size, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }
                val outputIndex = codec.dequeueOutputBuffer(info, 10_000)
                if (outputIndex >= 0) {
                    if (info.size > 0 && info.presentationTimeUs in startUs..endUs && frames.size < maxRawDecode) {
                        val image = codec.getOutputImage(outputIndex)
                        if (image != null) {
                            try {
                                val raw = imageToBitmap(image)
                                val placed = try { placeOnCanvas(raw, framing) } finally { raw.recycle() }
                                frames += TimedFrame(placed, ((info.presentationTimeUs - startUs) / 1_000L).coerceAtLeast(0L))
                            } finally {
                                image.close()
                            }
                        }
                    }
                    outputEnded = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                    codec.releaseOutputBuffer(outputIndex, false)
                }
            }
            require(frames.size >= 2) { "MediaCodec decoded only ${frames.size} frame(s)." }
            val sorted = frames.sortedBy { it.timestampMs }
            if (sorted.size <= targetFrameCount) return sorted
            val selected = selectEvenlyItems(sorted, targetFrameCount)
            val keptBitmaps = selected.mapTo(HashSet()) { it.bitmap }
            sorted.forEach { if (it.bitmap !in keptBitmaps && !it.bitmap.isRecycled) it.bitmap.recycle() }
            return selected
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
        require(image.format == ImageFormat.YUV_420_888) {
            "Unsupported decoder output format: ${image.format}."
        }
        val width = image.width
        val height = image.height
        val yPlane = image.planes[0]
        val uPlane = image.planes[1]
        val vPlane = image.planes[2]
        val yRowStride = yPlane.rowStride
        val yPixelStride = yPlane.pixelStride
        val uRowStride = uPlane.rowStride
        val uPixelStride = uPlane.pixelStride
        val vRowStride = vPlane.rowStride
        val vPixelStride = vPlane.pixelStride

        val yBytes = ByteArray(yPlane.buffer.remaining()).also { yPlane.buffer.duplicate().get(it) }
        val uBytes = ByteArray(uPlane.buffer.remaining()).also { uPlane.buffer.duplicate().get(it) }
        val vBytes = ByteArray(vPlane.buffer.remaining()).also { vPlane.buffer.duplicate().get(it) }

        val pixels = IntArray(width * height)
        var outIndex = 0
        for (row in 0 until height) {
            val yRowOffset = row * yRowStride
            val uvRow = row shr 1
            val uRowOffset = uvRow * uRowStride
            val vRowOffset = uvRow * vRowStride
            for (col in 0 until width) {
                val y = yBytes[yRowOffset + col * yPixelStride].toInt() and 0xFF
                val uvCol = col shr 1
                val u = (uBytes[uRowOffset + uvCol * uPixelStride].toInt() and 0xFF) - 128
                val v = (vBytes[vRowOffset + uvCol * vPixelStride].toInt() and 0xFF) - 128
                val yy = if (y > 16) y - 16 else 0
                val y298 = 298 * yy + 128
                val r = ((y298 + 409 * v) shr 8).coerceIn(0, 255)
                val g = ((y298 - 100 * u - 208 * v) shr 8).coerceIn(0, 255)
                val b = ((y298 + 516 * u) shr 8).coerceIn(0, 255)
                pixels[outIndex++] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
            }
        }
        return Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
    }

    private fun <T> selectEvenlyItems(values: List<T>, maxCount: Int): List<T> {
        if (values.size <= maxCount) return values
        return (0 until maxCount).map { index ->
            values[(index.toLong() * values.size / maxCount).toInt().coerceAtMost(values.lastIndex)]
        }
    }

    private fun placeOnCanvas(source: Bitmap, framing: FramingMode): Bitmap {
        val target = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(target)
        canvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

        if (framing == FramingMode.CROP) {
            val side = minOf(source.width, source.height).coerceAtLeast(1)
            val left = (source.width - side) / 2
            val top = (source.height - side) / 2
            canvas.drawBitmap(source, Rect(left, top, left + side, top + side), Rect(0, 0, SIZE, SIZE), paint)
        } else {
            val scale = minOf(
                SIZE.toFloat() / source.width.coerceAtLeast(1),
                SIZE.toFloat() / source.height.coerceAtLeast(1)
            )
            val width = (source.width * scale).toInt().coerceAtLeast(1)
            val height = (source.height * scale).toInt().coerceAtLeast(1)
            val left = (SIZE - width) / 2
            val top = (SIZE - height) / 2
            canvas.drawBitmap(source, null, Rect(left, top, left + width, top + height), paint)
        }
        return target
    }

    private fun validateAnimatedWebp(file: File) {
        val length = file.length()
        require(length >= 40L) { "Encoder returned an empty or incomplete WebP." }
        val info = readWebpInfo(file)
        require(info.animated) { "Encoder output was a still image, not an animated WebP." }
    }

    private fun isGif(file: File, mime: String): Boolean =
        mime.equals("image/gif", true) || file.extension.equals("gif", true) || runCatching {
            file.inputStream().use { input ->
                val header = ByteArray(6)
                input.read(header) == 6 && String(header, Charsets.US_ASCII) in setOf("GIF87a", "GIF89a")
            }
        }.getOrDefault(false)

    private fun isVideo(file: File, mime: String): Boolean =
        mime.startsWith("video/", true) ||
            file.extension.lowercase() in setOf("mp4", "webm", "m4v", "3gp", "mov")
}
