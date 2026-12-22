package com.rahilanwar.gif2sticker

import org.json.JSONArray
import org.json.JSONObject

data class XMediaCandidate(
    val url: String,
    val isGif: Boolean,
    val isVideo: Boolean,
    /** All quality/codec variants for one post attachment share this key. */
    val mediaGroup: String = url,
    /** Optional human-readable label (for example post author or handle). */
    val author: String? = null
)

/**
 * Resolves X/FxTwitter/VXTwitter media without treating poster images or HLS
 * playlists as downloadable video. Deduplicates overlapping API arrays while
 * preserving fallback MP4/GIF variants for the same attachment.
 */
object XMediaResolver {

    private val TWEET_ID_REGEX = Regex("""(?:status|statuses)/(\d+)""", RegexOption.IGNORE_CASE)
    private val HANDLE_REGEX = Regex(
        """(?:https?://)?(?:www\.|mobile\.)?(?:x\.com|twitter\.com|fxtwitter\.com|vxtwitter\.com|fixupx\.com)/([A-Za-z0-9_]{1,15})/status/(\d+)""",
        RegexOption.IGNORE_CASE
    )
    private val THUMB_ID_REGEX = Regex(
        """tweet_video_thumb/([A-Za-z0-9_-]+)\.(?:jpg|jpeg|png|webp)""",
        RegexOption.IGNORE_CASE
    )
    private val DIRECT_MEDIA_EXTENSIONS = setOf("gif", "mp4", "webm", "mov", "m4v", "png", "jpg", "jpeg", "webp")

    fun extractTweetId(url: String): String? =
        TWEET_ID_REGEX.find(url.trim())?.groupValues?.get(1)

    fun extractHandle(url: String): String? =
        HANDLE_REGEX.find(url.trim())?.groupValues?.get(1)

    fun isDirectMediaUrl(rawUrl: String): Boolean {
        val trimmed = rawUrl.trim()
        if (!trimmed.startsWith("https://", ignoreCase = true) && !trimmed.startsWith("http://", ignoreCase = true)) {
            return false
        }
        val path = trimmed.substringBefore('?').substringBefore('#')
        val ext = path.substringAfterLast('.', "").lowercase()
        if (ext in DIRECT_MEDIA_EXTENSIONS) return true
        return false
    }

    fun resolve(payload: JSONObject): List<XMediaCandidate> {
        val status = payload.optJSONObject("status")
            ?: payload.optJSONObject("tweet")
            ?: payload
        val author = extractAuthor(status, payload)
        val results = LinkedHashMap<String, XMediaCandidate>()
        // Maps canonical attachment identity (e.g. tweet_video ID or filename stem)
        // to the group key first assigned, preventing duplicates when both
        // media.videos and media.all list the same GIF/video.
        val canonicalToGroup = HashMap<String, String>()

        fun add(candidate: XMediaCandidate?) {
            if (candidate == null) return
            val dedupeKey = candidate.url.substringBefore('#')
            if (results.containsKey(dedupeKey)) return
            val canonical = canonicalMediaKey(candidate.url)
            val resolvedGroup = canonicalToGroup.getOrPut(canonical) { candidate.mediaGroup }
            results[dedupeKey] = candidate.copy(
                mediaGroup = resolvedGroup,
                author = candidate.author ?: author
            )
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
        val vxExtended = payload.optJSONArray("media_extended")
        if (vxExtended != null) {
            for (index in 0 until vxExtended.length()) {
                val entry = vxExtended.optJSONObject(index) ?: continue
                parse(entry, "vx-extended-$index")
                    .filter { !urlImpliesUnsupportedCodec(it.url) }
                    .forEach(::add)
            }
        }

        // Some VXTwitter responses only include mediaURLs.
        val vxUrls = payload.optJSONArray("mediaURLs")
        if (vxUrls != null) {
            for (index in 0 until vxUrls.length()) {
                val url = vxUrls.optString(index)
                if (!isHttpMediaUrl(url) || isHlsUrl(url) || urlImpliesUnsupportedCodec(url)) continue
                val isActualGif = isGifUrl(url)
                val gif = isActualGif ||
                    url.contains("/tweet_video/", true) ||
                    url.contains("/tweet_video_thumb/", true)
                val video = !isActualGif && (gif || isMp4Url(url) || isWebmUrl(url) || url.contains("/vid/", true))
                add(XMediaCandidate(url, isGif = gif, isVideo = video || gif, mediaGroup = "vx-url-$index"))
            }
        }

        // Last-resort reconstruction for the conventional tweet_video path.
        if (results.isEmpty()) {
            val raw = payload.toString()
            val direct = Regex(
                """https://video(?:-s)?\.twimg\.com/[A-Za-z0-9_./-]+\.mp4(?:\?[^\s"\\]*)?""",
                RegexOption.IGNORE_CASE
            ).find(raw)?.value
            val directGif = Regex(
                """https://(?:pbs|video(?:-s)?)\.twimg\.com/[A-Za-z0-9_./-]+\.gif(?:\?[^\s"\\]*)?""",
                RegexOption.IGNORE_CASE
            ).find(raw)?.value
            val thumbId = THUMB_ID_REGEX.find(raw)?.groupValues?.get(1)
            val url = directGif ?: direct ?: thumbId?.let { "https://video.twimg.com/tweet_video/$it.mp4" }
            if (url != null && !urlImpliesUnsupportedCodec(url)) {
                add(XMediaCandidate(url, isGif = true, isVideo = true, mediaGroup = "fallback"))
            }
        }
        return results.values.take(30)
    }

    private fun extractAuthor(status: JSONObject, payload: JSONObject): String? {
        val fxAuthor = status.optJSONObject("author")
        val screenName = fxAuthor?.optString("screen_name").orEmpty()
            .ifBlank { fxAuthor?.optString("handle").orEmpty() }
            .ifBlank { payload.optString("user_screen_name") }
        return screenName.trim().removePrefix("@").takeIf { it.isNotBlank() }
    }

    private fun canonicalMediaKey(url: String): String {
        val clean = url.substringBefore('?').substringBefore('#').lowercase()
        val thumbMatch = THUMB_ID_REGEX.find(clean)?.groupValues?.get(1)
        if (thumbMatch != null) return "tweet_video:$thumbMatch"
        val tweetVideoMatch = Regex("""/tweet_video/([a-z0-9_-]+)""").find(clean)?.groupValues?.get(1)
        if (tweetVideoMatch != null) return "tweet_video:$tweetVideoMatch"
        return clean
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
            direct.contains("/tweet_video/", true) ||
            thumbnail.contains("tweet_video_thumb", true) ||
            isGifUrl(direct) ||
            isGifUrl(transcode)
        val vxImage = type == "image"

        if (group.startsWith("vx-extended") &&
            type in setOf("video", "gif") && direct.isNotBlank() &&
            (isHttpVideoUrl(direct) || (gif && isHttpMediaUrl(direct))) &&
            !isHlsUrl(direct) && !urlImpliesUnsupportedCodec(direct)
        ) {
            return listOf(
                XMediaCandidate(
                    url = direct,
                    isGif = gif || direct.contains("/tweet_video/", true) || thumbnail.contains("tweet_video_thumb", true),
                    isVideo = true,
                    mediaGroup = group
                )
            )
        }
        if (vxImage && direct.isNotBlank() && isHttpMediaUrl(direct)) {
            return listOf(
                XMediaCandidate(
                    url = direct,
                    isGif = isGifUrl(direct),
                    isVideo = isGifUrl(direct),
                    mediaGroup = group
                )
            )
        }

        val formats = entry.optJSONArray("formats")
        val fxVariants = (0 until (formats?.length() ?: 0))
            .mapNotNull { formats?.optJSONObject(it) }
            .mapNotNull { format ->
                val url = format.optString("url")
                val container = format.optString("container").lowercase()
                val codec = format.optString("codec").lowercase()
                val formatHint = format.optString("format").ifBlank { format.optString("content_type") }.lowercase()
                val isSupported = container in setOf("mp4", "gif") ||
                    formatHint.contains("video/mp4") ||
                    formatHint.contains("image/gif") ||
                    isMp4Url(url) ||
                    isGifUrl(url)
                val androidFriendly = isAndroidFriendlyCodec(codec) && !urlImpliesUnsupportedCodec(url)
                if (isHttpMediaUrl(url) && isSupported && androidFriendly && !isHlsUrl(url)) {
                    Triple(url, codecRank(codec, url), format.optInt("bitrate"))
                } else null
            }

        val videoInfo = entry.optJSONObject("video_info") ?: entry.optJSONObject("videoInfo")
        val variants = videoInfo?.optJSONArray("variants") ?: entry.optJSONArray("variants")
        val legacyVariants = (0 until (variants?.length() ?: 0))
            .mapNotNull { variants?.optJSONObject(it) }
            .mapNotNull { variant ->
                val url = variant.optString("url")
                val codec = variant.optString("codec").lowercase()
                val contentType = variant.optString("content_type").lowercase()
                val isSupported = contentType == "video/mp4" || contentType == "image/gif" ||
                    isMp4Url(url) || isGifUrl(url)
                val androidFriendly = isAndroidFriendlyCodec(codec) && !urlImpliesUnsupportedCodec(url)
                if (isHttpMediaUrl(url) && isSupported && androidFriendly && !isHlsUrl(url)) {
                    Triple(url, codecRank(codec, url), variant.optInt("bitrate", variant.optInt("bit_rate")))
                } else null
            }

        val variantsFound = (legacyVariants + fxVariants)
            .distinctBy { it.first }
            .sortedWith(compareByDescending<Triple<String, Int, Int>> { it.second }.thenByDescending { it.third })

        if (gif || type == "video" || direct.contains("/vid/", true) ||
            isMp4Url(direct) || isMp4Url(transcode) || variantsFound.isNotEmpty()
        ) {
            val urls = variantsFound.map { it.first }.toMutableList()
            if (urls.isEmpty() && gif && isHttpVideoUrl(transcode) &&
                !isHlsUrl(transcode) && !urlImpliesUnsupportedCodec(transcode)
            ) {
                urls += transcode
            }
            if (urls.isEmpty() && isHttpVideoUrl(transcode) &&
                (declaredFormat.contains("video/mp4") || isMp4Url(transcode)) &&
                !urlImpliesUnsupportedCodec(transcode)
            ) {
                urls += transcode
            }
            if (urls.isEmpty() && isHttpVideoUrl(direct) &&
                (declaredFormat.contains("video/mp4") || isMp4Url(direct)) &&
                !urlImpliesUnsupportedCodec(direct)
            ) {
                urls += direct
            }
            if (urls.isEmpty()) {
                if (isHttpMediaUrl(transcode) && (isMp4Url(transcode) || isGifUrl(transcode)) &&
                    !isHlsUrl(transcode) && !urlImpliesUnsupportedCodec(transcode)
                ) urls += transcode
                if (isHttpMediaUrl(direct) && (isMp4Url(direct) || isGifUrl(direct)) &&
                    !isHlsUrl(direct) && !urlImpliesUnsupportedCodec(direct)
                ) urls += direct
            }
            // Add reconstructed tweet_video fallback when no direct URL resolved.
            if (urls.isEmpty() && gif) {
                val thumbId = THUMB_ID_REGEX.find(thumbnail.ifBlank { direct })?.groupValues?.get(1)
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
            listOfNotNull(
                direct.takeIf { isHttpMediaUrl(it) && !isHlsUrl(it) && !urlImpliesUnsupportedCodec(it) }
                    ?.let { XMediaCandidate(it, isGif = isGifUrl(it), isVideo = isGifUrl(it), mediaGroup = group) }
            )
        } else emptyList()
    }

    private fun isAndroidFriendlyCodec(codec: String): Boolean {
        val lower = codec.lowercase()
        if (lower.isBlank()) return true
        return lower.contains("h264") || lower.contains("avc1") || lower.contains("avc") ||
            lower.contains("mp4v") || lower.contains("gif")
    }

    private fun urlImpliesUnsupportedCodec(url: String): Boolean {
        val lower = url.lowercase()
        return lower.contains("/av1/") || lower.contains("/av01/") ||
            lower.contains("codec=av1") || lower.contains("codec=av01") ||
            lower.contains("/hevc/") || lower.contains("/hvc1/") || lower.contains("/hev1/")
    }

    private fun codecRank(codec: String, url: String): Int = when {
        isGifUrl(url) -> 4
        codec.contains("h264") || codec.contains("avc") -> 3
        codec.isBlank() -> 2
        else -> 0
    }

    private fun isHttpVideoUrl(url: String): Boolean =
        url.startsWith("https://video.twimg.com/", true) ||
            url.startsWith("https://video-s.twimg.com/", true)

    private fun isHttpMediaUrl(url: String): Boolean =
        isHttpVideoUrl(url) || url.startsWith("https://pbs.twimg.com/", true)

    private fun isHlsUrl(url: String): Boolean =
        url.substringBefore('?').endsWith(".m3u8", true) || url.contains(".m3u8", true)

    private fun isMp4Url(url: String): Boolean =
        url.substringBefore('?').substringBefore('#').endsWith(".mp4", true)

    private fun isWebmUrl(url: String): Boolean =
        url.substringBefore('?').substringBefore('#').endsWith(".webm", true)

    private fun isGifUrl(url: String): Boolean =
        url.substringBefore('?').substringBefore('#').endsWith(".gif", true)
}
