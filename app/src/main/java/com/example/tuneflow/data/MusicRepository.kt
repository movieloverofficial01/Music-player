package com.example.tuneflow.data

import com.example.tuneflow.model.TrackItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

class MusicRepository(
    private val innerTubeClient: InnerTubeClient = InnerTubeClient(),
    private val streamResolver: StreamResolver = StreamResolver()
) {
    private val sampleTracks = listOf(
        TrackItem("dQw4w9WgXcQ", "Energize Beat 01", "Club Mix • Mood", "https://i.ytimg.com/vi/dQw4w9WgXcQ/hqdefault.jpg", "Energize"),
        TrackItem("3JZ_D3ELwOQ", "Feel Good Sunset", "Acoustic Lounge", "https://i.ytimg.com/vi/3JZ_D3ELwOQ/hqdefault.jpg", "Feel good"),
        TrackItem("kJQP7kiw5Fk", "Workout Pump", "High Tempo", "https://i.ytimg.com/vi/kJQP7kiw5Fk/hqdefault.jpg", "Workout"),
        TrackItem("21X5lGlDOfg", "Relax Night Rain", "Ambient Calm", "https://i.ytimg.com/vi/21X5lGlDOfg/hqdefault.jpg", "Relax")
    )

    suspend fun getTracks(mood: String, searchQuery: String): List<TrackItem> {
        val trimmed = searchQuery.trim()
        val moodHint = if (mood == "All") "Energize" else mood

        if (trimmed.isNotEmpty()) {
            val liveResults = innerTubeClient.searchTracks(trimmed, moodHint)
            if (liveResults.isNotEmpty()) {
                return liveResults
            }

            return sampleTracks.filter {
                it.title.contains(trimmed, ignoreCase = true) ||
                    it.artist.contains(trimmed, ignoreCase = true)
            }.ifEmpty { sampleTracks }
        }

        if (mood != "All") {
            val moodResults = innerTubeClient.searchTracks("$mood music", mood)
            if (moodResults.isNotEmpty()) {
                return moodResults
            }
            return sampleTracks.filter { it.mood.equals(mood, ignoreCase = true) }
        }

        return sampleTracks
    }

    suspend fun getStreamUri(videoId: String): String? = streamResolver.resolveAudioStreamUrl(videoId)

    suspend fun getAccountLibrary(cookie: String): List<TrackItem> = withContext(Dispatchers.IO) {
        if (cookie.isBlank()) return@withContext emptyList()
        try {
            val sapisid = cookie.split(";")
                .map { it.trim() }
                .firstOrNull { it.startsWith("SAPISID=") || it.startsWith("__Secure-3PAPISID=") }
                ?.substringAfter("=")
                .orEmpty()

            val origin = "https://music.youtube.com"
            val timestamp = System.currentTimeMillis() / 1000L
            val authHeader = if (sapisid.isNotBlank()) {
                val raw = "$timestamp $sapisid $origin"
                val digest = MessageDigest.getInstance("SHA-1")
                    .digest(raw.toByteArray(Charsets.UTF_8))
                    .joinToString("") { "%02x".format(it) }
                "SAPISIDHASH ${timestamp}_$digest"
            } else ""

            val url = URL("https://music.youtube.com/youtubei/v1/browse?prettyPrint=false")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = 12000
                readTimeout = 12000
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("Origin", origin)
                setRequestProperty("Referer", "$origin/")
                setRequestProperty("Cookie", cookie)
                setRequestProperty(
                    "User-Agent",
                    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
                )
                if (authHeader.isNotBlank()) {
                    setRequestProperty("Authorization", authHeader)
                    setRequestProperty("X-Origin", origin)
                }
            }

            val payload = """
                {
                  "context": {
                    "client": {
                      "clientName": "WEB_REMIX",
                      "clientVersion": "1.20261201.01.00",
                      "hl": "en",
                      "gl": "BD"
                    }
                  },
                  "browseId": "FEmusic_liked_videos"
                }
            """.trimIndent()

            conn.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
            val responseText = conn.inputStream.bufferedReader().use { it.readText() }
            val json = JSONObject(responseText)
            val parsed = mutableListOf<TrackItem>()

            fun extractRunsText(obj: JSONObject?, key: String): String {
                val runs = obj?.optJSONObject(key)?.optJSONArray("runs") ?: return ""
                return buildString {
                    for (i in 0 until runs.length()) {
                        append(runs.optJSONObject(i)?.optString("text").orEmpty())
                    }
                }
            }

            fun walk(node: Any?) {
                when (node) {
                    is JSONObject -> {
                        val renderer = node.optJSONObject("musicResponsiveListItemRenderer")
                        if (renderer != null) {
                            val videoId = renderer.optJSONObject("playlistItemData")?.optString("videoId").orEmpty()
                            val cols = renderer.optJSONArray("flexColumns")
                            val title = extractRunsText(
                                cols?.optJSONObject(0)?.optJSONObject("musicResponsiveListItemFlexColumnRenderer"),
                                "text"
                            )
                            val artist = extractRunsText(
                                cols?.optJSONObject(1)?.optJSONObject("musicResponsiveListItemFlexColumnRenderer"),
                                "text"
                            ).ifBlank { "YouTube Music Library" }

                            if (videoId.isNotBlank() && title.isNotBlank() && parsed.none { it.id == videoId }) {
                                parsed.add(
                                    TrackItem(
                                        id = videoId,
                                        title = title,
                                        artist = artist,
                                        thumbnailUrl = "https://i.ytimg.com/vi/$videoId/maxresdefault.jpg",
                                        mood = "Library"
                                    )
                                )
                            }
                        }
                        val keys = node.keys()
                        while (keys.hasNext()) {
                            walk(node.get(keys.next()))
                        }
                    }
                    is JSONArray -> {
                        for (i in 0 until node.length()) {
                            walk(node.get(i))
                        }
                    }
                }
            }

            walk(json)
            parsed
        } catch (_: Exception) {
            emptyList()
        }
    }
}
