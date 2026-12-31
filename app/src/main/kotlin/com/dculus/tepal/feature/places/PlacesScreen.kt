package com.dculus.tepal.feature.places

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import com.dculus.tepal.R
import com.dculus.tepal.core.places.PlaceGroup
import com.dculus.tepal.core.places.PlaceIndex
import com.dculus.tepal.core.ui.LibraryFailedPage
import com.dculus.tepal.core.ui.LoadingPage
import com.dculus.tepal.core.ui.MediaThumbnail
import com.dculus.tepal.core.ui.MessageCard
import com.dculus.tepal.core.ui.MessagePage
import com.dculus.tepal.core.ui.SubPageHeader
import com.dculus.tepal.core.ui.TepalAlbumSizes
import com.dculus.tepal.core.ui.TepalSizes

@Composable
internal fun PlacesScreen(index: PlaceIndex, onBack: () -> Unit, onOpen: (PlaceGroup) -> Unit) {
    Column(Modifier.fillMaxSize()) {
        val count = index.places.size
        SubPageHeader(
            title = stringResource(R.string.places_title),
            subtitle = if (count > 0) pluralStringResource(R.plurals.places_count, count, count) else null,
            onBack = onBack,
        )
        when {
            index.failed -> LibraryFailedPage()
            !index.ready -> LoadingPage()
            index.places.isEmpty() -> MessagePage {
                MessageCard(
                    R.drawable.ic_viewer_location,
                    stringResource(R.string.places_empty_title),
                    stringResource(R.string.places_empty_body),
                )
            }
            else -> Cards(index.places, onOpen)
        }
    }
}

@Composable
private fun Cards(places: List<PlaceGroup>, onOpen: (PlaceGroup) -> Unit) {
    val large = LocalConfiguration.current.fontScale > 1.3f
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val room = maxWidth - TepalSizes.ScreenPadding * 2 + TepalAlbumSizes.CardGap
        // Large text needs room for the names.
        val columns = if (large) {
            2
        } else {
            (room / (TepalAlbumSizes.CardTarget + TepalAlbumSizes.CardGap)).toInt().coerceAtLeast(3)
        }
        LazyVerticalGrid(
            columns = GridCells.Fixed(columns),
            contentPadding = PaddingValues(
                start = TepalSizes.ScreenPadding,
                end = TepalSizes.ScreenPadding,
                bottom = TepalSizes.Space16,
            ),
            horizontalArrangement = Arrangement.spacedBy(TepalAlbumSizes.CardGap),
            verticalArrangement = Arrangement.spacedBy(TepalAlbumSizes.CardGap),
        ) {
            items(places, key = { it.name.place.id }) { PlaceCard(it, onOpen) }
            item(key = "credit", span = { GridItemSpan(maxLineSpan) }) {
                Text(
                    stringResource(R.string.places_credit),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(top = TepalSizes.Space8),
                )
            }
        }
    }
}

@Composable
private fun PlaceCard(group: PlaceGroup, onOpen: (PlaceGroup) -> Unit) {
    val town = group.name.place.town
    // The state or country, as the label words it.
    val wider = group.name.label.removePrefix(town).removePrefix(", ")
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Surface(
        shape = RoundedCornerShape(TepalAlbumSizes.CardRadius),
        color = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Column(
            Modifier
                .clickable(onClickLabel = stringResource(R.string.places_open), role = Role.Button) { onOpen(group) }
                .padding(
                    start = TepalAlbumSizes.CardPadding,
                    end = TepalAlbumSizes.CardPadding,
                    top = TepalAlbumSizes.CardPadding,
                    bottom = TepalAlbumSizes.CardPaddingBottom,
                ),
        ) {
            MediaThumbnail(
                group.items.first(),
                Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(TepalAlbumSizes.CardCoverRadius)),
            )
            val inset = Modifier.padding(horizontal = TepalAlbumSizes.CardTextInset)
            Text(
                town,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = inset.padding(top = TepalSizes.Space8),
            )
            if (wider.isNotEmpty()) {
                Text(wider, style = MaterialTheme.typography.labelSmall, color = muted, modifier = inset)
            }
            Text(
                pluralStringResource(R.plurals.photos_items, group.items.size, group.items.size),
                style = MaterialTheme.typography.bodySmall,
                color = muted,
                modifier = inset,
            )
        }
    }
}
