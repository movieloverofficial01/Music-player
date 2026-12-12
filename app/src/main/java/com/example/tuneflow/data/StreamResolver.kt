package com.example.tuneflow.data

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

class StreamResolver(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()
) {
    private val urlCache = ConcurrentHashMap<String, String>()

    init {
        if (NewPipe.getDownloader() == null) {
            NewPipe.init(OkHttpNewPipeDownloader(httpClient))
        }
    }

    suspend fun resolveAudioStreamUrl(videoId: String): String? = withContext(Dispatchers.IO) {
        if (videoId.isBlank()) return@withContext null
        urlCache[videoId]?.let { return@withContext it }

        runCatching {
            val watchUrl = "https://www.youtube.com/watch?v=$videoId"
            val extractor = ServiceList.YouTube.getStreamExtractor(watchUrl)
            extractor.fetchPage()

            val bestAudioUrl = extractor.audioStreams
                ?.maxByOrNull { it.averageBitrate }
                ?.content
                ?.takeIf { it.isNotBlank() }

            if (!bestAudioUrl.isNullOrBlank()) {
                urlCache[videoId] = bestAudioUrl
            }
            bestAudioUrl
        }.getOrNull()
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
            } else if (method.equals("POST", ignoreCase = true) || method.equals("PUT", ignoreCase = true)) {
                ByteArray(0).toRequestBody(null, 0, 0)
            } else {
                null
            }

            val reqBuilder = okhttp3.Request.Builder()
                .url(url)
                .method(method, body)

            request.headers().forEach { (name, values) ->
                reqBuilder.removeHeader(name)
                values.forEach { value ->
                    reqBuilder.addHeader(name, value)
                }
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
