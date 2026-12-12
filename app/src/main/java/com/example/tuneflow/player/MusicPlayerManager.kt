package com.example.tuneflow.player

import android.content.ComponentName
import android.content.Context
import androidx.annotation.OptIn
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors
import java.io.File

object MusicPlayerManager {
    private var exoPlayer: ExoPlayer? = null
    private var simpleCache: SimpleCache? = null
    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var mediaController: MediaController? = null

    var isPlaying by mutableStateOf(false)
        private set

    var isBuffering by mutableStateOf(false)
        private set

    var currentPositionMs by mutableLongStateOf(0L)
        private set

    var durationMs by mutableLongStateOf(0L)
        private set

    var shuffleEnabled by mutableStateOf(false)
        private set

    // 0 = OFF, 1 = REPEAT_ALL, 2 = REPEAT_ONE
    var repeatModeState by mutableIntStateOf(0)
        private set

    var onTrackEnded: (() -> Unit)? = null

    @OptIn(UnstableApi::class)
    fun getOrCreatePlayer(context: Context): ExoPlayer {
        exoPlayer?.let { return it }

        val appContext = context.applicationContext
        val cacheDir = File(appContext.cacheDir, "tuneflow_audio_cache")
        val cache = simpleCache ?: SimpleCache(
            cacheDir,
            LeastRecentlyUsedCacheEvictor(80L * 1024L * 1024L),
            StandaloneDatabaseProvider(appContext)
        ).also { simpleCache = it }

        val upstreamFactory = DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(true)
            .setUserAgent("Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/131.0.0.0 Mobile Safari/537.36")

        val cacheDataSourceFactory = CacheDataSource.Factory()
            .setCache(cache)
            .setUpstreamDataSourceFactory(upstreamFactory)
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)

        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                1500,
                15000,
                800,
                1500
            )
            .build()

        val player = ExoPlayer.Builder(appContext)
            .setMediaSourceFactory(DefaultMediaSourceFactory(cacheDataSourceFactory))
            .setLoadControl(loadControl)
            .build()

        player.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                isBuffering = playbackState == Player.STATE_BUFFERING
                if (playbackState == Player.STATE_READY) {
                    durationMs = player.duration.coerceAtLeast(0L)
                } else if (playbackState == Player.STATE_ENDED) {
                    if (repeatModeState == 2) {
                        player.seekTo(0L)
                        player.play()
                    } else {
                        onTrackEnded?.invoke()
                    }
                }
            }
        })

        exoPlayer = player
        return player
    }

    fun initialize(context: Context) {
        val appContext = context.applicationContext
        getOrCreatePlayer(appContext)

        if (controllerFuture != null) return
        val sessionToken = SessionToken(
            appContext,
            ComponentName(appContext, PlaybackService::class.java)
        )
        val future = MediaController.Builder(appContext, sessionToken).buildAsync()
        controllerFuture = future
        future.addListener(
            {
                runCatching {
                    mediaController = future.get()
                }
            },
            MoreExecutors.directExecutor()
        )
    }

    fun playUrl(context: Context, url: String) {
        val appContext = context.applicationContext
        val player = getOrCreatePlayer(appContext)
        initialize(appContext)

        currentPositionMs = 0L
        durationMs = 0L
        player.setMediaItem(MediaItem.fromUri(url))
        player.prepare()
        player.play()
    }

    fun togglePlayPause() {
        val player = exoPlayer ?: return
        if (player.isPlaying) {
            player.pause()
        } else {
            player.play()
        }
    }

    fun seekTo(positionMs: Long) {
        val player = exoPlayer ?: return
        val maxDur = player.duration.takeIf { it > 0L } ?: durationMs.coerceAtLeast(1L)
        val clamped = positionMs.coerceIn(0L, maxDur)
        currentPositionMs = clamped
        player.seekTo(clamped)
    }

    fun syncProgress() {
        val player = exoPlayer ?: return
        currentPositionMs = player.currentPosition.coerceAtLeast(0L)
        val dur = player.duration
        if (dur > 0L) {
            durationMs = dur
        }
    }

    fun toggleShuffle() {
        shuffleEnabled = !shuffleEnabled
    }

    fun cycleRepeatMode() {
        repeatModeState = (repeatModeState + 1) % 3
    }
}
