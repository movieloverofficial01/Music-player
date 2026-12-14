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
            if (liveResults.isNotEmpty()) return liveResults
            return sampleTracks.filter {
                it.title.contains(trimmed, ignoreCase = true) || it.artist.contains(trimmed, ignoreCase = true)
            }.ifEmpty { sampleTracks }
        }

        if (mood != "All") {
            val moodResults = innerTubeClient.searchTracks("$mood music", mood)
            if (moodResults.isNotEmpty()) return moodResults
            return sampleTracks.filter { it.mood.equals(mood, ignoreCase = true) }
        }
        return sampleTracks
    }

    suspend fun getStreamUri(videoId: String): String? = streamResolver.resolveAudioStreamUrl(videoId)

    private fun buildAuthHeader(cookie: String, origin: String): String {
        val sapisid = cookie.split(";")
            .map { it.trim() }
            .firstOrNull { it.startsWith("SAPISID=") || it.startsWith("__Secure-3PAPISID=") }
            ?.substringAfter("=")
            .orEmpty()
        if (sapisid.isBlank()) return ""
        
        val timestamp = System.currentTimeMillis() / 1000L
        val raw = "$timestamp $sapisid $origin"
        val digest = MessageDigest.getInstance("SHA-1")
            .digest(raw.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        return "SAPISIDHASH ${timestamp}_$digest"
    }

    private fun fetchAccountMenu(cookie: String): JSONObject? {
        return try {
            val origin = "https://music.youtube.com"
            val url = URL("https://music.youtube.com/youtubei/v1/account/account_menu?prettyPrint=false")
            val clientVersion = "1.20241101.00.00"
            val authHeader = buildAuthHeader(cookie, origin)

            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = 14000
                readTimeout = 14000
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("Origin", origin)
                setRequestProperty("Referer", "$origin/")
                setRequestProperty("Cookie", cookie)
                setRequestProperty("X-Goog-AuthUser", "0")
                setRequestProperty("X-Origin", origin)
                setRequestProperty("X-Youtube-Client-Name", "67")
                setRequestProperty("X-Youtube-Client-Version", clientVersion)
                setRequestProperty("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36")
                if (authHeader.isNotBlank()) setRequestProperty("Authorization", authHeader)
            }

            val payload = """
                {
                  "context": {
                    "client": {
                      "clientName": "WEB_REMIX",
                      "clientVersion": "$clientVersion",
                      "hl": "en",
                      "gl": "BD"
                    }
                  }
                }
            """.trimIndent()

            conn.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
            val responseText = conn.inputStream.bufferedReader().use { it.readText() }
            JSONObject(responseText)
        } catch (e: Exception) { null }
    }

    private fun postBrowse(cookie: String, browseId: String): JSONObject? {
        return try {
            val cleanBrowseId = if (browseId.startsWith("PL") || browseId.startsWith("OLAK5uy_")) "VL$browseId" else browseId
            val origin = "https://music.youtube.com"
            val clientVersion = "1.20241101.00.00"
            val authHeader = buildAuthHeader(cookie, origin)

            val url = URL("https://music.youtube.com/youtubei/v1/browse?prettyPrint=false")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = 14000
                readTimeout = 14000
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("Origin", origin)
                setRequestProperty("Referer", "$origin/")
                setRequestProperty("Cookie", cookie)
                setRequestProperty("X-Goog-AuthUser", "0")
                setRequestProperty("X-Origin", origin)
                setRequestProperty("X-Youtube-Client-Name", "67")
                setRequestProperty("X-Youtube-Client-Version", clientVersion)
                setRequestProperty("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36")
                if (authHeader.isNotBlank()) setRequestProperty("Authorization", authHeader)
            }

            val payload = """
                {
                  "context": {
                    "client": {
                      "clientName": "WEB_REMIX",
                      "clientVersion": "$clientVersion",
                      "hl": "en",
                      "gl": "BD"
                    }
                  },
                  "browseId": "$cleanBrowseId"
                }
            """.trimIndent()

            conn.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
            val responseText = conn.inputStream.bufferedReader().use { it.readText() }
            JSONObject(responseText)
        } catch (e: Exception) { null }
    }

    private fun fetchContinuation(cookie: String, continuationToken: String): JSONObject? {
        return try {
            val origin = "https://music.youtube.com"
            val clientVersion = "1.20241101.00.00"
            val authHeader = buildAuthHeader(cookie, origin)

            val url = URL("https://music.youtube.com/youtubei/v1/browse?prettyPrint=false")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = 14000
                readTimeout = 14000
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("Origin", origin)
                setRequestProperty("Referer", "$origin/")
                setRequestProperty("Cookie", cookie)
                setRequestProperty("X-Goog-AuthUser", "0")
                setRequestProperty("X-Origin", origin)
                setRequestProperty("X-Youtube-Client-Name", "67")
                setRequestProperty("X-Youtube-Client-Version", clientVersion)
                setRequestProperty("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36")
                if (authHeader.isNotBlank()) setRequestProperty("Authorization", authHeader)
            }

            val payload = """
                {
                  "context": {
                    "client": {
                      "clientName": "WEB_REMIX",
                      "clientVersion": "$clientVersion",
                      "hl": "en",
                      "gl": "BD"
                    }
                  },
                  "continuation": "$continuationToken"
                }
            """.trimIndent()

            conn.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
            val responseText = conn.inputStream.bufferedReader().use { it.readText() }
            JSONObject(responseText)
        } catch (e: Exception) { null }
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

    private fun parseTracksFromJson(json: JSONObject, moodLabel: String): List<TrackItem> {
        val parsed = mutableListOf<TrackItem>()
        fun walk(node: Any?) {
            when (node) {
                is JSONObject -> {
                    val renderer = node.optJSONObject("musicResponsiveListItemRenderer")
                    if (renderer != null) {
                        val videoId = renderer.optJSONObject("playlistItemData")?.optString("videoId").orEmpty()
                            .ifBlank { renderer.optJSONObject("doubleTapCommand")?.optJSONObject("watchEndpoint")?.optString("videoId").orEmpty() }
                        val cols = renderer.optJSONArray("flexColumns")
                        val title = extractRunsText(cols?.optJSONObject(0)?.optJSONObject("musicResponsiveListItemFlexColumnRenderer"), "text")
                        val artist = extractRunsText(cols?.optJSONObject(1)?.optJSONObject("musicResponsiveListItemFlexColumnRenderer"), "text").ifBlank { "YouTube Music" }
                        val thumb = extractBestThumb(renderer).ifBlank { if (videoId.isNotBlank()) "https://i.ytimg.com/vi/$videoId/hqdefault.jpg" else "" }

                        if (videoId.isNotBlank() && title.isNotBlank() && parsed.none { it.id == videoId }) {
                            parsed.add(TrackItem(id = videoId, title = title, artist = artist, thumbnailUrl = thumb, mood = moodLabel))
                        }
                    }
                    val keys = node.keys()
                    while (keys.hasNext()) walk(node.get(keys.next()))
                }
                is JSONArray -> {
                    for (i in 0 until node.length()) walk(node.get(i))
                }
            }
        }
        walk(json)
        return parsed
    }

    private fun findContinuationToken(node: Any?): String? {
        if (node == null) return null
        when (node) {
            is JSONObject -> {
                val continuationCommand = node.optJSONObject("continuationCommand")
                if (continuationCommand != null) {
                    val token = continuationCommand.optString("token")
                    if (token.isNotBlank()) return token
                }
                val keys = node.keys()
                while (keys.hasNext()) {
                    findContinuationToken(node.get(keys.next()))?.let { return it }
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    findContinuationToken(node.get(i))?.let { return it }
                }
            }
        }
        return null
    }

    private fun findAccountHeader(node: Any?): JSONObject? {
        if (node == null) return null
        when (node) {
            is JSONObject -> {
                if (node.has("activeAccountHeaderRenderer")) return node.optJSONObject("activeAccountHeaderRenderer")
                val keys = node.keys()
                while (keys.hasNext()) { findAccountHeader(node.get(keys.next()))?.let { return it } }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) { findAccountHeader(node.get(i))?.let { return it } }
            }
        }
        return null
    }

    private fun extractAccountName(header: JSONObject): String {
        val accName = header.optJSONObject("accountName")?.optString("simpleText").orEmpty()
        if (accName.isNotBlank()) return accName
        val email = header.optJSONObject("email")?.optString("simpleText").orEmpty()
        return email.ifBlank { "Google Account" }
    }

    private fun extractAccountAvatar(header: JSONObject): String {
        val thumbs = header.optJSONObject("accountPhoto")?.optJSONArray("thumbnails") ?: return ""
        for (i in thumbs.length() - 1 downTo 0) {
            var u = thumbs.optJSONObject(i)?.optString("url").orEmpty()
            if (u.startsWith("//")) u = "https:$u"
            if (u.isNotBlank()) return u
        }
        return ""
    }

    private fun scanPlaylists(node: Any?, playlists: MutableList<AccountPlaylistItem>) {
        when (node) {
            is JSONObject -> {
                val twoRow = node.optJSONObject("musicTwoRowItemRenderer")
                if (twoRow != null) {
                    val title = extractRunsText(twoRow, "title")
                    val subtitle = extractRunsText(twoRow, "subtitle")
                    val browseId = twoRow.optJSONObject("navigationEndpoint")?.optJSONObject("browseEndpoint")?.optString("browseId").orEmpty()
                    val cover = extractBestThumb(twoRow)
                    if (title.isNotBlank() && browseId.isNotBlank() && playlists.none { it.browseId == browseId }) {
                        playlists.add(AccountPlaylistItem(id = browseId, browseId = browseId, title = title, subtitle = subtitle.ifBlank { "Playlist" }, trackCount = 0, coverUrl = cover))
                    }
                }
                val listRow = node.optJSONObject("musicResponsiveListItemRenderer")
                if (listRow != null && listRow.optJSONObject("playlistItemData") == null) {
                    val cols = listRow.optJSONArray("flexColumns")
                    val title = extractRunsText(cols?.optJSONObject(0)?.optJSONObject("musicResponsiveListItemFlexColumnRenderer"), "text")
                    val subtitle = extractRunsText(cols?.optJSONObject(1)?.optJSONObject("musicResponsiveListItemFlexColumnRenderer"), "text")
                    val browseId = listRow.optJSONObject("navigationEndpoint")?.optJSONObject("browseEndpoint")?.optString("browseId").orEmpty()
                    val cover = extractBestThumb(listRow)
                    if (title.isNotBlank() && browseId.isNotBlank() && playlists.none { it.browseId == browseId }) {
                        playlists.add(AccountPlaylistItem(id = browseId, browseId = browseId, title = title, subtitle = subtitle.ifBlank { "Playlist" }, trackCount = 0, coverUrl = cover))
                    }
                }
                val keys = node.keys()
                while (keys.hasNext()) scanPlaylists(node.get(keys.next()), playlists)
            }
            is JSONArray -> {
                for (i in 0 until node.length()) scanPlaylists(node.get(i), playlists)
            }
        }
    }

    suspend fun getAccountProfileAndLibrary(cookie: String): AccountProfileInfo = withContext(Dispatchers.IO) {
        if (cookie.isBlank()) return@withContext AccountProfileInfo("", "", emptyList(), emptyList())

        var detectedName = ""
        var detectedAvatar = ""
        val likedTracks = mutableListOf<TrackItem>()
        val playlists = mutableListOf<AccountPlaylistItem>()

        val accountMenuJson = fetchAccountMenu(cookie)
        accountMenuJson?.let { json ->
            findAccountHeader(json)?.let { header ->
                detectedName = extractAccountName(header)
                detectedAvatar = extractAccountAvatar(header)
            }
        }

        val likedJson = postBrowse(cookie, "FEmusic_liked_videos")
        likedJson?.let { likedTracks.addAll(parseTracksFromJson(it, "Liked")) }

        val playlistsJson = postBrowse(cookie, "FEmusic_liked_playlists")
        playlistsJson?.let { scanPlaylists(it, playlists) }

        AccountProfileInfo(
            name = detectedName,
            avatarUrl = detectedAvatar,
            likedTracks = likedTracks.distinctBy { it.id },
            playlists = playlists
        )
    }

    suspend fun getPlaylistTracks(browseId: String, cookie: String): List<TrackItem> = withContext(Dispatchers.IO) {
        if (browseId.isBlank()) return@withContext emptyList()
        
        val allTracks = mutableListOf<TrackItem>()
        var currentJson = postBrowse(cookie, browseId) ?: return@withContext emptyList()
        
        var safetyCounter = 0
        val maxPages = 50 // ৫০ পেজ পর্যন্ত লোড করবে
        
        while (safetyCounter < maxPages) {
            val pageTracks = parseTracksFromJson(currentJson, "Playlist")
            allTracks.addAll(pageTracks)
            
            val nextToken = findContinuationToken(currentJson)
            if (nextToken.isNullOrBlank()) break
            
            currentJson = fetchContinuation(cookie, nextToken) ?: break
            safetyCounter++
        }
        
        return@withContext allTracks.distinctBy { it.id }
    }
}
