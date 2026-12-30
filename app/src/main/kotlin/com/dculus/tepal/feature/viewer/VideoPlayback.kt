package com.dculus.tepal.feature.viewer

import androidx.activity.compose.LocalActivity
import androidx.annotation.OptIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem as PlayerItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import com.dculus.tepal.core.media.MediaItem
import kotlinx.coroutines.delay

private const val POSITION_EVERY_MILLIS = 200L

/** The one player, and what the controls need to know about it. */
@OptIn(UnstableApi::class)
@Stable
class VideoPlayback(
    val id: Long,
    val player: ExoPlayer,
    private val model: ViewerViewModel,
    durationMillis: Long,
) : Player.Listener {
    /** True from tapping play until pausing or reaching the end, also while still loading. */
    var playing by mutableStateOf(player.playWhenReady)
        private set
    var positionMillis by mutableLongStateOf(player.currentPosition)
        private set
    var durationMillis by mutableLongStateOf(durationMillis)
        private set
    var failed by mutableStateOf(false)
        private set
    var muted by mutableStateOf(model.muted)
        private set
    var speed by mutableFloatStateOf(model.speed)
        private set

    /** The time of the frame last put on screen, so that exactly that one can be saved. */
    @Volatile
    private var frameMicros: Long? = null

    init {
        player.setVideoFrameMetadataListener { micros, _, _, _ -> frameMicros = micros }
        player.volume = if (muted) 0f else 1f
        player.setPlaybackSpeed(speed)
    }

    fun togglePlay() {
        if (playing) {
            player.pause()
        } else {
            if (player.playbackState == Player.STATE_ENDED) player.seekTo(0)
            player.play()
        }
    }

    /** Pauses, and says when the frame left on screen is. */
    fun pauseOnFrame(): Long {
        player.pause()
        return frameMicros ?: (player.currentPosition * 1_000)
    }

    fun seekTo(millis: Long) {
        // Until the new frame is drawn, the position is the better guess.
        frameMicros = null
        player.seekTo(millis)
        positionMillis = millis
    }

    fun toggleSound() {
        muted = !muted
        model.muted = muted
        player.volume = if (muted) 0f else 1f
    }

    fun nextSpeed() {
        speed = when (speed) {
            1f -> 2f
            2f -> 0.5f
            else -> 1f
        }
        model.speed = speed
        player.setPlaybackSpeed(speed)
    }

    fun readPosition() {
        positionMillis = player.currentPosition
    }

    override fun onEvents(player: Player, events: Player.Events) {
        if (events.contains(Player.EVENT_PLAY_WHEN_READY_CHANGED) || events.contains(Player.EVENT_PLAYBACK_STATE_CHANGED)) {
            playing = player.playWhenReady && player.playbackState != Player.STATE_ENDED
            // So the play button starts from the beginning rather than stopping at once.
            if (player.playbackState == Player.STATE_ENDED) player.pause()
        }
        if (player.duration != C.TIME_UNSET && player.duration > 0) durationMillis = player.duration
        positionMillis = player.currentPosition
    }

    override fun onPlayerError(error: PlaybackException) {
        failed = true
        playing = false
    }

    // A video whose picture the phone can't decode would otherwise play as sound on a black screen.
    override fun onTracksChanged(tracks: Tracks) {
        if (tracks.containsType(C.TRACK_TYPE_VIDEO) && !tracks.isTypeSupported(C.TRACK_TYPE_VIDEO)) {
            failed = true
            player.stop()
        }
    }
}

/**
 * A player for [item] while it is the settled page and the app is in front. It is released otherwise, so there is
 * never more than one and none runs in the background.
 */
@Composable
fun rememberVideoPlayback(item: MediaItem?, model: ViewerViewModel): VideoPlayback? {
    val context = LocalContext.current.applicationContext
    val activity = LocalActivity.current
    var playback by remember { mutableStateOf<VideoPlayback?>(null) }
    val video = item?.takeIf { it.isVideo }

    LifecycleStartEffect(video?.id, video?.modifiedAtSeconds) {
        val created = video?.let {
            val player = ExoPlayer.Builder(context)
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(C.USAGE_MEDIA)
                        .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                        .build(),
                    true,
                )
                .setHandleAudioBecomingNoisy(true)
                // The screen is kept on by the view while playing, so no wake lock and no permission for one.
                .setWakeMode(C.WAKE_MODE_NONE)
                .build()
            val memory = model.videoMemory.takeIf { memory -> memory.id == it.id } ?: VideoMemory()
            player.setMediaItem(PlayerItem.fromUri(it.uri), memory.positionMillis)
            player.playWhenReady = memory.playing
            VideoPlayback(it.id, player, model, it.durationMillis).also { created ->
                player.addListener(created)
                player.prepare()
            }
        }
        playback = created
        onStopOrDispose {
            if (created != null) {
                model.videoMemory = VideoMemory(
                    id = created.id,
                    positionMillis = created.player.currentPosition,
                    // Turning the phone keeps it playing; leaving the app or the page does not.
                    playing = created.playing && activity?.isChangingConfigurations == true,
                )
                created.player.release()
                playback = null
            }
        }
    }

    val current = playback
    val view = LocalView.current
    LaunchedEffect(current, current?.playing) {
        view.keepScreenOn = current?.playing == true
        while (current?.playing == true) {
            current.readPosition()
            delay(POSITION_EVERY_MILLIS)
        }
    }
    return current?.takeIf { it.id == video?.id }
}
