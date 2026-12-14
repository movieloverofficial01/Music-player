package com.example.tuneflow.data

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request
import org.schabi.newpipe.extractor.downloader.Response
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

class StreamResolver {

    companion object {
        private const val TAG = "TuneFlow"
        private const val UA =
            "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
    }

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

    init {
        if (NewPipe.getDownloader() == null) {
            NewPipe.init(OkHttpNewPipeDownloader(httpClient))
        }
    }

    suspend fun resolveAudioStreamUrl(videoId: String): String? = withContext(Dispatchers.IO) {
        if (videoId.isBlank()) {
            Log.w(TAG, "resolveAudioStreamUrl: blank videoId")
            return@withContext null
        }

        urlCache[videoId]?.let {
            Log.d(TAG, "Cache hit for $videoId")
            return@withContext it
        }

        try {
            val watchUrl = "https://www.youtube.com/watch?v=$videoId"
            Log.d(TAG, "Resolving: $watchUrl")

            val extractor = ServiceList.YouTube.getStreamExtractor(watchUrl)
            extractor.fetchPage()

            val audioList = extractor.audioStreams
            Log.d(TAG, "audioStreams count = ${audioList?.size ?: 0} for $videoId")

            var bestUrl = audioList
                ?.maxByOrNull { it.averageBitrate } // AudioStreams এর জন্য averageBitrate
                ?.content
                ?.takeIf { it.isNotBlank() }

            if (bestUrl.isNullOrBlank()) {
                val videoList = extractor.videoStreams
                Log.d(TAG, "Fallback to videoStreams, count = ${videoList?.size ?: 0}")
                bestUrl = videoList
                    ?.maxByOrNull { it.bitrate } // VideoStreams এর জন্য শুধু bitrate হবে
                    ?.content
                    ?.takeIf { it.isNotBlank() }
            }

            if (bestUrl.isNullOrBlank()) {
                Log.e(TAG, "No stream URL found for $videoId")
                return@withContext null
            }

            Log.d(TAG, "Resolved $videoId -> ${bestUrl.take(80)}...")
            urlCache[videoId] = bestUrl
            bestUrl

        } catch (e: ReCaptchaException) {
            Log.e(TAG, "ReCaptcha on $videoId — YouTube bot detection", e)
            null
        } catch (e: Exception) {
            Log.e(TAG, "Resolve failed for $videoId: ${e.javaClass.simpleName}: ${e.message}", e)
            null
        }
    }

    fun clearCache() {
        urlCache.clear()
    }

    private class OkHttpNewPipeDownloader(
        private val client: OkHttpClient
    ) : Downloader() {

        @Throws(IOException::class, ReCaptchaException::class)
        override fun execute(request: Request): Response {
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
                return Response(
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
