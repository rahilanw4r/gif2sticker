package com.rahilanwar.gif2sticker

import org.json.JSONArray
import org.json.JSONObject

data class XMediaCandidate(
    val url: String,
    val isGif: Boolean,
    val isVideo: Boolean,
    /** All quality/codec variants for one post attachment share this key. */
    val mediaGroup: String = url
)

/**
 * Resolves X/FxTwitter media without treating poster images or HLS playlists
 * as downloadable video. Each playable MP4 variant is retained so the caller
 * can fall back when a CDN variant is malformed or unavailable.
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

        fun addArray(array: JSONArray?, prefix: String) {
            if (array == null) return
            for (index in 0 until array.length()) {
                val entry = array.optJSONObject(index) ?: continue
                parse(entry, "$prefix-$index").forEach(::add)
            }
        }

        val fxMedia = status.optJSONObject("media")
        addArray(fxMedia?.optJSONArray("videos"), "fx-video")
        addArray(fxMedia?.optJSONArray("all"), "fx-all")
        addArray(fxMedia?.optJSONArray("photos"), "fx-photo")

        val includes = payload.optJSONObject("includes")
        addArray(includes?.optJSONArray("media"), "v2-media")

        val legacyContainers = listOfNotNull(
            status.optJSONObject("extended_entities"),
            status.optJSONObject("extendedEntities"),
            payload.optJSONObject("extended_entities"),
            payload.optJSONObject("extendedEntities")
        )
        legacyContainers.forEachIndexed { index, container ->
            addArray(container.optJSONArray("media"), "legacy-$index")
        }
        addArray(status.optJSONArray("media"), "flat-media")

        // VXTwitter exposes media in a separate, flat media_extended array.
        // This is a useful independent fallback when FxTwitter's response
        // does not expose a usable GIF transcode.
        val vxExtended = payload.optJSONArray("media_extended")
        if (vxExtended != null) {
            for (index in 0 until vxExtended.length()) {
                val entry = vxExtended.optJSONObject(index) ?: continue
                parse(entry, "vx-extended-$index").filter { !urlImpliesUnsupportedCodec(it.url) }.forEach(::add)
            }
        }

        // Some VXTwitter responses only include mediaURLs. Keep only known
        // X media hosts and classify tweet_video paths as animated GIFs.
        val vxUrls = payload.optJSONArray("mediaURLs")
        if (vxUrls != null) {
            for (index in 0 until vxUrls.length()) {
                val url = vxUrls.optString(index)
                if (!isHttpMediaUrl(url) || url.contains(".m3u8", true) || urlImpliesUnsupportedCodec(url)) continue
                val gif = url.contains("/tweet_video/", true) ||
                    url.contains("/tweet_video_thumb/", true)
                val video = gif || isMp4Url(url) || url.contains("/vid/", true)
                add(XMediaCandidate(url, isGif = gif, isVideo = video, mediaGroup = "vx-url-$index"))
            }
        }

        // Last-resort reconstruction for the conventional tweet_video path.
        // This is attempted only when structured media metadata gave no URL.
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
            if (url != null && !urlImpliesUnsupportedCodec(url)) {
                add(XMediaCandidate(url, isGif = true, isVideo = true, mediaGroup = "fallback"))
            }
        }
        return results.values.take(30)
    }

    private fun parse(entry: JSONObject, group: String): List<XMediaCandidate> {
        val type = entry.optString("type").lowercase()
        val direct = entry.optString("url")
        val transcode = entry.optString("transcode_url")
        val declaredFormat = entry.optString("format").lowercase()
        val thumbnail = entry.optString("thumbnail_url")
            .ifBlank { entry.optString("media_url_https") }
            .ifBlank { entry.optString("preview_image_url") }
        val gif = type in setOf("gif", "animated_gif") ||
            direct.contains("/tweet_video/") ||
            thumbnail.contains("tweet_video_thumb")
        val vxImage = type == "image"
        if (group.startsWith("vx-extended") &&
            type in setOf("video", "gif") && direct.isNotBlank() &&
            isHttpVideoUrl(direct) && !direct.contains(".m3u8", true) && !urlImpliesUnsupportedCodec(direct)) {
            return listOf(XMediaCandidate(
                direct,
                isGif = gif || direct.contains("/tweet_video/") || thumbnail.contains("tweet_video_thumb"),
                isVideo = true,
                mediaGroup = group
            ))
        }
        if (vxImage && direct.isNotBlank() && isHttpMediaUrl(direct)) {
            return listOf(XMediaCandidate(direct, isGif = false, isVideo = false, mediaGroup = group))
        }

        val formats = entry.optJSONArray("formats")
        val fxVariants = (0 until (formats?.length() ?: 0))
            .mapNotNull { formats?.optJSONObject(it) }
            .mapNotNull { format ->
                val url = format.optString("url")
                val container = format.optString("container").lowercase()
                val codec = format.optString("codec").lowercase()
                val formatHint = format.optString("format").ifBlank { format.optString("content_type") }.lowercase()
                val isMp4 = container == "mp4" || formatHint.contains("video/mp4") || isMp4Url(url)
                val androidFriendly = isAndroidFriendlyCodec(codec) && !urlImpliesUnsupportedCodec(url)
                if (isHttpMediaUrl(url) && isMp4 && androidFriendly && !url.contains(".m3u8", true)) {
                    Triple(url, codecRank(codec), format.optInt("bitrate"))
                } else null
            }

        val videoInfo = entry.optJSONObject("video_info") ?: entry.optJSONObject("videoInfo")
        val variants = videoInfo?.optJSONArray("variants") ?: entry.optJSONArray("variants")
        val legacyVariants = (0 until (variants?.length() ?: 0))
            .mapNotNull { variants?.optJSONObject(it) }
            .mapNotNull { variant ->
                val url = variant.optString("url")
                val codec = variant.optString("codec").lowercase()
                val isMp4 = variant.optString("content_type").equals("video/mp4", true) || isMp4Url(url)
                val androidFriendly = isAndroidFriendlyCodec(codec) && !urlImpliesUnsupportedCodec(url)
                if (isHttpMediaUrl(url) && isMp4 && androidFriendly && !url.contains(".m3u8", true)) {
                    Triple(url, codecRank(codec), variant.optInt("bitrate", variant.optInt("bit_rate")))
                } else null
            }

        val variantsFound = (legacyVariants + fxVariants)
            .distinctBy { it.first }
            .sortedWith(compareByDescending<Triple<String, Int, Int>> { it.second }.thenByDescending { it.third })

        if (gif || type == "video" || direct.contains("/vid/") ||
            isMp4Url(direct) || isMp4Url(transcode) || variantsFound.isNotEmpty()) {
            val urls = variantsFound.map { it.first }.toMutableList()
            // FxTwitter can expose GIF transcoding URLs under photos as well
            // as videos. In that shape the URL may omit the .mp4 suffix, so
            // use the declared video/mp4 format plus the trusted video CDN.
            // FxTwitter's documented Photo shape can mark an attachment
            // as type="gif" while its transcode_url has no .mp4 suffix and
            // format is only a short label (for example "mp4"). For GIFs,
            // the trusted video.twimg.com host is the authoritative signal:
            // prefer this actual transcode over reconstructing a URL from
            // the poster thumbnail's tweet_video_thumb identifier.
            if (urls.isEmpty() && gif && isHttpVideoUrl(transcode) &&
                !transcode.contains(".m3u8", true) && !urlImpliesUnsupportedCodec(transcode)) {
                urls += transcode
            }
            if (urls.isEmpty() && isHttpVideoUrl(transcode) &&
                (declaredFormat.contains("video/mp4") || isMp4Url(transcode)) && !urlImpliesUnsupportedCodec(transcode)) {
                urls += transcode
            }
            if (urls.isEmpty() && isHttpVideoUrl(direct) &&
                (declaredFormat.contains("video/mp4") || isMp4Url(direct)) && !urlImpliesUnsupportedCodec(direct)) {
                urls += direct
            }
            // A direct/default URL may use an unsupported codec (for example
            // AV1). Keep it only as a last-resort candidate when metadata did
            // not provide any compatible MP4 variants.
            if (urls.isEmpty()) {
                if (isHttpMediaUrl(transcode) && isMp4Url(transcode) && !transcode.contains(".m3u8", true) && !urlImpliesUnsupportedCodec(transcode)) urls += transcode
                if (isHttpMediaUrl(direct) && isMp4Url(direct) && !direct.contains(".m3u8", true) && !urlImpliesUnsupportedCodec(direct)) urls += direct
            }
            if (urls.isEmpty() && gif) {
                val thumbId = Regex(
                    """tweet_video_thumb/([A-Za-z0-9_-]+)\.(?:jpg|jpeg|png)""",
                    RegexOption.IGNORE_CASE
                ).find(thumbnail.ifBlank { direct })?.groupValues?.get(1)
                if (thumbId != null) {
                    val fallbackUrl = "https://video.twimg.com/tweet_video/$thumbId.mp4"
                    if (!urlImpliesUnsupportedCodec(fallbackUrl)) urls += fallbackUrl
                }
            }
            return urls.distinct().filter(::isHttpMediaUrl).map { url ->
                XMediaCandidate(url, isGif = gif, isVideo = true, mediaGroup = group)
            }
        }

        return if (type == "photo" || direct.isNotBlank()) {
            listOfNotNull(direct.takeIf { isHttpMediaUrl(it) && !it.contains(".m3u8", true) && !urlImpliesUnsupportedCodec(it) }
                ?.let { XMediaCandidate(it, isGif = false, isVideo = false, mediaGroup = group) })
        } else emptyList()
    }

    private fun isAndroidFriendlyCodec(codec: String): Boolean {
        val lower = codec.lowercase()
        if (lower.isBlank()) return true
        return lower.contains("h264") || lower.contains("avc1") || lower.contains("avc") || lower.contains("mp4v")
    }

    private fun urlImpliesUnsupportedCodec(url: String): Boolean {
        val lower = url.lowercase()
        return lower.contains("/av1/") || lower.contains("/av01/") ||
            lower.contains("codec=av1") || lower.contains("codec=av01") ||
            lower.contains("/hevc/") || lower.contains("/hvc1/") || lower.contains("/hev1/")
    }

    private fun codecRank(codec: String): Int = when {
        codec.contains("h264") || codec.contains("avc") -> 3
        codec.isBlank() -> 2
        else -> 0
    }

    private fun isHttpVideoUrl(url: String): Boolean =
        url.startsWith("https://video.twimg.com/", true) ||
            url.startsWith("https://video-s.twimg.com/", true)

    private fun isHttpMediaUrl(url: String): Boolean =
        isHttpVideoUrl(url) || url.startsWith("https://pbs.twimg.com/", true)

    private fun isMp4Url(url: String) = url.substringBefore('?').endsWith(".mp4", true)
}
