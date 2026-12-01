package com.rahilanwar.gif2sticker

import org.json.JSONArray
import org.json.JSONObject

data class XMediaCandidate(
    val url: String,
    val isGif: Boolean,
    val isVideo: Boolean
)

/**
 * Resolves downloadable items exposed by FxTwitter. X GIFs are silent MP4 loops.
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

        // Some API variants expose the GIF thumbnail but omit the videos array.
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
            if (url != null) results[url] = XMediaCandidate(url, isGif = true, isVideo = true)
        }
        return results.values.take(10)
    }

    private fun parse(entry: JSONObject): XMediaCandidate? {
        val type = entry.optString("type").lowercase()
        val direct = entry.optString("url")
        val transcode = entry.optString("transcode_url")
        val thumbnail = entry.optString("thumbnail_url")
        val formats = entry.optJSONArray("formats")

        // Android's platform decoder reliably supports H.264/AVC MP4. Do not
        // blindly use FxTwitter's default URL: it can point at a newer codec
        // (HEVC/AV1/VP9) even when an H.264 MP4 variant is also available.
        val compatibleMp4 = (0 until (formats?.length() ?: 0))
            .mapNotNull { formats?.optJSONObject(it) }
            .filter { format ->
                val url = format.optString("url")
                val container = format.optString("container").lowercase()
                val codec = format.optString("codec").lowercase()
                val mp4Container = container == "mp4" ||
                    (container.isBlank() && isMp4Url(url))
                val supportedCodec = codec.isBlank() || codec in setOf("h264", "avc1")
                isHttpMediaUrl(url) && mp4Container && supportedCodec && !url.contains(".m3u8", true)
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

            // Prefer an explicitly identified H.264 MP4 variant over the
            // default URL. Only reconstruct the legacy tweet_video URL last.
            val url = when {
                isHttpMediaUrl(compatibleMp4) -> compatibleMp4
                isHttpMediaUrl(direct) && isMp4Url(direct) -> direct
                isHttpMediaUrl(transcode) && isMp4Url(transcode) -> transcode
                thumbId != null -> "https://video.twimg.com/tweet_video/$thumbId.mp4"
                isHttpMediaUrl(direct) && isMp4Url(direct) -> direct
                else -> null
            }
            return url?.let { XMediaCandidate(it, isGif = true, isVideo = true) }
        }

        val video = type == "video" || direct.contains("/vid/") ||
            isMp4Url(direct) || isMp4Url(transcode)
        if (video) {
            val url = when {
                isHttpMediaUrl(compatibleMp4) -> compatibleMp4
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
