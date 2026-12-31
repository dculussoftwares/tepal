package com.dculus.tepal.feature.video

import androidx.annotation.OptIn
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.MediaItem as PlayerItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.compose.PlayerSurface
import androidx.media3.ui.compose.SURFACE_TYPE_TEXTURE_VIEW
import androidx.media3.ui.compose.modifiers.resizeWithContentScale
import androidx.media3.ui.compose.state.rememberPresentationState
import com.dculus.tepal.R
import com.dculus.tepal.core.media.MediaItem
import com.dculus.tepal.core.ui.LoadingPage
import com.dculus.tepal.core.ui.SubPageHeader
import com.dculus.tepal.core.ui.TepalSizes
import com.dculus.tepal.core.ui.TepalVideoSizes
import com.dculus.tepal.core.ui.TepalViewerSizes
import kotlinx.coroutines.delay

private const val WATCH_EVERY_MILLIS = 50L

/** The player, the strip of frames with its two handles, and Save copy. */
@Composable
internal fun TrimScreen(model: VideoViewModel, onClose: () -> Unit) {
    val state by model.state.collectAsStateWithLifecycle()
    LaunchedEffect(model) { model.loadFrames() }

    VideoPageFrame(stringResource(R.string.video_trim_title), onClose) {
        val item = state.item
        val info = state.info
        if (state.problem != null) {
            Announced(stringResource(state.problem!!.message), isError = true)
        } else if (item == null || info == null) {
            LoadingPage(text = stringResource(R.string.loading))
        } else {
            Player(item, state.range, playable = state.progress == null)
            TrimBar(
                frames = state.frames,
                duration = info.durationMillis,
                range = state.range,
                enabled = state.progress == null,
                onStart = model::setStart,
                onEnd = model::setEnd,
            )
            Times(state.range)
            state.error?.let { Announced(stringResource(it.message), isError = true) }
            val progress = state.progress
            when {
                progress != null -> Working(progress, model::cancel)
                state.saved != null -> {
                    Announced(stringResource(R.string.video_trim_saved))
                    if (state.saved?.lostHdr == true) Announced(stringResource(R.string.video_trim_lost_hdr))
                    LocationNote(state.keepsLocation)
                    MainButton(stringResource(R.string.video_done), onClose)
                }
                else -> {
                    Text(
                        stringResource(
                            if (info.durationMillis <= MIN_TRIM_MILLIS) R.string.video_too_short else R.string.video_trim_hint,
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    LocationNote(state.keepsLocation)
                    MainButton(
                        stringResource(R.string.video_save_copy),
                        model::trim,
                        enabled = state.range.canSave(info.durationMillis),
                    )
                }
            }
        }
    }
}

/** A page under a header that scrolls when large text or a turned phone leave too little height. */
@Composable
internal fun VideoPageFrame(title: String, onClose: () -> Unit, content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            SubPageHeader(title, onClose)
            Column(
                verticalArrangement = Arrangement.spacedBy(TepalSizes.Space12),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = TepalSizes.ScreenPadding)
                    .padding(bottom = TepalSizes.Space24),
            ) { content() }
        }
    }
}

@Composable
internal fun LocationNote(keeps: Boolean) {
    if (keeps) return
    Text(
        stringResource(R.string.video_no_location),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun Times(range: TrimRange) {
    FlowRow(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.video_start_at, clock(range.startMillis)), style = MaterialTheme.typography.labelLarge)
        Text(stringResource(R.string.video_length, clock(range.lengthMillis)), style = MaterialTheme.typography.labelLarge)
        Text(stringResource(R.string.video_end_at, clock(range.endMillis)), style = MaterialTheme.typography.labelLarge)
    }
}

/** Plays only the kept part. Moving a handle shows the frame it is on. */
@OptIn(UnstableApi::class)
@Composable
private fun Player(item: MediaItem, range: TrimRange, playable: Boolean) {
    val context = LocalContext.current.applicationContext
    var player by remember { mutableStateOf<ExoPlayer?>(null) }
    var playing by remember { mutableStateOf(false) }
    val kept by rememberUpdatedState(range)

    LifecycleStartEffect(item.uri) {
        val created = ExoPlayer.Builder(context).setHandleAudioBecomingNoisy(true).build()
        created.addListener(object : Player.Listener {
            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                playing = playWhenReady
            }
        })
        created.setMediaItem(PlayerItem.fromUri(item.uri), kept.startMillis)
        created.prepare()
        player = created
        onStopOrDispose {
            created.release()
            player = null
            playing = false
        }
    }

    // The handle that moved last decides which frame is shown.
    var shown by remember { mutableStateOf(range) }
    LaunchedEffect(player, range) {
        val current = player ?: return@LaunchedEffect
        if (range == shown) return@LaunchedEffect
        current.pause()
        current.seekTo(if (range.startMillis != shown.startMillis) range.startMillis else range.endMillis)
        shown = range
    }
    LaunchedEffect(player, playing) {
        val current = player ?: return@LaunchedEffect
        while (playing) {
            if (current.currentPosition >= kept.endMillis || current.playbackState == Player.STATE_ENDED) {
                current.pause()
                current.seekTo(kept.startMillis)
            }
            delay(WATCH_EVERY_MILLIS)
        }
    }
    LaunchedEffect(playable) { if (!playable) player?.pause() }

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.fillMaxWidth().height(TepalVideoSizes.PlayerMinHeight * 1.5f),
    ) {
        val current = player ?: return@Box
        val presentation = rememberPresentationState(current)
        PlayerSurface(
            current,
            Modifier.resizeWithContentScale(ContentScale.Fit, presentation.videoSizeDp),
            SURFACE_TYPE_TEXTURE_VIEW,
        )
        IconButton(
            onClick = {
                if (playing) {
                    current.pause()
                } else {
                    val at = current.currentPosition
                    if (at < kept.startMillis || at >= kept.endMillis - WATCH_EVERY_MILLIS) current.seekTo(kept.startMillis)
                    current.play()
                }
            },
            enabled = playable,
            colors = IconButtonDefaults.iconButtonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ),
            shape = CircleShape,
            modifier = Modifier.size(TepalViewerSizes.PlayButton),
        ) {
            Icon(
                painterResource(if (playing) R.drawable.ic_viewer_pause else R.drawable.ic_viewer_play),
                contentDescription = stringResource(if (playing) R.string.video_pause else R.string.video_play),
                modifier = Modifier.size(TepalViewerSizes.PlayIcon),
            )
        }
    }
}
