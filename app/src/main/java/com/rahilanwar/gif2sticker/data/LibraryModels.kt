package com.rahilanwar.gif2sticker.data

import android.content.Context
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class MediaItem(
    val name: String,
    val path: String,
    val mimeType: String,
    val size: Long
) {
    val isGif: Boolean
        get() = mimeType.equals("image/gif", ignoreCase = true) ||
            File(path).extension.equals("gif", ignoreCase = true) ||
            name.contains("GIF", ignoreCase = true)

    val isVideo: Boolean
        get() = mimeType.startsWith("video/", ignoreCase = true) ||
            File(path).extension.lowercase() in setOf("mp4", "webm", "m4v", "3gp", "mov")

    val isAnimatedSource: Boolean
        get() = isGif || isVideo

    val formatLabel: String
        get() = when {
            isGif && isVideo -> "GIF"
            isGif -> "GIF"
            mimeType.startsWith("video/", true) -> File(path).extension.uppercase().take(4).ifBlank { "VID" }
            mimeType.equals("image/webp", true) -> "WEBP"
            mimeType.equals("image/png", true) -> "PNG"
            mimeType.equals("image/jpeg", true) -> "JPG"
            mimeType.equals("image/heic", true) -> "HEIC"
            mimeType.equals("image/avif", true) -> "AVIF"
            else -> "IMG"
        }
}

data class StickerItem(
    val name: String,
    val path: String,
    val size: Long,
    val animated: Boolean = true
)

/**
 * SharedPreferences-backed library index for imported media and generated
 * WhatsApp stickers. Items are stored oldest-first and returned newest-first.
 */
class LibraryStore(private val context: Context) {
    private val preferences by lazy {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    fun loadMedia(): List<MediaItem> = readItems(KEY_MEDIA).mapNotNull { obj ->
        val path = obj.optString("path")
        val file = File(path)
        if (file.isFile && file.length() > 0L) {
            MediaItem(
                name = obj.optString("name").ifBlank { file.name },
                path = path,
                mimeType = obj.optString("mime").ifBlank { MediaInspector.guessMime(path) },
                size = file.length()
            )
        } else null
    }.asReversed()

    fun addMedia(items: List<MediaItem>) {
        if (items.isEmpty()) return
        val existing = loadMedia().asReversed().filterNot { old -> items.any { it.path == old.path } }
        saveMediaOrdered(existing + items)
    }

    fun removeMedia(item: MediaItem) {
        File(item.path).delete()
        val remaining = loadMedia().asReversed().filterNot { it.path == item.path }
        saveMediaOrdered(remaining)
    }

    fun loadStickers(): List<StickerItem> = readItems(KEY_STICKERS).mapNotNull { obj ->
        val path = obj.optString("path")
        val file = File(path)
        if (file.isFile && file.length() > 0L) {
            StickerItem(
                name = obj.optString("name").ifBlank { file.nameWithoutExtension },
                path = path,
                size = file.length(),
                animated = obj.optBoolean("animated", true)
            )
        } else null
    }.asReversed()

    fun addSticker(item: StickerItem) {
        val existing = loadStickers().asReversed().filterNot { it.path == item.path }
        saveStickersOrdered(existing + item)
    }

    fun removeSticker(item: StickerItem) {
        File(item.path).delete()
        val remaining = loadStickers().asReversed().filterNot { it.path == item.path }
        saveStickersOrdered(remaining)
    }

    private fun readItems(key: String): List<JSONObject> {
        val raw = preferences.getString(key, "[]") ?: "[]"
        val array = runCatching { JSONArray(raw) }.getOrElse { JSONArray() }
        return (0 until array.length()).mapNotNull { array.optJSONObject(it) }
    }

    private fun saveMediaOrdered(oldestFirst: List<MediaItem>) {
        val array = JSONArray()
        oldestFirst.forEach {
            array.put(
                JSONObject()
                    .put("name", it.name)
                    .put("path", it.path)
                    .put("mime", it.mimeType)
            )
        }
        preferences.edit().putString(KEY_MEDIA, array.toString()).apply()
    }

    private fun saveStickersOrdered(oldestFirst: List<StickerItem>) {
        val array = JSONArray()
        oldestFirst.forEach {
            array.put(
                JSONObject()
                    .put("name", it.name)
                    .put("path", it.path)
                    .put("animated", it.animated)
            )
        }
        preferences.edit().putString(KEY_STICKERS, array.toString()).apply()
        notifyStickerProvider()
    }

    private fun notifyStickerProvider() {
        val base = Uri.parse("content://${context.packageName}.stickercontentprovider")
        val resolver = context.contentResolver
        resolver.notifyChange(base.buildUpon().appendPath("metadata").build(), null)
        resolver.notifyChange(base.buildUpon().appendPath("stickers").appendPath("animated_library").build(), null)
        resolver.notifyChange(base.buildUpon().appendPath("stickers").appendPath("static_library").build(), null)
    }

    fun isDarkTheme(): Boolean = preferences.getBoolean(KEY_DARK_THEME, true)

    fun setDarkTheme(dark: Boolean) {
        preferences.edit().putBoolean(KEY_DARK_THEME, dark).apply()
    }

    companion object {
        const val PREFS_NAME = "gif2sticker_library"
        const val KEY_MEDIA = "media_items"
        const val KEY_STICKERS = "stickers"
        const val KEY_DARK_THEME = "dark_theme"
    }
}
