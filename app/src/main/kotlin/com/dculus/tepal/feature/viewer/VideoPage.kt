package com.dculus.tepal.feature.viewer

import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.compose.PlayerSurface
import androidx.media3.ui.compose.SURFACE_TYPE_TEXTURE_VIEW
import androidx.media3.ui.compose.modifiers.resizeWithContentScale
import androidx.media3.ui.compose.state.rememberPresentationState
import com.dculus.tepal.R
import com.dculus.tepal.core.media.MediaItem
import com.dculus.tepal.core.ui.PillButton
import com.dculus.tepal.core.ui.PillButtonColors
import com.dculus.tepal.core.ui.SliderThumb
import com.dculus.tepal.core.ui.TepalColors
import com.dculus.tepal.core.ui.TepalRadii
import com.dculus.tepal.core.ui.TepalViewerColors
import com.dculus.tepal.core.ui.TepalViewerSizes

/** [playback] is only set on the settled page; the others show their picture. */
@OptIn(UnstableApi::class)
@Composable
fun VideoPage(
    item: MediaItem,
    playback: VideoPlayback?,
    controls: Boolean,
    description: String,
    onTap: () -> Unit,
) {
    val radius = if (controls) TepalRadii.LargePhoto else 0.dp
    if (playback?.failed == true) return UnreadableFile(stringResource(R.string.viewer_cannot_play), onTap)

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .clickable(remember { MutableInteractionSource() }, indication = null, onClick = onTap)
            .semantics { contentDescription = description },
    ) {
        var covered = true
        if (playback != null) {
            // A texture, not a surface view, so it takes rounded corners and moves with the back gesture.
            val presentation = rememberPresentationState(playback.player)
            PlayerSurface(
                playback.player,
                Modifier
                    .resizeWithContentScale(ContentScale.Fit, presentation.videoSizeDp)
                    .clip(RoundedCornerShape(radius)),
                SURFACE_TYPE_TEXTURE_VIEW,
            )
            covered = presentation.coverSurface
        }
        if (covered) Placeholder(item, radius)
        if (playback != null && controls) PlayButton(playback)
    }
}

@Composable
private fun PlayButton(playback: VideoPlayback) {
    IconButton(
        onClick = playback::togglePlay,
        colors = IconButtonDefaults.iconButtonColors(
            containerColor = TepalColors.Ink,
            contentColor = TepalColors.OnDark,
        ),
        modifier = Modifier.size(TepalViewerSizes.PlayButton),
        shape = CircleShape,
    ) {
        Icon(
            painterResource(if (playback.playing) R.drawable.ic_viewer_pause else R.drawable.ic_viewer_play),
            contentDescription = stringResource(if (playback.playing) R.string.viewer_pause else R.string.viewer_play),
            modifier = Modifier.size(TepalViewerSizes.PlayIcon),
        )
    }
}

/** Under the video as designed; in one line when there is little height, as in landscape. */
@Composable
fun VideoControls(playback: VideoPlayback, compact: Boolean, modifier: Modifier = Modifier) {
    val locale = LocalConfiguration.current.locales[0]
    val time = stringResource(
        R.string.viewer_time_of,
        formatDuration(playback.positionMillis.coerceAtMost(playback.durationMillis), locale),
        formatDuration(playback.durationMillis, locale),
    )
    val padded = modifier.fillMaxWidth().padding(horizontal = TepalViewerSizes.BottomBarMargin)
    if (compact) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(TepalViewerSizes.ButtonGap),
            modifier = padded,
        ) {
            Text(time, style = MaterialTheme.typography.labelLarge)
            SeekBar(playback, Modifier.weight(1f))
            SoundAndSpeed(playback)
        }
    } else {
        Column(padded) {
            SeekBar(playback, Modifier.fillMaxWidth())
            FlowRow(
                horizontalArrangement = Arrangement.SpaceBetween,
                itemVerticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(time, style = MaterialTheme.typography.labelLarge)
                SoundAndSpeed(playback)
            }
        }
    }
}

@kotlin.OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SeekBar(playback: VideoPlayback, modifier: Modifier) {
    val duration = playback.durationMillis.coerceAtLeast(1)
    val fraction = (playback.positionMillis.toFloat() / duration).coerceIn(0f, 1f)
    val label = stringResource(R.string.viewer_position)
    val state = remember { SliderState(value = fraction) }
    SideEffect { state.value = fraction }
    Slider(
        state = state,
        onValueChange = { playback.seekTo((it * duration).toLong()) },
        thumb = {
            SliderThumb(TepalViewerSizes.SeekThumb, TepalColors.HeroGreen)
        },
        track = {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(TepalViewerSizes.SeekTrack)
                    .background(TepalViewerColors.SliderTrack, CircleShape),
            ) {
                Box(
                    Modifier
                        .fillMaxWidth(it.value)
                        .fillMaxHeight()
                        .background(TepalColors.HeroGreen, CircleShape),
                )
            }
        },
        modifier = modifier.semantics { contentDescription = label },
    )
}

@Composable
private fun SoundAndSpeed(playback: VideoPlayback) {
    Row(horizontalArrangement = Arrangement.spacedBy(TepalViewerSizes.PillIconGap)) {
        PillButton(
            text = stringResource(if (playback.muted) R.string.viewer_muted else R.string.viewer_sound),
            icon = if (playback.muted) R.drawable.ic_viewer_muted else R.drawable.ic_viewer_sound,
            onClick = playback::toggleSound,
            colors = PillButtonColors.of(TepalColors.OnDark),
            border = outline(),
            minHeight = TepalViewerSizes.SmallPillHeight,
            textSize = TepalViewerSizes.SmallPillTextSize,
        )
        val speed = if (playback.speed < 1f) "0.5" else playback.speed.toInt().toString()
        val speedLabel = stringResource(R.string.viewer_speed_description, speed)
        PillButton(
            text = stringResource(R.string.viewer_speed, speed),
            onClick = playback::nextSpeed,
            colors = PillButtonColors.of(TepalColors.OnDark),
            border = outline(),
            minHeight = TepalViewerSizes.SmallPillHeight,
            textSize = TepalViewerSizes.SmallPillTextSize,
            modifier = Modifier.semantics { contentDescription = speedLabel },
        )
    }
}
