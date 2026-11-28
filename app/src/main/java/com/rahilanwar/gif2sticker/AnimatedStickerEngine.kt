package com.rahilanwar.gif2sticker

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import pl.droidsonroids.gif.GifDrawable
import android.graphics.Paint
import android.graphics.Rect
import android.media.MediaMetadataRetriever
import java.io.File
import java.io.IOException

/**
 * Converts local media into looping animated WebP.
 *
 * The encoder used by this project cannot mux ICCP/ALPH metadata chunks. Every
 * decoded frame is therefore rasterized onto a fresh sRGB ARGB_8888 canvas
 * before it reaches the encoder. This also gives every frame identical
 * 512x512 dimensions.
 */
object AnimatedStickerEngine {
    private const val SIZE = 512
    private const val MAX_BYTES = 500 * 1024L
    private const val MAX_DURATION_MS = 10_000
    private const val FRAME_MS = 100
    private const val BACKGROUND = android.graphics.Color.TRANSPARENT

    fun encode(source: File, mime: String, output: File): File {
        require(source.exists() && source.length() > 0) { "Source media is missing." }
        output.parentFile?.mkdirs()
        val duration = mediaDuration(source, mime).coerceIn(FRAME_MS * 2, MAX_DURATION_MS)
        val maxFrames = (duration / FRAME_MS).coerceIn(2, 30)
        val candidates = listOf(maxFrames, 20, 15, 10, 6, 2).distinct().filter { it <= maxFrames || it == 2 }
        val qualities = listOf(75, 60, 45, 30)
        var lastSize = 0L

        for (count in candidates) {
            val frames = decodeFrames(source, mime, duration, count)
            try {
                val frameDuration = (duration / frames.size).coerceAtLeast(20)
                for (quality in qualities) {
                    output.delete()
                    // Load the vendored Java muxer reflectively. This avoids a
                    // Kotlin/Javac mixed-source symbol-resolution issue while
                    // keeping the encoder bundled in this app.
                    val encoderClass = Class.forName("com.n4no.webpencoder.webp.graphics.WebpBitmapEncoder")
                    val encoder = encoderClass.getConstructor(File::class.java).newInstance(output)
                    try {
                        encoderClass.getMethod("setLoops", Int::class.javaPrimitiveType).invoke(encoder, 0)
                        frames.forEach { frame ->
                            encoderClass.getMethod("setDuration", Int::class.javaPrimitiveType).invoke(encoder, frameDuration)
                            encoderClass.getMethod("writeFrame", Bitmap::class.java, Int::class.javaPrimitiveType)
                                .invoke(encoder, frame, quality)
                        }
                    } finally {
                        encoderClass.getMethod("close").invoke(encoder)
                    }
                    lastSize = output.length()
                    if (lastSize in 1..MAX_BYTES) {
                        validateAnimatedWebp(output, frames.size)
                        return output
                    }
                }
            } finally {
                frames.forEach { if (!it.isRecycled) it.recycle() }
            }
        }
        output.delete()
        error("This media could not be compressed below 500 KB (last attempt: ${lastSize / 1024} KB). Try a shorter or simpler clip.")
    }

    private fun mediaDuration(file: File, mime: String): Int {
        if (mime.equals("image/gif", true) || file.extension.equals("gif", true) || isGifSignature(file)) {
            val gif = try { GifDrawable(file) } catch (e: Exception) {
                error("This GIF file is invalid or corrupted: ${e.message ?: "decoder error"}")
            }
            return try { gif.duration.takeIf { it > 0 } ?: 1_000 } finally { gif.recycle() }
        }
        if (isVideo(file, mime)) {
            val retriever = MediaMetadataRetriever()
            return try {
                retriever.setDataSource(file.absolutePath)
                (retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toIntOrNull() ?: 1_000)
            } finally {
                retriever.release()
            }
        }
        return 1_000
    }

    /**
     * Reject a still WebP even if the muxer returned success. WhatsApp needs
     * a RIFF WebP container with ANIM plus at least two ANMF frame chunks.
     */
    private fun validateAnimatedWebp(file: File, expectedFrames: Int) {
        val bytes = file.readBytes()
        require(bytes.size >= 30 &&
            String(bytes, 0, 4, Charsets.US_ASCII) == "RIFF" &&
            String(bytes, 8, 4, Charsets.US_ASCII) == "WEBP"
        ) { "The encoder did not produce a valid WebP file." }

        var offset = 12
        var hasAnimationHeader = false
        var frameCount = 0
        while (offset + 8 <= bytes.size) {
            val type = String(bytes, offset, 4, Charsets.US_ASCII)
            val length = (bytes[offset + 4].toLong() and 0xff) or
                ((bytes[offset + 5].toLong() and 0xff) shl 8) or
                ((bytes[offset + 6].toLong() and 0xff) shl 16) or
                ((bytes[offset + 7].toLong() and 0xff) shl 24)
            if (length < 0 || offset + 8L + length > bytes.size) break
            if (type == "ANIM") hasAnimationHeader = true
            if (type == "ANMF") frameCount++
            offset += 8 + length.toInt() + (length.toInt() and 1)
        }
        require(hasAnimationHeader && frameCount >= 2 && frameCount == expectedFrames) {
            "The encoder produced a still image instead of an animated WebP. Please retry with another GIF or video."
        }
    }

    private fun isGifSignature(file: File): Boolean = runCatching {
        file.inputStream().use { input ->
            val header = ByteArray(6)
            input.read(header) == 6 &&
                (String(header, Charsets.US_ASCII) == "GIF87a" || String(header, Charsets.US_ASCII) == "GIF89a")
        }
    }.getOrDefault(false)

    private fun isVideo(file: File, mime: String): Boolean =
        mime.startsWith("video/") || file.extension.lowercase() in listOf("mp4", "webm", "m4v", "3gp", "mov")

    private fun decodeFrames(file: File, mime: String, duration: Int, count: Int): List<Bitmap> {
        val frames = ArrayList<Bitmap>(count)
        val isGif = mime.equals("image/gif", true) || file.extension.equals("gif", true) || isGifSignature(file)

        if (isGif) {
            val gif = try { GifDrawable(file) } catch (e: Exception) {
                error("This GIF file is invalid or corrupted: ${e.message ?: "decoder error"}")
            }
            try {
                repeat(count) { index ->
                    val time = (index * duration / count).coerceAtMost(duration - 1)
                    val gifFrame = gif.seekToPositionAndGet(time)
                    val frame = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
                    val canvas = Canvas(frame)
                    canvas.drawColor(BACKGROUND)
                    val scale = maxOf(
                        SIZE.toFloat() / gifFrame.width.coerceAtLeast(1),
                        SIZE.toFloat() / gifFrame.height.coerceAtLeast(1)
                    )
                    canvas.save()
                    canvas.translate((SIZE - gifFrame.width * scale) / 2f, (SIZE - gifFrame.height * scale) / 2f)
                    canvas.scale(scale, scale)
                    canvas.drawBitmap(gifFrame, 0f, 0f, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
                    canvas.restore()
                    frames.add(frame)
                }
            } finally {
                gif.recycle()
            }
            return frames
        }

        if (isVideo(file, mime)) {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(file.absolutePath)
                repeat(count) { index ->
                    val timeUs = (index * duration / count).toLong() * 1_000L
                    // Some Android vendor decoders fail with OPTION_CLOSEST on
                    // downloaded X MP4s. Try sync-frame extraction first, then
                    // closest/previous sync frames, and finally time zero.
                    val timestamps = listOf(timeUs, 0L).distinct()
                    var bitmap: Bitmap? = null
                    for (timestamp in timestamps) {
                        bitmap = runCatching {
                            // OPTION_CLOSEST decodes the actual requested presentation
                            // timestamp. CLOSEST_SYNC can return the same keyframe
                            // repeatedly, producing a technically animated file that
                            // visually appears to be a still image.
                            retriever.getFrameAtTime(timestamp, MediaMetadataRetriever.OPTION_CLOSEST)
                        }.getOrNull()
                        if (bitmap != null) break
                    }
                    if (bitmap == null) {
                        bitmap = runCatching {
                            retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                        }.getOrNull()
                    }
                    if (bitmap == null) {
                        bitmap = runCatching {
                            retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_PREVIOUS_SYNC)
                        }.getOrNull()
                    }
                    val decoded = bitmap ?: error("Android could not decode this video. Try importing an MP4 or downloading the post again.")
                    try {
                        frames.add(centerCrop(decoded))
                    } finally {
                        decoded.recycle()
                    }
                }
            } finally {
                retriever.release()
            }
            return frames
        }

        val bitmap = BitmapFactory.decodeFile(file.absolutePath)
            ?: error("This image format is not supported. Try JPG, PNG, WebP, or GIF.")
        try {
            val normalized = centerCrop(bitmap)
            frames.add(normalized)
            frames.add(normalized.copy(Bitmap.Config.ARGB_8888, false))
        } finally {
            bitmap.recycle()
        }
        return frames
    }

    /**
     * Do not use createScaledBitmap here. It can carry an embedded ICC profile
     * into the encoded WebP frame, which makes the legacy muxer throw
     * "Not supported FourCC: I.C.C.P.". Drawing into a new sRGB bitmap strips
     * that metadata before the frame is passed to the muxer.
     */
    private fun centerCrop(source: Bitmap): Bitmap {
        val side = minOf(source.width, source.height)
        val left = (source.width - side) / 2
        val top = (source.height - side) / 2
        val sourceRect = Rect(left, top, left + side, top + side)
        val target = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(target)
        canvas.drawColor(BACKGROUND)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(source, sourceRect, Rect(0, 0, SIZE, SIZE), paint)
        return target
    }
}
