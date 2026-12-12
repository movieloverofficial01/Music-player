package com.example.tuneflow.data

import java.util.concurrent.ConcurrentHashMap

class StreamResolver {
    private val urlCache = ConcurrentHashMap<String, String>()

    suspend fun resolveAudioStreamUrl(videoId: String): String? {
        urlCache[videoId]?.let { return it }

        val resolvedUrl: String? = null

        if (!resolvedUrl.isNullOrBlank()) {
            urlCache[videoId] = resolvedUrl
        }
        return resolvedUrl
    }
}
