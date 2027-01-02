package com.dculus.tepal.feature.albums

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import com.dculus.tepal.R
import com.dculus.tepal.core.media.MediaItem
import com.dculus.tepal.core.ui.MediaThumbnail
import com.dculus.tepal.core.ui.TepalAlbumSizes
import com.dculus.tepal.core.ui.TepalAlbumsHomeSizes
import com.dculus.tepal.core.ui.TepalSizes

@Composable
internal fun AlbumEntry.title(): String = name ?: stringResource(R.string.albums_favourites)

@Composable
internal fun AlbumEntry.countText(): String = pluralStringResource(R.plurals.photos_items, count, count)

@Composable
internal fun AlbumEntry.placeText(): String? =
    place?.let { if (it.onCard) stringResource(R.string.albums_place_card, it.path) else it.path }

@Composable
internal fun AlbumEntry.shortPlaceText(): String? =
    place?.let {
        val parent = shortPlace(it.path)
        if (it.onCard) stringResource(R.string.albums_place_card, parent) else parent
    }

/** Large text needs room for the names, so the grids drop to two columns. */
@Composable
internal fun isLargeText() = LocalConfiguration.current.fontScale > 1.3f

/** How many cover cards fit across [width]. */
internal fun cardColumns(width: Dp, largeText: Boolean): Int = if (largeText) {
    2
} else {
    ((width + TepalAlbumSizes.CardGap) / (TepalAlbumSizes.CardTarget + TepalAlbumSizes.CardGap))
        .toInt().coerceAtLeast(3)
}

/** A thumbnail, or a quiet square for an album with nothing in it. */
@Composable
internal fun Cover(item: MediaItem?, radius: Dp, modifier: Modifier = Modifier) {
    val shape = modifier.clip(RoundedCornerShape(radius))
    if (item != null) {
        MediaThumbnail(item, shape)
    } else {
        Surface(shape, color = MaterialTheme.colorScheme.outlineVariant) {}
    }
}

@Composable
internal fun AlbumCard(
    album: AlbumEntry,
    onOpen: (AlbumEntry) -> Unit,
    modifier: Modifier = Modifier,
    showPlaceRow: Boolean = album.place != null,
) {
    val title = album.title()
    val count = album.countText()
    val place = album.placeText()
    val shortPlace = album.shortPlaceText()
    val description = listOfNotNull(title, count, place).joinToString()
    val open = stringResource(R.string.albums_open)
    val large = isLargeText()
    Surface(
        shape = RoundedCornerShape(TepalAlbumSizes.CardRadius),
        color = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = modifier,
    ) {
        Column(
            Modifier
                .clickable(onClickLabel = open) { onOpen(album) }
                .clearAndSetSemantics {
                    contentDescription = description
                    role = Role.Button
                    onClick(open) {
                        onOpen(album)
                        true
                    }
                }
                .padding(
                    start = TepalAlbumSizes.CardPadding,
                    end = TepalAlbumSizes.CardPadding,
                    top = TepalAlbumSizes.CardPadding,
                    bottom = TepalAlbumSizes.CardPaddingBottom,
                ),
        ) {
            Cover(album.cover, TepalAlbumSizes.CardCoverRadius, Modifier.fillMaxWidth().aspectRatio(1f))
            val inset = Modifier.padding(horizontal = TepalAlbumSizes.CardTextInset)
            val titleLines = if (large) 2 else 1
            Text(
                title,
                style = MaterialTheme.typography.titleSmall,
                minLines = titleLines,
                maxLines = titleLines,
                overflow = TextOverflow.Ellipsis,
                modifier = inset.padding(top = TepalSizes.Space8),
            )
            val muted = MaterialTheme.colorScheme.onSurfaceVariant
            Text(
                count,
                style = MaterialTheme.typography.bodySmall,
                color = muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = inset,
            )
            if (showPlaceRow) {
                Text(
                    shortPlace.orEmpty(),
                    style = MaterialTheme.typography.labelSmall,
                    color = muted,
                    minLines = 1,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = inset,
                )
            }
        }
    }
}

/** Four covers fit in one row, or else two: three would leave one alone. */
internal fun coverColumns(width: Dp): Int {
    val four = TepalAlbumsHomeSizes.CoverMin * 4 + TepalAlbumSizes.CardGap * 3
    return if (width >= four) 4 else 2
}

/** The first albums as large covers, with the name and count below. */
@Composable
internal fun CoverRows(albums: List<AlbumEntry>, onOpen: (AlbumEntry) -> Unit, modifier: Modifier = Modifier) {
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val columns = coverColumns(maxWidth)
        val shown = albums.take(MAX_COVERS)
        val showPlaceRow = shown.any { it.place != null }
        Column(verticalArrangement = Arrangement.spacedBy(TepalAlbumsHomeSizes.CoverRowGap)) {
            shown.chunked(columns).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(TepalAlbumSizes.CardGap)) {
                    row.forEach { LargeCover(it, onOpen, showPlaceRow, Modifier.weight(1f)) }
                    repeat(columns - row.size) { Box(Modifier.weight(1f)) }
                }
            }
        }
    }
}

private const val MAX_COVERS = 4

@Composable
private fun LargeCover(album: AlbumEntry, onOpen: (AlbumEntry) -> Unit, showPlaceRow: Boolean, modifier: Modifier) {
    val title = album.title()
    val count = album.countText()
    val description = listOfNotNull(title, count, album.placeText()).joinToString()
    val open = stringResource(R.string.albums_open)
    val titleLines = if (isLargeText()) 2 else 1
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Column(
        // Not clipped: a rounded corner here would cut the first letter of the count.
        modifier
            .clickable(onClickLabel = open) { onOpen(album) }
            .clearAndSetSemantics {
                contentDescription = description
                role = Role.Button
                onClick(open) {
                    onOpen(album)
                    true
                }
            },
    ) {
        Cover(
            album.cover,
            TepalAlbumsHomeSizes.CoverRadius,
            Modifier.fillMaxWidth().aspectRatio(TepalAlbumsHomeSizes.COVER_ASPECT),
        )
        val inset = Modifier.padding(horizontal = TepalSizes.Space4)
        Text(
            title,
            style = MaterialTheme.typography.labelLarge,
            maxLines = titleLines,
            overflow = TextOverflow.Ellipsis,
            modifier = inset.padding(top = TepalSizes.Space8),
        )
        Text(count, style = MaterialTheme.typography.bodySmall, color = muted, modifier = inset)
        if (showPlaceRow) {
            Text(
                album.shortPlaceText().orEmpty(),
                style = MaterialTheme.typography.labelSmall,
                color = muted,
                minLines = 1,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = inset,
            )
        }
    }
}
