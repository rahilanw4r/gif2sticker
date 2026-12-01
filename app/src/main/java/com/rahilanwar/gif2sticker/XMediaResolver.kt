package com.rahilanwar.gif2sticker

import org.json.JSONArray
import org.json.JSONObject

data class XMediaCandidate(
    val url: String,
    val isGif: Boolean,
    val isVideo: Boolean
)

/**
 * X GIFs are MP4 loops, not image/gif files. X has multiple payload shapes:
 * FxTwitter (status.media.videos/formats) and legacy X (extended_entities.media/video_info.variants).
 * Resolve both; never mistake a poster thumbnail or HLS playlist for a downloadable video.
 */
object XMediaResolver {
    fun resolve(payload: JSONObject): List<XMediaCandidate> {
        val status = payload.optJSONObject("status")
            ?: payload.optJSONObject("tweet")
            ?: payload
        val results = LinkedHashMap<String, XMediaCandidate>()

        fun add(candidate: XMediaCandidate?) {
            if (candidate != null) results.putIfAbsent(candidate.url.substringBefore('#'), candidate)
        }

        // FxTwitter v2 media object.
        val fxMedia = status.optJSONObject("media")
        addArray(fxMedia?.optJSONArray("videos"), ::add)
        addArray(fxMedia?.optJSONArray("all"), ::add)
        addArray(fxMedia?.optJSONArray("photos"), ::add)

        // X API v2 returns media in includes.media, linked from attachments.media_keys.
        val includes = payload.optJSONObject("includes")
        addArray(includes?.optJSONArray("media"), ::add)

        // X/Twitter legacy API and syndication shapes.
        val legacyContainers = listOfNotNull(
            status.optJSONObject("extended_entities"),
            status.optJSONObject("extendedEntities"),
            payload.optJSONObject("extended_entities"),
            payload.optJSONObject("extendedEntities")
        )
        legacyContainers.forEach { container ->
            addArray(container.optJSONArray("media"), ::add)
        }
        // Some API wrappers flatten extended_entities.media to media[].
        addArray(status.optJSONArray("media"), ::add)

        // Fallback: recover the conventional GIF MP4 URL from its poster ID.
        if (results.isEmpty()) {
            val raw = payload.toString()
            val direct = Regex(
                """https://video(?:-s)?\.twimg\.com/[A-Za-z0-9_./-]+\.mp4(?:\?[^\s"\\]*)?""",
                RegexOption.IGNORE_CASE
            ).find(raw)?.value
            val thumbId = Regex(
                """tweet_video_thumb/([A-Za-z0-9_-]+)\.(?:jpg|jpeg|png)""",
                RegexOption.IGNORE_CASE
            ).find(raw)?.groupValues?.get(1)
            val url = direct ?: thumbId?.let { "https://video.twimg.com/tweet_video/$it.mp4" }
            if (url != null) add(XMediaCandidate(url, isGif = true, isVideo = true))
        }
        return results.values.take(10)
    }

    private fun addArray(array: JSONArray?, add: (XMediaCandidate?) -> Unit) {
        if (array == null) return
        for (index in 0 until array.length()) {
            add(parse(array.optJSONObject(index) ?: continue))
        }
    }

    private fun parse(entry: JSONObject): XMediaCandidate? {
        val type = entry.optString("type").lowercase()
        val direct = entry.optString("url")
        val transcode = entry.optString("transcode_url")
        val thumbnail = entry.optString("thumbnail_url")
            .ifBlank { entry.optString("media_url_https") }
            .ifBlank { entry.optString("preview_image_url") }
        val gif = type in setOf("gif", "animated_gif") ||
            direct.contains("/tweet_video/") ||
            thumbnail.contains("tweet_video_thumb")

        // FxTwitter v2: formats[].{container, codec, bitrate, url}
        val formats = entry.optJSONArray("formats")
        val fxMp4 = (0 until (formats?.length() ?: 0))
            .mapNotNull { formats?.optJSONObject(it) }
            .filter { format ->
                val url = format.optString("url")
                val container = format.optString("container").lowercase()
                val codec = format.optString("codec").lowercase()
                val isMp4 = container == "mp4" || isMp4Url(url)
                val isAndroidFriendly = codec.isBlank() || codec.contains("h264") ||
                    codec.contains("avc1") || codec == "avc"
                isHttpMediaUrl(url) && isMp4 && isAndroidFriendly && !url.contains(".m3u8", true)
            }
            .maxByOrNull { it.optInt("bitrate") }
            ?.optString("url")
            .orEmpty()

        // Legacy X: video_info.variants[].{content_type, bitrate, url}
        val videoInfo = entry.optJSONObject("video_info")
            ?: entry.optJSONObject("videoInfo")
        val variants = videoInfo?.optJSONArray("variants") ?: entry.optJSONArray("variants")
        val legacyMp4 = (0 until (variants?.length() ?: 0))
            .mapNotNull { variants?.optJSONObject(it) }
            .filter { variant ->
                variant.optString("content_type").equals("video/mp4", true) &&
                    isHttpMediaUrl(variant.optString("url")) &&
                    !variant.optString("url").contains(".m3u8", true)
            }
            .maxByOrNull { it.optInt("bitrate", it.optInt("bit_rate")) }
            ?.optString("url")
            .orEmpty()

        if (gif) {
            val thumbId = Regex(
                """tweet_video_thumb/([A-Za-z0-9_-]+)\.(?:jpg|jpeg|png)""",
                RegexOption.IGNORE_CASE
            ).find(thumbnail.ifBlank { direct })?.groupValues?.get(1)
            val url = when {
                isHttpMediaUrl(legacyMp4) -> legacyMp4
                isHttpMediaUrl(fxMp4) -> fxMp4
                isHttpMediaUrl(direct) && isMp4Url(direct) -> direct
                isHttpMediaUrl(transcode) && isMp4Url(transcode) -> transcode
                thumbId != null -> "https://video.twimg.com/tweet_video/$thumbId.mp4"
                else -> null
            }
            return url?.let { XMediaCandidate(it, isGif = true, isVideo = true) }
        }

        val video = type == "video" || direct.contains("/vid/") ||
            isMp4Url(direct) || isMp4Url(transcode) || legacyMp4.isNotBlank() || fxMp4.isNotBlank()
        if (video) {
            val url = when {
                isHttpMediaUrl(legacyMp4) -> legacyMp4
                isHttpMediaUrl(fxMp4) -> fxMp4
                isHttpMediaUrl(transcode) && !transcode.contains(".m3u8", true) -> transcode
                isHttpMediaUrl(direct) && !direct.contains(".m3u8", true) -> direct
                else -> null
            }
            return url?.let { XMediaCandidate(it, isGif = false, isVideo = true) }
        }

        return direct.takeIf { isHttpMediaUrl(it) && !it.contains(".m3u8", true) }
            ?.let { XMediaCandidate(it, isGif = false, isVideo = false) }
    }

    private fun isHttpMediaUrl(url: String) =
        url.startsWith("https://video.twimg.com/", true) ||
            url.startsWith("https://video-s.twimg.com/", true) ||
            url.startsWith("https://pbs.twimg.com/", true)

    private fun isMp4Url(url: String) = url.substringBefore('?').endsWith(".mp4", true)
}
