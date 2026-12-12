package com.example.tuneflow.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

class StreamResolver(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()
) {
    private val urlCache = ConcurrentHashMap<String, String>()
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    suspend fun resolveAudioStreamUrl(videoId: String): String? = withContext(Dispatchers.IO) {
        if (videoId.isBlank()) return@withContext null
        urlCache[videoId]?.let { return@withContext it }

        val clientConfigs = listOf(
            ClientProfile(
                clientName = "ANDROID",
                clientVersion = "19.29.37",
                userAgent = "com.google.android.youtube/19.29.37 (Linux; U; Android 14) gzip",
                extraClientFields = mapOf("androidSdkVersion" to 34)
            ),
            ClientProfile(
                clientName = "IOS",
                clientVersion = "19.29.1",
                userAgent = "com.google.ios.youtube/19.29.1 (iPhone16,2; U; CPU iOS 17_5_1 like Mac OS X)",
                extraClientFields = mapOf("deviceMake" to "Apple", "deviceModel" to "iPhone16,2")
            )
        )

        for (profile in clientConfigs) {
            val foundUrl = queryPlayerForAudioUrl(videoId, profile)
            if (!foundUrl.isNullOrBlank()) {
                urlCache[videoId] = foundUrl
                return@withContext foundUrl
            }
        }

        null
    }

    private fun queryPlayerForAudioUrl(videoId: String, profile: ClientProfile): String? {
        val payload = JSONObject().apply {
            put("videoId", videoId)
            put("contentCheckOk", true)
            put("racyCheckOk", true)
            put("context", JSONObject().apply {
                put("client", JSONObject().apply {
                    put("clientName", profile.clientName)
                    put("clientVersion", profile.clientVersion)
                    put("hl", "en")
                    put("gl", "BD")
                    profile.extraClientFields.forEach { (k, v) -> put(k, v) }
                })
            })
        }

        val request = Request.Builder()
            .url("https://www.youtube.com/youtubei/v1/player?prettyPrint=false")
            .header("User-Agent", profile.userAgent)
            .header("Content-Type", "application/json")
            .post(payload.toString().toRequestBody(jsonMediaType))
            .build()

        return runCatching {
            httpClient.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val body = resp.body?.string() ?: return@use null
                extractBestAudioUrl(JSONObject(body))
            }
        }.getOrNull()
    }

    private fun extractBestAudioUrl(root: JSONObject): String? {
        val streamingData = root.optJSONObject("streamingData") ?: return null
        val candidates = mutableListOf<Pair<Int, String>>()

        val arrays = listOfNotNull(
            streamingData.optJSONArray("adaptiveFormats"),
            streamingData.optJSONArray("formats")
        )

        for (arr in arrays) {
            collectAudioFormats(arr, candidates)
        }

        return candidates.maxByOrNull { it.first }?.second
    }

    private fun collectAudioFormats(array: JSONArray, out: MutableList<Pair<Int, String>>) {
        for (i in 0 until array.length()) {
            val item = array.optJSONObject(i) ?: continue
            val url = item.optString("url").takeIf { it.isNotBlank() } ?: continue
            val mimeType = item.optString("mimeType")
            if (mimeType.startsWith("audio/", ignoreCase = true)) {
                val bitrate = item.optInt("bitrate", item.optInt("averageBitrate", 0))
                out.add(bitrate to url)
            }
        }
    }

    private data class ClientProfile(
        val clientName: String,
        val clientVersion: String,
        val userAgent: String,
        val extraClientFields: Map<String, Any>
    )
}
