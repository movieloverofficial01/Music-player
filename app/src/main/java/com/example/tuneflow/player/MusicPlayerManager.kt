package com.example.tuneflow.player

import android.content.Context
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import java.io.File

object MusicPlayerManager {
    @Volatile
    private var player: ExoPlayer? = null

    @Volatile
    private var simpleCache: SimpleCache? = null

    fun getOrCreatePlayer(context: Context): ExoPlayer {
        return player ?: synchronized(this) {
            player ?: buildPlayer(context.applicationContext).also { player = it }
        }
    }

    private fun buildPlayer(context: Context): ExoPlayer {
        val cacheDir = File(context.cacheDir, "media_audio_cache")
        val cache = simpleCache ?: SimpleCache(
            cacheDir,
            LeastRecentlyUsedCacheEvictor(80L * 1024L * 1024L),
            StandaloneDatabaseProvider(context)
        ).also { simpleCache = it }

        val httpDataSourceFactory = DefaultHttpDataSource.Factory()
            .setConnectTimeoutMs(8_000)
            .setReadTimeoutMs(12_000)
            .setAllowCrossProtocolRedirects(true)

        val cacheDataSourceFactory = CacheDataSource.Factory()
            .setCache(cache)
            .setUpstreamDataSourceFactory(httpDataSourceFactory)
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)

        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                2_500,
                15_000,
                800,
                1_500
            )
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()

        return ExoPlayer.Builder(context)
            .setMediaSourceFactory(DefaultMediaSourceFactory(cacheDataSourceFactory))
            .setLoadControl(loadControl)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .build(),
                true
            )
            .build()
    }

    fun playUrl(context: Context, url: String) {
        val exo = getOrCreatePlayer(context)
        exo.setMediaItem(MediaItem.fromUri(url))
        exo.prepare()
        exo.playWhenReady = true
    }

    fun togglePlayPause(context: Context) {
        val exo = getOrCreatePlayer(context)
        if (exo.isPlaying) exo.pause() else exo.play()
    }

    fun release() {
        player?.release()
        player = null
    }
}
