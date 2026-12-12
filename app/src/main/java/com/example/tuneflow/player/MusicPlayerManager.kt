package com.example.tuneflow.player

import android.content.ComponentName
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors

object MusicPlayerManager {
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

    fun initialize(context: Context) {
        if (controllerFuture != null) return
        val appContext = context.applicationContext
        val sessionToken = SessionToken(
            appContext,
            ComponentName(appContext, PlaybackService::class.java)
        )
        val future = MediaController.Builder(appContext, sessionToken).buildAsync()
        controllerFuture = future
        future.addListener(
            {
                runCatching {
                    val controller = future.get()
                    mediaController = controller
                    controller.addListener(object : Player.Listener {
                        override fun onIsPlayingChanged(playing: Boolean) {
                            isPlaying = playing
                        }

                        override fun onPlaybackStateChanged(playbackState: Int) {
                            isBuffering = playbackState == Player.STATE_BUFFERING
                            if (playbackState == Player.STATE_READY) {
                                durationMs = controller.duration.coerceAtLeast(0L)
                            } else if (playbackState == Player.STATE_ENDED) {
                                if (repeatModeState == 2) {
                                    controller.seekTo(0L)
                                    controller.play()
                                } else {
                                    onTrackEnded?.invoke()
                                }
                            }
                        }
                    })
                }
            },
            MoreExecutors.directExecutor()
        )
    }

    fun playUrl(context: Context, url: String) {
        initialize(context)
        currentPositionMs = 0L
        durationMs = 0L
        val controller = mediaController ?: return
        controller.setMediaItem(MediaItem.fromUri(url))
        controller.prepare()
        controller.play()
    }

    fun togglePlayPause() {
        val controller = mediaController ?: return
        if (controller.isPlaying) {
            controller.pause()
        } else {
            controller.play()
        }
    }

    fun seekTo(positionMs: Long) {
        val controller = mediaController ?: return
        val clamped = positionMs.coerceIn(0L, durationMs.coerceAtLeast(1L))
        currentPositionMs = clamped
        controller.seekTo(clamped)
    }

    fun syncProgress() {
        val controller = mediaController ?: return
        currentPositionMs = controller.currentPosition.coerceAtLeast(0L)
        val dur = controller.duration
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
