package com.rahilanwar.gif2sticker

import org.json.JSONArray
import org.json.JSONObject

data class XMediaCandidate(
    val url: String,
    val isGif: Boolean,
    val isVideo: Boolean
)

/**
 * Resolves every downloadable item exposed by FxTwitter/X-compatible post payloads.
 * X "GIFs" are MP4 loops, not image/gif files.
 */
object XMediaResolver {
    fun resolve(payload: JSONObject): List<XMediaCandidate> {
        val status = payload.optJSONObject("status")
            ?: payload.optJSONObject("tweet")
            ?: payload
        val media = status.optJSONObject("media")
        val results = LinkedHashMap<String, XMediaCandidate>()

        fun addArray(array: JSONArray?) {
            if (array == null) return
            for (index in 0 until array.length()) {
                val entry = array.optJSONObject(index) ?: continue
                parse(entry)?.let { candidate ->
                    results.putIfAbsent(candidate.url.substringBefore('#'), candidate)
                }
            }
        }

        addArray(media?.optJSONArray("videos"))
        addArray(media?.optJSONArray("all"))
        addArray(media?.optJSONArray("photos"))

        // Some API variants expose the thumbnail but omit the videos array.
        if (results.isEmpty()) {
            val raw = payload.toString()
            val gifVideo = Regex(
                """https://video\.twimg\.com/tweet_video/[A-Za-z0-9_-]+\.mp4(?:\?[^\s"\\]*)?""",
                RegexOption.IGNORE_CASE
            ).find(raw)?.value
            val thumbId = Regex(
                """tweet_video_thumb/([A-Za-z0-9_-]+)\.(?:jpg|jpeg|png)""",
                RegexOption.IGNORE_CASE
            ).find(raw)?.groupValues?.get(1)
            val url = gifVideo ?: thumbId?.let { "https://video.twimg.com/tweet_video/$it.mp4" }
            if (url != null) results[url] = XMediaCandidate(url, isGif = true, isVideo = false)
        }
        return results.values.take(10)
    }

    private fun parse(entry: JSONObject): XMediaCandidate? {
        val type = entry.optString("type").lowercase()
        val direct = entry.optString("url")
        val transcode = entry.optString("transcode_url")
        val thumbnail = entry.optString("thumbnail_url")
        val formats = entry.optJSONArray("formats")
        val mp4 = (0 until (formats?.length() ?: 0)).mapNotNull { formats?.optJSONObject(it) }
            .filter { format ->
                val url = format.optString("url")
                val container = format.optString("container").lowercase()
                val codec = format.optString("codec").lowercase()
                url.startsWith("https://") &&
                    (container == "mp4" || url.substringBefore('?').endsWith(".mp4", true) ||
                        url.contains("/vid/")) &&
                    codec in setOf("", "h264", "avc1")
            }
            .maxByOrNull { it.optInt("bitrate") }
            ?.optString("url")
            .orEmpty()

        val gif = type == "gif" ||
            direct.contains("/tweet_video/") ||
            thumbnail.contains("tweet_video_thumb")
        if (gif) {
            val thumbId = Regex(
                """tweet_video_thumb/([A-Za-z0-9_-]+)\.(?:jpg|jpeg|png)""",
                RegexOption.IGNORE_CASE
            ).find(thumbnail.ifBlank { direct })?.groupValues?.get(1)
            val url = when {
                isHttpMediaUrl(direct) && (direct.contains("/tweet_video/") || isMp4Url(direct)) -> direct
                isHttpMediaUrl(mp4) -> mp4
                thumbId != null -> "https://video.twimg.com/tweet_video/$thumbId.mp4"
                isHttpMediaUrl(transcode) -> transcode
                isHttpMediaUrl(direct) -> direct
                else -> null
            }
            return url?.let { XMediaCandidate(it, isGif = true, isVideo = false) }
        }

        val video = type == "video" || direct.contains("/vid/") ||
            isMp4Url(direct) || isMp4Url(transcode)
        if (video) {
            val url = when {
                isHttpMediaUrl(mp4) -> mp4
                isHttpMediaUrl(transcode) && !transcode.contains(".m3u8", true) -> transcode
                isHttpMediaUrl(direct) && !direct.contains(".m3u8", true) -> direct
                else -> null
            }
            return url?.let { XMediaCandidate(it, isGif = false, isVideo = true) }
        }

        return direct.takeIf { isHttpMediaUrl(it) && !it.contains(".m3u8", true) }
            ?.let { XMediaCandidate(it, isGif = false, isVideo = false) }
    }

    private fun isHttpMediaUrl(url: String) = url.startsWith("https://", true)
    private fun isMp4Url(url: String) = url.substringBefore('?').endsWith(".mp4", true)
}
