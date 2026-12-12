package com.example.tuneflow.data

import com.example.tuneflow.model.TrackItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class InnerTubeClient(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .build()
) {
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    suspend fun searchTracks(query: String, moodHint: String = "Energize"): List<TrackItem> =
        withContext(Dispatchers.IO) {
            val rawJson = searchRaw(query) ?: return@withContext emptyList()
            parseTracksFromJson(rawJson, moodHint)
        }

    suspend fun searchRaw(query: String): String? = withContext(Dispatchers.IO) {
        // params বাদ দেওয়া হয়েছে যাতে শুধু Songs-এ সীমাবদ্ধ না থেকে ভিডিও গান ও অন্যান্য মিউজিক রেজাল্টও আসে
        val payload = JSONObject().apply {
            put("query", query)
            put("context", JSONObject().apply {
                put("client", JSONObject().apply {
                    put("clientName", "WEB_REMIX")
                    put("clientVersion", "1.20251201.01.00")
                    put("hl", "en")
                    put("gl", "BD")
                    put("platform", "DESKTOP")
                })
                put("user", JSONObject().apply {
                    put("lockedSafetyMode", false)
                })
                put("request", JSONObject().apply {
                    put("useSsl", true)
                })
            })
        }

        val request = Request.Builder()
            .url("https://music.youtube.com/youtubei/v1/search?prettyPrint=false")
            .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36")
            .header("X-YouTube-Client-Name", "67")
            .header("X-YouTube-Client-Version", "1.20251201.01.00")
            .header("Origin", "https://music.youtube.com")
            .header("Referer", "https://music.youtube.com/")
            .header("Content-Type", "application/json")
            .post(payload.toString().toRequestBody(jsonMediaType))
            .build()

        runCatching {
            httpClient.newCall(request).execute().use { resp ->
                if (resp.isSuccessful) resp.body?.string() else null
            }
        }.getOrNull()
    }

    private fun parseTracksFromJson(rawJson: String, moodHint: String): List<TrackItem> {
        val results = mutableListOf<TrackItem>()
        val seenIds = HashSet<String>()

        runCatching {
            val root = JSONObject(rawJson)
            extractMusicItems(root, results, seenIds, moodHint)
            if (results.size < 10) {
                collectCandidates(root, results, seenIds, moodHint)
            }
        }

        return results.take(25)
    }

    private fun extractMusicItems(
        node: Any?,
        out: MutableList<TrackItem>,
        seenIds: HashSet<String>,
        moodHint: String
    ) {
        if (node == null || out.size >= 25) return

        when (node) {
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    extractMusicItems(node.opt(i), out, seenIds, moodHint)
                    if (out.size >= 25) break
                }
            }

            is JSONObject -> {
                val renderer = node.optJSONObject("musicResponsiveListItemRenderer")
                if (renderer != null) {
                    val videoId = findVideoIdInRenderer(renderer)
                    if (!videoId.isNullOrBlank() && seenIds.add(videoId)) {
                        val texts = mutableListOf<String>()
                        extractTexts(renderer, texts)
                        val title = texts.firstOrNull { it.isNotBlank() }
                        val artist = texts.drop(1).firstOrNull { it.isNotBlank() && it != title }
                            ?: "YouTube Music"
                        val thumb = resolveSharpThumbnail(renderer, videoId)

                        if (!title.isNullOrBlank()) {
                            out.add(
                                TrackItem(
                                    id = videoId,
                                    title = title,
                                    artist = artist,
                                    thumbnailUrl = thumb,
                                    mood = moodHint
                                )
                            )
                        }
                    }
                }

                val keys = node.keys()
                while (keys.hasNext()) {
                    extractMusicItems(node.opt(keys.next()), out, seenIds, moodHint)
                    if (out.size >= 25) break
                }
            }
        }
    }

    private fun findVideoIdInRenderer(node: Any?): String? {
        if (node == null) return null
        when (node) {
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    findVideoIdInRenderer(node.opt(i))?.let { return it }
                }
            }
            is JSONObject -> {
                val watchId = node.optJSONObject("watchEndpoint")
                    ?.optString("videoId")
                    ?.takeIf { it.isNotBlank() }
                if (watchId != null) return watchId

                val playlistItemId = node.optJSONObject("playlistItemData")
                    ?.optString("videoId")
                    ?.takeIf { it.isNotBlank() }
                if (playlistItemId != null) return playlistItemId

                val keys = node.keys()
                while (keys.hasNext()) {
                    findVideoIdInRenderer(node.opt(keys.next()))?.let { return it }
                }
            }
        }
        return null
    }

    private fun collectCandidates(
        node: Any?,
        out: MutableList<TrackItem>,
        seenIds: HashSet<String>,
        moodHint: String
    ) {
        if (node == null || out.size >= 25) return

        when (node) {
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    collectCandidates(node.opt(i), out, seenIds, moodHint)
                    if (out.size >= 25) break
                }
            }

            is JSONObject -> {
                val watchVideoId = node.optJSONObject("navigationEndpoint")
                    ?.optJSONObject("watchEndpoint")
                    ?.optString("videoId")
                    ?.takeIf { it.isNotBlank() }

                val directVideoId = node.optString("videoId").takeIf {
                    it.isNotBlank() && it.length in 8..16
                }

                val candidateId = watchVideoId ?: directVideoId

                if (candidateId != null && seenIds.add(candidateId)) {
                    val texts = mutableListOf<String>()
                    extractTexts(node, texts)

                    val title = texts.firstOrNull { it.isNotBlank() }
                    val artist = texts.drop(1).firstOrNull { it.isNotBlank() && it != title }
                        ?: "YouTube"

                    if (!title.isNullOrBlank()) {
                        val thumb = resolveSharpThumbnail(node, candidateId)
                        out.add(
                            TrackItem(
                                id = candidateId,
                                title = title,
                                artist = artist,
                                thumbnailUrl = thumb,
                                mood = moodHint
                            )
                        )
                    }
                }

                val keys = node.keys()
                while (keys.hasNext()) {
                    collectCandidates(node.opt(keys.next()), out, seenIds, moodHint)
                    if (out.size >= 25) break
                }
            }
        }
    }

    private fun extractTexts(node: Any?, texts: MutableList<String>) {
        if (node == null || texts.size >= 6) return
        when (node) {
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    extractTexts(node.opt(i), texts)
                    if (texts.size >= 6) break
                }
            }
            is JSONObject -> {
                val simpleText = node.optString("simpleText")
                if (simpleText.isNotBlank() && !simpleText.startsWith("http")) {
                    texts.add(simpleText)
                }
                val runs = node.optJSONArray("runs")
                if (runs != null && runs.length() > 0) {
                    val combined = buildString {
                        for (i in 0 until runs.length()) {
                            append(runs.optJSONObject(i)?.optString("text").orEmpty())
                        }
                    }.trim()
                    if (combined.isNotBlank() && !combined.startsWith("http")) {
                        texts.add(combined)
                    }
                }
                val keys = node.keys()
                while (keys.hasNext()) {
                    extractTexts(node.opt(keys.next()), texts)
                    if (texts.size >= 6) break
                }
            }
        }
    }

    private fun resolveSharpThumbnail(node: Any?, videoId: String): String {
        val candidates = mutableListOf<Pair<Int, String>>()
        collectThumbnails(node, candidates)

        // সবথেকে বড় রেজোলিউশন (width * height বা width) বেছে নেওয়া
        val bestFromJson = candidates
            .filter { it.second.startsWith("http") }
            .maxByOrNull { it.first }
            ?.second

        if (!bestFromJson.isNullOrBlank()) {
            // lh3 / ggpht বা ytimg-এ বড় সাইজ নিশ্চিত করা
            val upgraded = bestFromJson
                .replace(Regex("=w\\d+-h\\d+.*$"), "=w600-h600-l90-rj")
                .replace("default.jpg", "hqdefault.jpg")
            return upgraded
        }

        return "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"
    }

    private fun collectThumbnails(node: Any?, out: MutableList<Pair<Int, String>>) {
        if (node == null) return
        when (node) {
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    collectThumbnails(node.opt(i), out)
                }
            }
            is JSONObject -> {
                val thumbs = node.optJSONArray("thumbnails")
                if (thumbs != null && thumbs.length() > 0) {
                    for (i in 0 until thumbs.length()) {
                        val t = thumbs.optJSONObject(i) ?: continue
                        val url = t.optString("url").takeIf { it.isNotBlank() } ?: continue
                        val w = t.optInt("width", 0)
                        val h = t.optInt("height", 0)
                        val area = if (w > 0 && h > 0) w * h else w
                        out.add(area to url)
                    }
                }
                val keys = node.keys()
                while (keys.hasNext()) {
                    collectThumbnails(node.opt(keys.next()), out)
                }
            }
        }
    }
}
