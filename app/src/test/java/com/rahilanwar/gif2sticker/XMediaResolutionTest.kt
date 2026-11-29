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
    fun testTwitterGifFormatResolution() {
        val jsonPayload = JSONObject().apply {
            put("status", JSONObject().apply {
                put("media", JSONObject().apply {
                    put("videos", JSONArray().apply {
                        put(JSONObject().apply {
                            put("type", "gif")
                            put("url", "https://video.twimg.com/tweet_video/test1234.mp4")
                            put("thumbnail_url", "https://pbs.twimg.com/tweet_video_thumb/test1234.jpg")
                        })
                    })
                })
            })
        }

        val status = jsonPayload.optJSONObject("status")
        val videos = status?.optJSONObject("media")?.optJSONArray("videos")
        assertNotNull(videos)
        val entry = videos!!.optJSONObject(0)
        assertNotNull(entry)
        assertEquals("gif", entry.optString("type"))
        assertTrue(entry.optString("url").endsWith(".mp4"))
    }

    @Test
    fun testTimestampBoundsCalculation() {
        val durationMs = 1_000
        val count = 15
        val safeDurationUs = (durationMs.toLong() * 1_000L - 40_000L).coerceAtLeast(0L)
        val timestampsUs = (0 until count).map { index ->
            if (count > 1) index.toLong() * safeDurationUs / (count - 1) else 0L
        }
        assertEquals(0L, timestampsUs.first())
        assertTrue("Last timestamp must be within duration: ${timestampsUs.last()}", timestampsUs.last() < durationMs * 1_000L)
        assertEquals(960_000L, timestampsUs.last())
    }
}
