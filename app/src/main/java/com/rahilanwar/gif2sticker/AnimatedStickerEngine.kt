package com.rahilanwar.gif2sticker

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Movie
import android.graphics.Paint
import android.graphics.Rect
import android.media.MediaMetadataRetriever
import android.os.Build
import com.n4no.webpencoder.webp.graphics.WebpBitmapEncoder
import java.io.File

/**
 * Local animated WebP pipeline. Frames are normalized to 512x512 and the
 * first 10 seconds are encoded. WhatsApp animated sticker size is capped at 500 KiB.
 */
object AnimatedStickerEngine {
    private const val SIZE = 512
    private const val MAX_BYTES = 500 * 1024L
    private const val MAX_DURATION_MS = 10_000
    private const val FRAME_MS = 100

    fun encode(source: File, mime: String, output: File): File {
        require(source.exists() && source.length() > 0) { "Source media is missing." }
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
                    val encoder = WebpBitmapEncoder(output)
                    try {
                        encoder.setLoops(0)
                        frames.forEach { frame ->
                            encoder.setDuration(frameDuration)
                            encoder.writeFrame(frame, quality)
                        }
                    } finally {
                        encoder.close()
                    }
                    lastSize = output.length()
                    if (lastSize in 1..MAX_BYTES) return output
                }
            } finally {
                frames.forEach { if (!it.isRecycled) it.recycle() }
            }
        }
        output.delete()
        error("This media could not be compressed below 500 KB (last attempt: ${lastSize / 1024} KB). Try a shorter or simpler clip.")
    }

    private fun mediaDuration(file: File, mime: String): Int {
        if (mime == "image/gif" || file.extension.equals("gif", true)) {
            val movie = Movie.decodeFile(file.absolutePath) ?: error("This GIF could not be decoded.")
            return movie.duration().takeIf { it > 0 } ?: 1_000
        }
        if (mime.startsWith("video/") || file.extension.lowercase() in listOf("mp4", "webm", "m4v", "3gp", "mov")) {
            val retriever = MediaMetadataRetriever()
            return try {
                retriever.setDataSource(file.absolutePath)
                (retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toIntOrNull() ?: 1_000)
            } finally { retriever.release() }
        }
        return 1_000
    }

    private fun decodeFrames(file: File, mime: String, duration: Int, count: Int): List<Bitmap> {
        val frames = ArrayList<Bitmap>(count)
        val isGif = mime == "image/gif" || file.extension.equals("gif", true)
        val isVideo = mime.startsWith("video/") || file.extension.lowercase() in listOf("mp4", "webm", "m4v", "3gp", "mov")
        if (isGif) {
            val movie = Movie.decodeFile(file.absolutePath) ?: error("This GIF could not be decoded.")
            repeat(count) { index ->
                val time = if (count == 1) 0 else (index * duration / count).coerceAtMost(duration - 1)
                movie.setTime(time)
                val frame = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(frame)
                canvas.drawColor(android.graphics.Color.BLACK)
                val scale = maxOf(SIZE.toFloat() / movie.width().coerceAtLeast(1), SIZE.toFloat() / movie.height().coerceAtLeast(1))
                canvas.save()
                canvas.translate((SIZE - movie.width() * scale) / 2f, (SIZE - movie.height() * scale) / 2f)
                canvas.scale(scale, scale)
                movie.draw(canvas, 0f, 0f)
                canvas.restore()
                frames.add(frame)
            }
            return frames
        }
        if (isVideo) {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(file.absolutePath)
                repeat(count) { index ->
                    val timeUs = (index * duration / count).toLong() * 1_000L
                    val bitmap = retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                        ?: error("Could not decode video frame.")
                    frames.add(centerCrop(bitmap))
                    bitmap.recycle()
                }
            } finally { retriever.release() }
            return frames
        }
        val bitmap = BitmapFactory.decodeFile(file.absolutePath) ?: error("This image format is not supported.")
        val normalized = centerCrop(bitmap)
        bitmap.recycle()
        frames.add(normalized)
        frames.add(normalized.copy(Bitmap.Config.ARGB_8888, false))
        return frames
    }

    private fun centerCrop(source: Bitmap): Bitmap {
        val side = minOf(source.width, source.height)
        val left = (source.width - side) / 2
        val top = (source.height - side) / 2
        val cropped = Bitmap.createBitmap(source, left, top, side, side)
        val result = Bitmap.createScaledBitmap(cropped, SIZE, SIZE, true)
        if (cropped !== source) cropped.recycle()
        return result
    }
}
