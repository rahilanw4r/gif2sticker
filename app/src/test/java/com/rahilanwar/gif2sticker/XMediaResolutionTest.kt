package com.rahilanwar.gif2sticker

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class XMediaResolutionTest {

    @Test
    fun testTweetIdExtraction() {
        val regex = Regex("""(?:status|statuses)/(\d+)""", RegexOption.IGNORE_CASE)
        val urls = listOf(
            "https://x.com/user/status/1848831595014459513" to "1848831595014459513",
            "https://twitter.com/user/status/1848831595014459513" to "1848831595014459513",
            "https://fxtwitter.com/i/status/1848831595014459513" to "1848831595014459513",
            "https://fixupx.com/user/statuses/1848831595014459513?s=20" to "1848831595014459513",
            "https://vxtwitter.com/user/status/12345" to "12345"
        )
        for ((url, expectedId) in urls) {
            val matched = regex.find(url.trim())?.groupValues?.get(1)
            assertEquals("Failed to match ID for $url", expectedId, matched)
        }
    }

    @Test
    fun testTwitterGifThumbRewriting() {
        val thumbUrl = "https://pbs.twimg.com/tweet_video_thumb/GLZ-FjEX0AAx7zB.jpg"
        val thumbMatch = Regex("""tweet_video_thumb/([a-zA-Z0-9_-]+)\.(?:jpg|jpeg|png)""", RegexOption.IGNORE_CASE)
            .find(thumbUrl)?.groupValues?.get(1)
        assertNotNull(thumbMatch)
        assertEquals("GLZ-FjEX0AAx7zB", thumbMatch)
        val expectedVideoUrl = "https://video.twimg.com/tweet_video/GLZ-FjEX0AAx7zB.mp4"
        assertEquals(expectedVideoUrl, "https://video.twimg.com/tweet_video/$thumbMatch.mp4")
    }

    @Test
    fun testLegacyXAnimatedGifVideoInfoVariants() {
        val payload = JSONObject().put("tweet", JSONObject()
            .put("extended_entities", JSONObject().put("media", JSONArray().put(JSONObject()
                .put("type", "animated_gif")
                .put("media_url_https", "https://pbs.twimg.com/tweet_video_thumb/legacy123.jpg")
                .put("video_info", JSONObject().put("variants", JSONArray().put(JSONObject()
                    .put("content_type", "video/mp4")
                    .put("bitrate", 0)
                    .put("url", "https://video.twimg.com/tweet_video/legacy123.mp4"))))))))
        val resolved = XMediaResolver.resolve(payload)
        assertEquals(1, resolved.size)
        assertTrue(resolved.single().isGif)
        assertTrue(resolved.single().isVideo)
        assertEquals("https://video.twimg.com/tweet_video/legacy123.mp4", resolved.single().url)
    }

    @Test
    fun testFxTwitterGifUsesH264FormatEvenWhenCodecHasProfileSuffix() {
        val payload = JSONObject().put("status", JSONObject().put("media", JSONObject()
            .put("videos", JSONArray().put(JSONObject()
                .put("type", "gif")
                .put("url", "https://pbs.twimg.com/tweet_video_thumb/fx123.jpg")
                .put("thumbnail_url", "https://pbs.twimg.com/tweet_video_thumb/fx123.jpg")
                .put("formats", JSONArray().put(JSONObject()
                    .put("container", "mp4")
                    .put("codec", "avc1.64001f")
                    .put("bitrate", 0)
                    .put("url", "https://video.twimg.com/tweet_video/fx123.mp4")))))))
        val resolved = XMediaResolver.resolve(payload)
        assertEquals(1, resolved.size)
        assertTrue(resolved.single().isGif)
        assertEquals("https://video.twimg.com/tweet_video/fx123.mp4", resolved.single().url)
    }

    @Test
    fun testXApiV2IncludedAnimatedGifVariants() {
        val variant = JSONObject()
            .put("content_type", "video/mp4")
            .put("bit_rate", 0)
            .put("url", "https://video.twimg.com/tweet_video/v2gif.mp4")
        val media = JSONObject()
            .put("media_key", "16_123")
            .put("type", "animated_gif")
            .put("preview_image_url", "https://pbs.twimg.com/tweet_video_thumb/v2gif.jpg")
            .put("variants", JSONArray().put(variant))
        val includes = JSONObject().put("media", JSONArray().put(media))
        val payload = JSONObject().put("includes", includes)

        val resolved = XMediaResolver.resolve(payload)
        assertEquals(1, resolved.size)
        assertTrue(resolved.single().isGif)
        assertTrue(resolved.single().isVideo)
        assertEquals("https://video.twimg.com/tweet_video/v2gif.mp4", resolved.single().url)
    }
    @Test
    fun testTwitterGifFormatResolution() {
        val payload = JSONObject().put("tweet", JSONObject().put("media", JSONObject()
            .put("videos", JSONArray().put(JSONObject()
                .put("type", "gif")
                .put("url", "https://video.twimg.com/tweet_video/test1234.mp4?tag=12")
                .put("thumbnail_url", "https://pbs.twimg.com/tweet_video_thumb/test1234.jpg")))))

        val resolved = XMediaResolver.resolve(payload)
        assertEquals(1, resolved.size)
        assertTrue(resolved.first().isGif)
        assertTrue(resolved.first().url.startsWith("https://video.twimg.com/tweet_video/test1234.mp4"))
    }

    @Test
    fun testGifPrefersH264Mp4OverDefaultCodecUrl() {
        val payload = JSONObject().put("status", JSONObject().put("media", JSONObject()
            .put("videos", JSONArray().put(JSONObject()
                .put("type", "gif")
                .put("url", "https://video.twimg.com/tweet_video/default_av1.mp4")
                .put("formats", JSONArray()
                    .put(JSONObject()
                        .put("container", "mp4")
                        .put("codec", "av1")
                        .put("bitrate", 2_000_000)
                        .put("url", "https://video.twimg.com/tweet_video/av1.mp4"))
                    .put(JSONObject()
                        .put("container", "mp4")
                        .put("codec", "h264")
                        .put("bitrate", 900_000)
                        .put("url", "https://video.twimg.com/tweet_video/h264.mp4")))))))
        val resolved = XMediaResolver.resolve(payload)
        assertEquals(1, resolved.size)
        assertTrue(resolved.single().isGif)
        assertTrue(resolved.single().isVideo)
        assertEquals("https://video.twimg.com/tweet_video/h264.mp4", resolved.single().url)
    }

    @Test
    fun testXPostWithMultiplePhotosResolvesEveryImage() {
        val photos = JSONArray()
            .put(JSONObject().put("type", "photo").put("url", "https://pbs.twimg.com/media/one.jpg"))
            .put(JSONObject().put("type", "photo").put("url", "https://pbs.twimg.com/media/two.jpg"))
            .put(JSONObject().put("type", "photo").put("url", "https://pbs.twimg.com/media/three.jpg"))
        val payload = JSONObject().put("status", JSONObject().put("media", JSONObject().put("photos", photos)))

        val resolved = XMediaResolver.resolve(payload)
        assertEquals(3, resolved.size)
        assertTrue(resolved.all { !it.isGif && !it.isVideo })
    }

    @Test
    fun testGifThumbnailCanBeConvertedToVideoUrlWhenDirectUrlMissing() {
        val payload = JSONObject().put("status", JSONObject().put("media", JSONObject()
            .put("videos", JSONArray().put(JSONObject()
                .put("type", "gif")
                .put("thumbnail_url", "https://pbs.twimg.com/tweet_video_thumb/abc_123.jpg")))))

        val resolved = XMediaResolver.resolve(payload)
        assertEquals("https://video.twimg.com/tweet_video/abc_123.mp4", resolved.single().url)
        assertTrue(resolved.single().isGif)
    }

    @Test
    fun testResolverKeepsFallbackMp4VariantsForSameAttachment() {
        val payload = JSONObject().put("status", JSONObject().put("media", JSONObject()
            .put("videos", JSONArray().put(JSONObject()
                .put("type", "gif")
                .put("formats", JSONArray()
                    .put(JSONObject().put("container", "mp4").put("codec", "h264")
                        .put("bitrate", 900_000).put("url", "https://video.twimg.com/tweet_video/high.mp4"))
                    .put(JSONObject().put("container", "mp4").put("codec", "avc1.4d401e")
                        .put("bitrate", 450_000).put("url", "https://video.twimg.com/tweet_video/low.mp4")))))))
        val resolved = XMediaResolver.resolve(payload)
        assertEquals(2, resolved.size)
        assertEquals("https://video.twimg.com/tweet_video/high.mp4", resolved[0].url)
        assertEquals("https://video.twimg.com/tweet_video/low.mp4", resolved[1].url)
        assertEquals(resolved[0].mediaGroup, resolved[1].mediaGroup)
    }

    @Test
    fun testResolverRejectsHlsAndNonHttpsMediaUrls() {
        val payload = JSONObject().put("status", JSONObject().put("media", JSONObject()
            .put("videos", JSONArray().put(JSONObject()
                .put("type", "video")
                .put("formats", JSONArray()
                    .put(JSONObject().put("container", "mp4").put("codec", "h264")
                        .put("url", "http://video.twimg.com/tweet_video/insecure.mp4"))
                    .put(JSONObject().put("container", "m3u8").put("codec", "h264")
                        .put("url", "https://video.twimg.com/tweet_video/stream.m3u8")))))))
        assertTrue(XMediaResolver.resolve(payload).isEmpty())
    }

    @Test
    fun testVxTwitterMediaExtendedResolvesGifMp4() {
        val payload = JSONObject()
            .put("media_extended", JSONArray().put(JSONObject()
                .put("type", "video")
                .put("url", "https://video.twimg.com/tweet_video/vxgif123.mp4")
                .put("thumbnail_url", "https://pbs.twimg.com/tweet_video_thumb/vxgif123.jpg")
                .put("duration_millis", 0)))
        val resolved = XMediaResolver.resolve(payload)
        assertEquals(1, resolved.size)
        assertTrue(resolved.single().isGif)
        assertTrue(resolved.single().isVideo)
        assertEquals("https://video.twimg.com/tweet_video/vxgif123.mp4", resolved.single().url)
    }

    @Test
    fun testVxTwitterMediaUrlsResolvesGifWithoutExtendedMetadata() {
        val payload = JSONObject().put("mediaURLs", JSONArray()
            .put("https://video.twimg.com/tweet_video/vxgif456.mp4"))
        val resolved = XMediaResolver.resolve(payload)
        assertEquals(1, resolved.size)
        assertTrue(resolved.single().isGif)
        assertTrue(resolved.single().isVideo)
        assertEquals("https://video.twimg.com/tweet_video/vxgif456.mp4", resolved.single().url)
    }

    @Test
    fun testVxTwitterMixedMediaDoesNotTreatPhotosAsVideo() {
        val payload = JSONObject()
            .put("media_extended", JSONArray()
                .put(JSONObject().put("type", "video")
                    .put("url", "https://video.twimg.com/tweet_video/vxgif789.mp4")
                    .put("thumbnail_url", "https://pbs.twimg.com/tweet_video_thumb/vxgif789.jpg"))
                .put(JSONObject().put("type", "image")
                    .put("url", "https://pbs.twimg.com/media/vxphoto.jpg")))
        val resolved = XMediaResolver.resolve(payload)
        assertEquals(2, resolved.size)
        assertTrue(resolved.any { it.isGif && it.isVideo })
        assertTrue(resolved.any { !it.isGif && !it.isVideo })
    }

    @Test
    fun testResolverRejectsUnsupportedAv1Codec() {
        val payload = JSONObject().put("status", JSONObject().put("media", JSONObject()
            .put("videos", JSONArray().put(JSONObject()
                .put("type", "video")
                .put("formats", JSONArray()
                    .put(JSONObject().put("container", "mp4").put("codec", "av1")
                        .put("url", "https://video.twimg.com/tweet_video/bad_av1.mp4"))
                    .put(JSONObject().put("container", "mp4").put("codec", "h264")
                        .put("url", "https://video.twimg.com/tweet_video/good_h264.mp4")))))))
        val resolved = XMediaResolver.resolve(payload)
        assertEquals(1, resolved.size)
        assertEquals("https://video.twimg.com/tweet_video/good_h264.mp4", resolved.single().url)
    }

    @Test
    fun testResolverRejectsUnsupportedHevcUrl() {
        val payload = JSONObject().put("mediaURLs", JSONArray()
            .put("https://video.twimg.com/tweet_video/good.mp4")
            .put("https://video.twimg.com/tweet_video/hevc/bad.mp4"))
        val resolved = XMediaResolver.resolve(payload)
        assertEquals(1, resolved.size)
        assertEquals("https://video.twimg.com/tweet_video/good.mp4", resolved.single().url)
    }

    @Test
    fun testResolverDeduplicatesSameGifAcrossVideosAndAllArrays() {
        val gifEntry = JSONObject()
            .put("type", "gif")
            .put("url", "https://video.twimg.com/tweet_video/dup123.mp4")
            .put("thumbnail_url", "https://pbs.twimg.com/tweet_video_thumb/dup123.jpg")
        val dupEntry = JSONObject()
            .put("type", "gif")
            .put("url", "https://video.twimg.com/tweet_video/dup123.mp4?tag=14")
            .put("thumbnail_url", "https://pbs.twimg.com/tweet_video_thumb/dup123.jpg")
        val payload = JSONObject().put("status", JSONObject()
            .put("author", JSONObject().put("screen_name", "rahilanw4r"))
            .put("media", JSONObject()
                .put("videos", JSONArray().put(gifEntry))
                .put("all", JSONArray().put(dupEntry))))
        val resolved = XMediaResolver.resolve(payload)
        assertEquals(2, resolved.size)
        // Both variants share the same canonical mediaGroup so the downloader only saves it once.
        assertEquals(resolved[0].mediaGroup, resolved[1].mediaGroup)
        assertEquals("rahilanw4r", resolved[0].author)
    }

    @Test
    fun testResolverPrefersActualGifFormatWhenProvided() {
        val payload = JSONObject().put("status", JSONObject().put("media", JSONObject()
            .put("videos", JSONArray().put(JSONObject()
                .put("type", "gif")
                .put("formats", JSONArray()
                    .put(JSONObject().put("container", "mp4").put("codec", "h264")
                        .put("bitrate", 900_000).put("url", "https://video.twimg.com/tweet_video/clip.mp4"))
                    .put(JSONObject().put("container", "gif").put("codec", "gif")
                        .put("bitrate", 500_000).put("url", "https://pbs.twimg.com/media/clip.gif")))))))
        val resolved = XMediaResolver.resolve(payload)
        assertEquals(2, resolved.size)
        assertEquals("https://pbs.twimg.com/media/clip.gif", resolved[0].url)
        assertTrue(resolved[0].isGif)
    }

    @Test
    fun testIsDirectMediaUrl() {
        assertTrue(XMediaResolver.isDirectMediaUrl("https://media.giphy.com/media/abc/giphy.gif"))
        assertTrue(XMediaResolver.isDirectMediaUrl("https://example.com/clip.mp4?token=123"))
        assertTrue(!XMediaResolver.isDirectMediaUrl("https://x.com/user/status/123456"))
        assertTrue(!XMediaResolver.isDirectMediaUrl("not a url"))
    }
}

