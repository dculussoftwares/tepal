package com.dculus.tepal.feature.swipe

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.style.TextAlign
import com.dculus.tepal.R
import com.dculus.tepal.core.media.MediaItem
import com.dculus.tepal.core.ui.LocalTepalPalette
import com.dculus.tepal.core.ui.MediaThumbnail
import com.dculus.tepal.core.ui.PillButton
import com.dculus.tepal.core.ui.SubPageHeader
import com.dculus.tepal.core.ui.TepalColors
import com.dculus.tepal.core.ui.TepalRadii
import com.dculus.tepal.core.ui.TepalSizes
import com.dculus.tepal.core.ui.TepalSwipeSizes

/** The one list to check. Its button is the only thing in Swipe to clean that moves anything. */
@Composable
internal fun ReviewPage(pile: PileView, asking: Boolean, actions: SwipeActions) {
    val marked = pile.marked
    Column(Modifier.fillMaxSize()) {
        SubPageHeader(stringResource(R.string.swipe_review_title), actions.onBack)
        val summary = if (marked.isEmpty()) {
            stringResource(R.string.swipe_review_none)
        } else {
            val words = if (marked.any { it.isVideo }) R.plurals.swipe_review_items else R.plurals.swipe_review_photos
            pluralStringResource(words, marked.size, marked.size, size(marked.sumOf { it.sizeBytes }))
        }
        Text(
            summary,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = TepalSizes.ScreenPadding).padding(bottom = TepalSizes.Space14),
        )
        LazyVerticalGrid(
            columns = GridCells.Adaptive(TepalSizes.TileTarget),
            contentPadding = PaddingValues(horizontal = TepalSizes.PhotoGridPadding),
            horizontalArrangement = Arrangement.spacedBy(TepalSizes.TileGap),
            verticalArrangement = Arrangement.spacedBy(TepalSizes.TileGap),
            modifier = Modifier.weight(1f).fillMaxWidth(),
        ) {
            items(marked, key = { it.id }) { item ->
                Marked(item, enabled = !asking) { actions.onDecide(item, true) }
            }
        }
        if (marked.isNotEmpty()) {
            Surface(
                shape = RoundedCornerShape(topStart = TepalRadii.BottomBarTop, topEnd = TepalRadii.BottomBarTop),
                color = MaterialTheme.colorScheme.surfaceContainer,
                contentColor = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(horizontal = TepalSizes.ScreenPadding, vertical = TepalSizes.Space14),
                ) {
                    Text(
                        stringResource(R.string.swipe_review_restore),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(bottom = TepalSizes.Space8),
                    )
                    PillButton(
                        stringResource(R.string.swipe_review_move, marked.size),
                        { actions.onMoveToBin(marked) },
                        Modifier.fillMaxWidth(),
                        icon = R.drawable.ic_bin,
                        enabled = !asking,
                    )
                }
            }
        }
    }
}

@Composable
private fun Marked(item: MediaItem, enabled: Boolean, onKeep: () -> Unit) {
    val labels = rememberLabels()
    val words = if (item.isVideo) R.string.swipe_review_keep_video else R.string.swipe_review_keep_photo
    val plain = stringResource(words, labels.dateOf(item))
    val description = if (item.isFavourite) stringResource(R.string.swipe_card_favourite, plain) else plain
    val palette = LocalTepalPalette.current
    Box(
        Modifier
            .aspectRatio(1f)
            .clickable(enabled = enabled, onClick = onKeep)
            .clearAndSetSemantics {
                contentDescription = description
                role = Role.Button
                if (enabled) {
                    onClick {
                        onKeep()
                        true
                    }
                }
            },
    ) {
        MediaThumbnail(item, Modifier.matchParentSize())
        Badge(R.drawable.ic_bin, TepalColors.AlertRed, TepalColors.OnDark, Modifier.align(Alignment.TopEnd))
        // A favourite is never binned without being seen.
        if (item.isFavourite) {
            Badge(R.drawable.ic_viewer_heart_filled, palette.bar, palette.onBar, Modifier.align(Alignment.TopStart))
        }
        if (item.isVideo) {
            Text(
                labels.length(item.durationMillis),
                style = MaterialTheme.typography.labelMedium,
                color = palette.onBar,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(TepalSizes.BadgeInset)
                    .background(palette.bar, CircleShape)
                    .padding(horizontal = TepalSizes.Space8),
            )
        }
    }
}

@Composable
private fun Badge(@DrawableRes icon: Int, container: Color, tint: Color, modifier: Modifier) {
    Box(
        modifier
            .padding(TepalSizes.BadgeInset)
            .size(TepalSwipeSizes.ReviewBadge)
            .background(container, CircleShape),
        Alignment.Center,
    ) {
        Icon(painterResource(icon), null, tint = tint, modifier = Modifier.size(TepalSwipeSizes.ReviewBadgeIcon))
    }
}
