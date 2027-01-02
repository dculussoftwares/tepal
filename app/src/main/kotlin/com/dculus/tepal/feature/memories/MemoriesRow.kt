package com.dculus.tepal.feature.memories

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dculus.tepal.R
import com.dculus.tepal.core.media.MediaItem
import com.dculus.tepal.core.memories.Memories
import com.dculus.tepal.core.ui.MediaThumbnail
import com.dculus.tepal.core.ui.TepalColors
import com.dculus.tepal.core.ui.TepalMemorySizes
import com.dculus.tepal.core.ui.TepalSizes

@Composable
private fun memoriesNow(viewModel: MemoriesCardViewModel): Memories? {
    val memories by viewModel.memories.collectAsStateWithLifecycle()
    LifecycleResumeEffect(viewModel) {
        viewModel.onReturn()
        onPauseOrDispose {}
    }
    return memories?.takeIf { it.list.isNotEmpty() }
}

/**
 * The row at the top of Photos, or null when there is nothing to show: never an empty row. The caller turns it off
 * while photos are being selected.
 */
@Composable
fun rememberMemoriesRow(
    onOpen: (yearsAgo: Int) -> Unit,
    viewModel: MemoriesCardViewModel = hiltViewModel(),
): (@Composable (enabled: Boolean) -> Unit)? {
    val memories = memoriesNow(viewModel) ?: return null
    return { enabled -> MemoriesRow(memories, onOpen, enabled = enabled) }
}

/** The card under "Look back" on Tools, or null when there is nothing to show. */
@Composable
fun rememberOnThisDayCard(
    onOpen: (yearsAgo: Int) -> Unit,
    viewModel: MemoriesCardViewModel = hiltViewModel(),
): (@Composable () -> Unit)? {
    val memories = memoriesNow(viewModel) ?: return null
    return { OnThisDayCard(memories, onOpen) }
}

@Composable
internal fun MemoriesRow(
    memories: Memories,
    onOpen: (Int) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val resources = LocalResources.current
    val locale = LocalConfiguration.current.locales[0]
    val title = stringResource(titleOf(memories.week))
    // The cards grow with the text, so that the words still fit.
    val scale = LocalDensity.current.fontScale.coerceIn(1f, TepalMemorySizes.MOST_CARD_SCALE)
    Column(modifier.fillMaxWidth().padding(top = TepalSizes.Space8, bottom = TepalSizes.Space4)) {
        // Today's row needs no words. Other days must say what they are.
        if (memories.week) {
            Text(
                title,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier
                    .padding(start = TepalSizes.PhotoGridHeaderInset, bottom = TepalSizes.Space8)
                    .semantics { heading() },
            )
        }
        LazyRow(
            contentPadding = PaddingValues(horizontal = TepalSizes.PhotoGridHeaderInset),
            horizontalArrangement = Arrangement.spacedBy(TepalSizes.Space8),
        ) {
            items(memories.list, key = { it.yearsAgo }) { memory ->
                val years = resources.yearsAgo(memory.yearsAgo)
                val under = memory.placeOrDate(locale)
                PictureCard(
                    item = memory.cover,
                    first = years,
                    second = under,
                    description = "$title, $years, $under",
                    radius = TepalMemorySizes.CardRadius,
                    onClick = { onOpen(memory.yearsAgo) },
                    enabled = enabled,
                    modifier = Modifier
                        .width(TepalMemorySizes.CardWidth * scale)
                        .heightIn(min = TepalMemorySizes.CardHeight * scale),
                )
            }
        }
    }
}

@Composable
internal fun OnThisDayCard(memories: Memories, onOpen: (Int) -> Unit, modifier: Modifier = Modifier) {
    val resources = LocalResources.current
    val memory = memories.list.first()
    val title = stringResource(titleOf(memories.week))
    val years = resources.yearsAgo(memory.yearsAgo)
    val under = memory.place?.let { "$years, $it" } ?: years
    PictureCard(
        item = memory.cover,
        first = title,
        second = under,
        description = "$title, $under",
        radius = TepalMemorySizes.ToolCardRadius,
        onClick = { onOpen(memory.yearsAgo) },
        modifier = modifier.fillMaxWidth().heightIn(min = TepalMemorySizes.ToolCardHeight),
    )
}

@Composable
private fun PictureCard(
    item: MediaItem,
    first: String,
    second: String,
    description: String,
    radius: Dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Box(
        contentAlignment = Alignment.BottomStart,
        modifier = modifier
            .alpha(if (enabled) 1f else TepalMemorySizes.OFF_ALPHA)
            .clip(RoundedCornerShape(radius))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = description },
    ) {
        MediaThumbnail(item, Modifier.matchParentSize())
        Column(
            Modifier
                .fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color.Transparent, TepalMemorySizes.Shade)))
                .padding(horizontal = TepalSizes.Space12)
                .padding(top = TepalMemorySizes.ShadeTop, bottom = TepalSizes.Space10),
        ) {
            Text(
                first,
                style = MaterialTheme.typography.titleSmall,
                color = TepalColors.OnDark,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                second,
                style = MaterialTheme.typography.bodySmall,
                color = TepalColors.OnDark,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
