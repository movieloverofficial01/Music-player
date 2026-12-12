package com.example.tuneflow.data

import com.example.tuneflow.model.TrackItem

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
}
