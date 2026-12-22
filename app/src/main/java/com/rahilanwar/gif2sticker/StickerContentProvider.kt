package com.rahilanwar.gif2sticker

import android.content.ContentProvider
import android.content.ContentValues
import android.content.res.AssetFileDescriptor
import android.database.Cursor
import android.database.MatrixCursor
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.ParcelFileDescriptor
import com.rahilanwar.gif2sticker.data.LibraryStore
import org.json.JSONArray
import java.io.File
import java.io.FileNotFoundException

/** Exposes independent static and animated WhatsApp sticker packs. */
class StickerContentProvider : ContentProvider() {
    companion object {
        private const val ANIMATED_PACK = "animated_library"
        private const val STATIC_PACK = "static_library"
        private const val TRAY = "tray.png"
        private const val MAX_PACK_STICKERS = 30
        private const val MIN_PACK_STICKERS = 3
        private const val META = "metadata"
        private const val STICKERS = "stickers"
        private const val ASSET = "stickers_asset"
        private const val C_ID = "sticker_pack_identifier"
        private const val C_NAME = "sticker_pack_name"
        private const val C_PUBLISHER = "sticker_pack_publisher"
        private const val C_ICON = "sticker_pack_icon"
        private const val C_ANDROID = "android_play_store_link"
        private const val C_IOS = "ios_app_download_link"
        private const val C_EMAIL = "sticker_pack_publisher_email"
        private const val C_WEBSITE = "sticker_pack_publisher_website"
        private const val C_PRIVACY = "sticker_pack_privacy_policy_website"
        private const val C_LICENSE = "sticker_pack_license_agreement_website"
        private const val C_VERSION = "image_data_version"
        private const val C_AVOID_CACHE = "whatsapp_will_not_cache_stickers"
        private const val C_ANIMATED = "animated_sticker_pack"
        private const val C_FILE = "sticker_file_name"
        private const val C_EMOJI = "sticker_emoji"
        private const val C_ACCESSIBILITY = "sticker_accessibility_text"
    }

    override fun onCreate(): Boolean = true

    private fun allStickerFiles(): List<File> {
        val ctx = context ?: return emptyList()
        val raw = ctx.getSharedPreferences(LibraryStore.PREFS_NAME, 0)
            .getString(LibraryStore.KEY_STICKERS, "[]") ?: "[]"
        val array = runCatching { JSONArray(raw) }.getOrElse { JSONArray() }
        return (0 until array.length()).mapNotNull { index ->
            val path = array.optJSONObject(index)?.optString("path")?.takeIf { it.isNotBlank() }
                ?: return@mapNotNull null
            File(path).takeIf {
                it.isFile && it.extension.equals("webp", true) &&
                    it.length() in 1..AnimatedStickerEngine.MAX_BYTES
            }
        }
    }

    private fun filesFor(packId: String): List<File> {
        val animated = when (packId) {
            ANIMATED_PACK -> true
            STATIC_PACK -> false
            else -> throw FileNotFoundException("Unknown sticker pack.")
        }
        return allStickerFiles()
            .filter { AnimatedStickerEngine.isAnimatedWebp(it) == animated }
            .takeLast(MAX_PACK_STICKERS)
    }

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?
    ): Cursor {
        val segments = uri.pathSegments
        val ctx = context ?: throw IllegalStateException("Provider is not attached.")
        if (segments.isEmpty()) throw IllegalArgumentException("Invalid sticker provider URI.")
        val cursor = when (segments[0]) {
            META -> {
                val result = MatrixCursor(
                    arrayOf(
                        C_ID, C_NAME, C_PUBLISHER, C_ICON, C_ANDROID, C_IOS, C_EMAIL,
                        C_WEBSITE, C_PRIVACY, C_LICENSE, C_VERSION, C_AVOID_CACHE, C_ANIMATED
                    )
                )
                listOf(ANIMATED_PACK, STATIC_PACK).forEach { id ->
                    val files = filesFor(id)
                    if (files.size >= MIN_PACK_STICKERS && (segments.size == 1 || segments.getOrNull(1) == id)) {
                        val version = files
                            .joinToString("|") { "${it.name}:${it.length()}:${it.lastModified()}" }
                            .hashCode().toUInt().toString()
                        result.addRow(
                            arrayOf(
                                id,
                                if (id == ANIMATED_PACK) "My Animated Stickers" else "My Photo Stickers",
                                "Gif2Sticker",
                                TRAY,
                                null, null, null, null, null, null,
                                version,
                                1,
                                if (id == ANIMATED_PACK) 1 else 0
                            )
                        )
                    }
                }
                result
            }
            STICKERS -> {
                val result = MatrixCursor(arrayOf(C_FILE, C_EMOJI, C_ACCESSIBILITY))
                val id = segments.getOrNull(1)
                if (id == ANIMATED_PACK || id == STATIC_PACK) {
                    val files = filesFor(id)
                    if (files.size >= MIN_PACK_STICKERS) {
                        files.forEach { result.addRow(arrayOf(it.name, "😀", it.nameWithoutExtension)) }
                    }
                }
                result
            }
            else -> throw IllegalArgumentException("Unknown URI: $uri")
        }
        cursor.setNotificationUri(ctx.contentResolver, uri)
        return cursor
    }

    override fun getType(uri: Uri): String = when (uri.pathSegments.firstOrNull()) {
        META -> "vnd.android.cursor.dir/vnd.${context?.packageName}.metadata"
        STICKERS -> "vnd.android.cursor.dir/vnd.${context?.packageName}.stickers"
        ASSET -> if (uri.lastPathSegment == TRAY) "image/png" else "image/webp"
        else -> throw IllegalArgumentException("Unknown URI: $uri")
    }

    override fun openAssetFile(uri: Uri, mode: String): AssetFileDescriptor? {
        val segments = uri.pathSegments
        if (segments.size != 3 || segments[0] != ASSET) throw FileNotFoundException("Unknown sticker asset.")
        val packId = segments[1]
        val files = filesFor(packId)
        if (files.size < MIN_PACK_STICKERS) throw FileNotFoundException("Add at least three stickers first.")
        val file = if (segments[2] == TRAY) {
            createTrayIcon(files.first(), packId)
        } else {
            files.firstOrNull { it.name == segments[2] } ?: throw FileNotFoundException("Sticker not found.")
        }
        if (!file.exists()) throw FileNotFoundException("Sticker asset is missing.")
        val pfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
        return AssetFileDescriptor(pfd, 0, AssetFileDescriptor.UNKNOWN_LENGTH)
    }

    private fun createTrayIcon(firstSticker: File, packId: String): File {
        val ctx = context ?: throw FileNotFoundException("No context.")
        val target = File(File(ctx.filesDir, "stickers"), "tray_$packId.png")
        if (target.exists() && target.lastModified() >= firstSticker.lastModified()) return target
        val bitmap = BitmapFactory.decodeFile(firstSticker.absolutePath)
            ?: throw FileNotFoundException("Cannot create tray icon.")
        val side = minOf(bitmap.width, bitmap.height)
        val crop = Bitmap.createBitmap(bitmap, (bitmap.width - side) / 2, (bitmap.height - side) / 2, side, side)
        val scaled = Bitmap.createScaledBitmap(crop, 96, 96, true)
        target.parentFile?.mkdirs()
        target.outputStream().use { scaled.compress(Bitmap.CompressFormat.PNG, 100, it) }
        if (crop !== bitmap) crop.recycle()
        if (scaled !== crop) scaled.recycle()
        bitmap.recycle()
        return target
    }

    override fun insert(uri: Uri, values: ContentValues?): Uri? = throw UnsupportedOperationException()
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = throw UnsupportedOperationException()
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = throw UnsupportedOperationException()
}
