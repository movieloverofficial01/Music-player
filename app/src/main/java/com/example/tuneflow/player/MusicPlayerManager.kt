package com.example.tuneflow.player

import android.content.ComponentName
import android.content.Context
import android.util.Log
import androidx.annotation.OptIn
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors

object MusicPlayerManager {

    private const val TAG = "TuneFlow"
    private const val UA =
        "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 " +
        "(KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

    private var exoPlayer: ExoPlayer? = null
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
    var onPlaybackError: ((String) -> Unit)? = null

    @OptIn(UnstableApi::class)
    fun getOrCreatePlayer(context: Context): ExoPlayer {
        exoPlayer?.let { return it }

        val appContext = context.applicationContext

        val upstreamFactory = DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(true)
            .setUserAgent(UA)
            .setConnectTimeoutMs(15_000)
            .setReadTimeoutMs(20_000)

        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                2_000,   // minBufferMs
                20_000,  // maxBufferMs
                1_000,   // bufferForPlaybackMs
                2_000    // bufferForPlaybackAfterRebufferMs
            )
            .build()

        val player = ExoPlayer.Builder(appContext)
            .setMediaSourceFactory(DefaultMediaSourceFactory(upstreamFactory))
            .setLoadControl(loadControl)
            .setHandleAudioBecomingNoisy(true)
            .build()

        player.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
                Log.d(TAG, "onIsPlayingChanged: $playing")
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                isBuffering = playbackState == Player.STATE_BUFFERING
                when (playbackState) {
                    Player.STATE_READY -> {
                        durationMs = player.duration.coerceAtLeast(0L)
                        Log.d(TAG, "STATE_READY, duration = $durationMs")
                    }
                    Player.STATE_ENDED -> {
                        Log.d(TAG, "STATE_ENDED")
                        if (repeatModeState == 2) {
                            player.seekTo(0L)
                            player.play()
                        } else {
                            onTrackEnded?.invoke()
                        }
                    }
                    Player.STATE_BUFFERING -> Log.d(TAG, "STATE_BUFFERING")
                    Player.STATE_IDLE -> Log.d(TAG, "STATE_IDLE")
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                Log.e(
                    TAG,
                    "onPlayerError: code=${error.errorCode}, name=${error.errorCodeName}, msg=${error.message}",
                    error
                )
                isBuffering = false
                isPlaying = false
                onPlaybackError?.invoke("${error.errorCodeName}: ${error.message ?: "unknown"}")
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
                runCatching { mediaController = future.get() }
                    .onFailure { Log.e(TAG, "MediaController init failed", it) }
            },
            MoreExecutors.directExecutor()
        )
    }

    fun playUrl(context: Context, url: String) {
        val appContext = context.applicationContext
        val player = getOrCreatePlayer(appContext)
        initialize(appContext)

        Log.d(TAG, "playUrl: ${url.take(100)}...")
        currentPositionMs = 0L
        durationMs = 0L

        try {
            player.setMediaItem(MediaItem.fromUri(url))
            player.prepare()
            player.play()
        } catch (e: Exception) {
            Log.e(TAG, "playUrl failed", e)
            onPlaybackError?.invoke("prepare: ${e.message}")
        }
    }

    fun togglePlayPause() {
        val player = exoPlayer ?: return
        if (player.isPlaying) player.pause() else player.play()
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
        if (dur > 0L) durationMs = dur
    }

    fun toggleShuffle() {
        shuffleEnabled = !shuffleEnabled
    }

    fun cycleRepeatMode() {
        repeatModeState = (repeatModeState + 1) % 3
    }

    fun stopAndRelease() {
        runCatching {
            mediaController?.release()
            exoPlayer?.release()
        }
        mediaController = null
        exoPlayer = null
        controllerFuture = null
    }
}
