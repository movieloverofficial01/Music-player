package com.example.tuneflow.data

import com.example.tuneflow.model.TrackItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

data class AccountPlaylistItem(
    val id: String,
    val browseId: String,
    val title: String,
    val subtitle: String,
    val trackCount: Int,
    val coverUrl: String
)

data class AccountProfileInfo(
    val name: String,
    val avatarUrl: String,
    val likedTracks: List<TrackItem>,
    val playlists: List<AccountPlaylistItem>
)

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

    private fun postBrowse(cookie: String, browseId: String): JSONObject? {
        return try {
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
                setRequestProperty("X-Goog-AuthUser", "0")
                setRequestProperty(
                    "User-Agent",
                    "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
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
                  "browseId": "$browseId"
                }
            """.trimIndent()

            conn.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
            val responseText = conn.inputStream.bufferedReader().use { it.readText() }
            JSONObject(responseText)
        } catch (_: Exception) {
            null
        }
    }

    private fun extractRunsText(obj: JSONObject?, key: String): String {
        val runs = obj?.optJSONObject(key)?.optJSONArray("runs") ?: return ""
        return buildString {
            for (i in 0 until runs.length()) {
                append(runs.optJSONObject(i)?.optString("text").orEmpty())
            }
        }
    }

    private fun extractBestThumb(obj: JSONObject?): String {
        val thumbs = obj?.optJSONObject("thumbnail")?.optJSONObject("musicThumbnailRenderer")
            ?.optJSONObject("thumbnail")?.optJSONArray("thumbnails")
            ?: obj?.optJSONObject("thumbnail")?.optJSONArray("thumbnails")
            ?: return ""
        for (i in thumbs.length() - 1 downTo 0) {
            val u = thumbs.optJSONObject(i)?.optString("url").orEmpty()
            if (u.isNotBlank()) {
                return if (u.startsWith("//")) "https:$u" else u
            }
        }
        return ""
    }

    suspend fun getAccountProfileAndLibrary(cookie: String): AccountProfileInfo = withContext(Dispatchers.IO) {
        if (cookie.isBlank()) {
            return@withContext AccountProfileInfo("", "", emptyList(), emptyList())
        }

        var detectedName = ""
        var detectedAvatar = ""
        val likedTracks = mutableListOf<TrackItem>()
        val playlists = mutableListOf<AccountPlaylistItem>()

        val likedJson = postBrowse(cookie, "FEmusic_liked_videos")
        val libraryJson = postBrowse(cookie, "FEmusic_library_landing")

        fun scanAvatarAndName(node: Any?) {
            when (node) {
                is JSONObject -> {
                    if (detectedName.isBlank()) {
                        val accName = extractRunsText(node, "accountName")
                        if (accName.isNotBlank()) detectedName = accName
                    }
                    if (detectedAvatar.isBlank()) {
                        val thumbs = node.optJSONArray("thumbnails")
                        if (thumbs != null && thumbs.length() > 0) {
                            val candidate = thumbs.optJSONObject(thumbs.length() - 1)?.optString("url").orEmpty()
                            if (candidate.contains("googleusercontent.com")) {
                                detectedAvatar = if (candidate.startsWith("//")) "https:$candidate" else candidate
                            }
                        }
                    }
                    val keys = node.keys()
                    while (keys.hasNext()) {
                        scanAvatarAndName(node.get(keys.next()))
                    }
                }
                is JSONArray -> {
                    for (i in 0 until node.length()) {
                        scanAvatarAndName(node.get(i))
                    }
                }
            }
        }

        fun scanTracks(node: Any?) {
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
                        ).ifBlank { "YouTube Music" }
                        val thumb = extractBestThumb(renderer).ifBlank {
                            if (videoId.isNotBlank()) "https://i.ytimg.com/vi/$videoId/maxresdefault.jpg" else ""
                        }

                        if (videoId.isNotBlank() && title.isNotBlank() && likedTracks.none { it.id == videoId }) {
                            likedTracks.add(
                                TrackItem(
                                    id = videoId,
                                    title = title,
                                    artist = artist,
                                    thumbnailUrl = thumb,
                                    mood = "Liked"
                                )
                            )
                        }
                    }
                    val keys = node.keys()
                    while (keys.hasNext()) {
                        scanTracks(node.get(keys.next()))
                    }
                }
                is JSONArray -> {
                    for (i in 0 until node.length()) {
                        scanTracks(node.get(i))
                    }
                }
            }
        }

        fun scanPlaylists(node: Any?) {
            when (node) {
                is JSONObject -> {
                    val twoRow = node.optJSONObject("musicTwoRowItemRenderer")
                    if (twoRow != null) {
                        val title = extractRunsText(twoRow, "title")
                        val subtitle = extractRunsText(twoRow, "subtitle")
                        val browseId = twoRow.optJSONObject("navigationEndpoint")
                            ?.optJSONObject("browseEndpoint")
                            ?.optString("browseId").orEmpty()
                        val cover = extractBestThumb(twoRow)
                        if (title.isNotBlank() && browseId.isNotBlank() && playlists.none { it.browseId == browseId }) {
                            playlists.add(
                                AccountPlaylistItem(
                                    id = browseId,
                                    browseId = browseId,
                                    title = title,
                                    subtitle = subtitle.ifBlank { "Playlist • YouTube Music" },
                                    trackCount = 0,
                                    coverUrl = cover
                                )
                            )
                        }
                    }

                    val listRow = node.optJSONObject("musicResponsiveListItemRenderer")
                    if (listRow != null && listRow.optJSONObject("playlistItemData") == null) {
                        val cols = listRow.optJSONArray("flexColumns")
                        val title = extractRunsText(
                            cols?.optJSONObject(0)?.optJSONObject("musicResponsiveListItemFlexColumnRenderer"),
                            "text"
                        )
                        val subtitle = extractRunsText(
                            cols?.optJSONObject(1)?.optJSONObject("musicResponsiveListItemFlexColumnRenderer"),
                            "text"
                        )
                        val browseId = listRow.optJSONObject("navigationEndpoint")
                            ?.optJSONObject("browseEndpoint")
                            ?.optString("browseId").orEmpty()
                        val cover = extractBestThumb(listRow)
                        if (title.isNotBlank() && browseId.isNotBlank() && playlists.none { it.browseId == browseId }) {
                            playlists.add(
                                AccountPlaylistItem(
                                    id = browseId,
                                    browseId = browseId,
                                    title = title,
                                    subtitle = subtitle.ifBlank { "Playlist • YouTube Music" },
                                    trackCount = 0,
                                    coverUrl = cover
                                )
                            )
                        }
                    }

                    val keys = node.keys()
                    while (keys.hasNext()) {
                        scanPlaylists(node.get(keys.next()))
                    }
                }
                is JSONArray -> {
                    for (i in 0 until node.length()) {
                        scanPlaylists(node.get(i))
                    }
                }
            }
        }

        likedJson?.let {
            scanAvatarAndName(it)
            scanTracks(it)
        }
        libraryJson?.let {
            scanAvatarAndName(it)
            scanPlaylists(it)
            if (likedTracks.isEmpty()) scanTracks(it)
        }

        AccountProfileInfo(
            name = detectedName,
            avatarUrl = detectedAvatar,
            likedTracks = likedTracks,
            playlists = playlists
        )
    }

    suspend fun getPlaylistTracks(browseId: String, cookie: String): List<TrackItem> = withContext(Dispatchers.IO) {
        if (browseId.isBlank()) return@withContext emptyList()
        val json = postBrowse(cookie, browseId) ?: return@withContext emptyList()
        val results = mutableListOf<TrackItem>()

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
                        ).ifBlank { "YouTube Music" }
                        val thumb = extractBestThumb(renderer).ifBlank {
                            if (videoId.isNotBlank()) "https://i.ytimg.com/vi/$videoId/maxresdefault.jpg" else ""
                        }
                        if (videoId.isNotBlank() && title.isNotBlank() && results.none { it.id == videoId }) {
                            results.add(TrackItem(videoId, title, artist, thumb, "Playlist"))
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
        results
    }
}
