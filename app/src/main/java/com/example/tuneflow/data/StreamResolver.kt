package com.example.tuneflow.data

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request as NPRequest
import org.schabi.newpipe.extractor.downloader.Response as NPResponse
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import java.io.IOException
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

class StreamResolver {

    companion object {
        private const val TAG = "TuneFlow"
        private const val UA =
            "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 " +
                "(KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
    }

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .addInterceptor { chain ->
            val req = chain.request().newBuilder()
                .header("User-Agent", UA)
                .header("Accept-Language", "en-US,en;q=0.9")
                .build()
            chain.proceed(req)
        }
        .build()

    private val urlCache = ConcurrentHashMap<String, String>()

    private data class ClientSpec(
        val name: String,
        val id: String,
        val version: String,
        val userAgent: String,
        val extraContext: Map<String, Any> = emptyMap()
    )

    private val clients = listOf(
        ClientSpec(
            name = "IOS",
            id = "5",
            version = "19.45.4",
            userAgent = "com.google.ios.youtube/19.45.4 (iPhone16,2; U; CPU iOS 17_7_0 like Mac OS X;)",
            extraContext = mapOf(
                "deviceMake" to "Apple",
                "deviceModel" to "iPhone16,2",
                "osName" to "iPhone",
                "osVersion" to "17.7.0.21H16"
            )
        ),
        ClientSpec(
            name = "ANDROID_VR",
            id = "28",
            version = "1.62.27",
            userAgent = "com.google.android.apps.youtube.vr.oculus/1.62.27 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip",
            extraContext = mapOf(
                "deviceMake" to "Oculus",
                "deviceModel" to "Quest 3",
                "osName" to "Android",
                "osVersion" to "12L"
            )
        ),
        ClientSpec(
            name = "ANDROID",
            id = "3",
            version = "19.44.38",
            userAgent = "com.google.android.youtube/19.44.38 (Linux; U; Android 14; en_US) gzip",
            extraContext = mapOf(
                "androidSdkVersion" to 34,
                "osName" to "Android",
                "osVersion" to "14"
            )
        ),
        ClientSpec(
            name = "TVHTML5_SIMPLY_EMBEDDED_PLAYER",
            id = "85",
            version = "2.0",
            userAgent = "Mozilla/5.0 (SMART-TV; Linux; Tizen 7.0) AppleWebKit/537.36 (KHTML, like Gecko) SamsungBrowser/5.2 Chrome/106.0.0.0 TV Safari/537.36"
        )
    )

    init {
        if (NewPipe.getDownloader() == null) {
            NewPipe.init(OkHttpNewPipeDownloader(httpClient))
        }
    }

    suspend fun resolveAudioStreamUrl(videoId: String): String? = withContext(Dispatchers.IO) {
        if (videoId.isBlank()) return@withContext null

        urlCache[videoId]?.let { return@withContext it }

        // 1) Try InnerTube multi-client
        for (client in clients) {
            val url = runCatching { fetchFromInnerTube(videoId, client) }.getOrNull()
            if (!url.isNullOrBlank()) {
                Log.d(TAG, "Resolved $videoId via InnerTube ${client.name}")
                urlCache[videoId] = url
                return@withContext url
            }
        }

        // 2) Fallback NewPipe
        val npUrl = runCatching { fetchFromNewPipe(videoId) }.getOrNull()
        if (!npUrl.isNullOrBlank()) {
            Log.d(TAG, "Resolved $videoId via NewPipe")
            urlCache[videoId] = npUrl
            return@withContext npUrl
        }

        Log.e(TAG, "Could not resolve stream for $videoId")
        null
    }

    private fun fetchFromInnerTube(videoId: String, client: ClientSpec): String? {
        val clientObj = JSONObject().apply {
            put("clientName", client.name)
            put("clientVersion", client.version)
            put("hl", "en")
            put("gl", "US")
            put("utcOffsetMinutes", 0)
            client.extraContext.forEach { (k, v) -> put(k, v) }
        }

        val payload = JSONObject().apply {
            put("videoId", videoId)
            put("contentCheckOk", true)
            put("racyCheckOk", true)
            put("context", JSONObject().apply {
                put("client", clientObj)
            })
        }

        val request = Request.Builder()
            .url("https://www.youtube.com/youtubei/v1/player?prettyPrint=false")
            .header("User-Agent", client.userAgent)
            .header("X-YouTube-Client-Name", client.id)
            .header("X-YouTube-Client-Version", client.version)
            .header("Origin", "https://www.youtube.com")
            .header("Referer", "https://www.youtube.com/")
            .header("Content-Type", "application/json")
            .post(payload.toString().toRequestBody(jsonMediaType))
            .build()

        httpClient.newCall(request).execute().use { resp ->
            if (!resp.isSuccessful) return null
            val body = resp.body?.string() ?: return null
            val root = JSONObject(body)
            val status = root.optJSONObject("playabilityStatus")?.optString("status").orEmpty()
            if (status.isNotBlank() && status != "OK") return null

            val streamingData = root.optJSONObject("streamingData") ?: return null
            val formats = mutableListOf<JSONObject>()

            streamingData.optJSONArray("adaptiveFormats")?.let { arr ->
                for (i in 0 until arr.length()) {
                    arr.optJSONObject(i)?.let { formats.add(it) }
                }
            }
            streamingData.optJSONArray("formats")?.let { arr ->
                for (i in 0 until arr.length()) {
                    arr.optJSONObject(i)?.let { formats.add(it) }
                }
            }

            val audioFormats = formats.filter {
                val mime = it.optString("mimeType")
                mime.startsWith("audio/") || mime.contains("audio")
            }

            val sorted = audioFormats.sortedWith(
                compareByDescending<JSONObject> {
                    if (it.optString("mimeType").contains("mp4")) 1 else 0
                }.thenByDescending {
                    it.optLong("bitrate", 0L)
                }
            )

            for (f in sorted) {
                val url = extractUrlFromFormat(f)
                if (!url.isNullOrBlank()) return url
            }
        }
        return null
    }

    private fun extractUrlFromFormat(format: JSONObject): String? {
        val direct = format.optString("url")
        if (direct.isNotBlank() && direct.startsWith("http")) return direct

        val cipherStr = format.optString("signatureCipher")
            .ifBlank { format.optString("cipher") }
        if (cipherStr.isBlank()) return null

        return runCatching {
            val params = cipherStr.split("&").associate { pair ->
                val idx = pair.indexOf('=')
                if (idx > 0) {
                    URLDecoder.decode(pair.substring(0, idx), "UTF-8") to
                        URLDecoder.decode(pair.substring(idx + 1), "UTF-8")
                } else pair to ""
            }
            val baseUrl = params["url"] ?: return null
            val sig = params["s"]
            val sp = params["sp"] ?: "signature"
            if (sig.isNullOrBlank()) baseUrl
            else {
                val sep = if (baseUrl.contains("?")) "&" else "?"
                "$baseUrl$sep$sp=${URLEncoder.encode(sig, "UTF-8")}"
            }
        }.getOrNull()
    }

    private fun fetchFromNewPipe(videoId: String): String? {
        val watchUrl = "https://www.youtube.com/watch?v=$videoId"
        val extractor = ServiceList.YouTube.getStreamExtractor(watchUrl)
        extractor.fetchPage()

        val audioList = extractor.audioStreams
        audioList?.maxByOrNull { it.averageBitrate }?.content?.takeIf { it.isNotBlank() }?.let {
            return it
        }

        val videoList = extractor.videoStreams
        videoList?.maxByOrNull { it.bitrate }?.content?.takeIf { it.isNotBlank() }?.let {
            return it
        }
        return null
    }

    fun clearCache() {
        urlCache.clear()
    }

    private class OkHttpNewPipeDownloader(
        private val client: OkHttpClient
    ) : Downloader() {

        @Throws(IOException::class, ReCaptchaException::class)
        override fun execute(request: NPRequest): NPResponse {
            val method = request.httpMethod()
            val url = request.url()
            val dataToSend = request.dataToSend()

            val body = if (dataToSend != null) {
                dataToSend.toRequestBody(null, 0, dataToSend.size)
            } else if (method.equals("POST", true) || method.equals("PUT", true)) {
                ByteArray(0).toRequestBody(null, 0, 0)
            } else null

            val reqBuilder = okhttp3.Request.Builder()
                .url(url)
                .method(method, body)

            request.headers().forEach { (name, values) ->
                reqBuilder.removeHeader(name)
                values.forEach { value -> reqBuilder.addHeader(name, value) }
            }

            client.newCall(reqBuilder.build()).execute().use { resp ->
                if (resp.code == 429) {
                    throw ReCaptchaException("reCaptcha Challenge requested", url)
                }
                val responseBody = resp.body?.string()
                return NPResponse(
                    resp.code,
                    resp.message,
                    resp.headers.toMultimap(),
                    responseBody,
                    resp.request.url.toString()
                )
            }
        }
    }
}
