package com.dculus.tepal.feature.albums

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dculus.tepal.R
import com.dculus.tepal.core.media.AlbumKey
import com.dculus.tepal.core.ui.LoadingPage
import com.dculus.tepal.core.ui.SubPageHeader
import com.dculus.tepal.core.ui.TepalAlbumSizes
import com.dculus.tepal.core.ui.TepalSizes

enum class AlbumFilter(val label: Int) {
    All(R.string.albums_filter_all),
    Mine(R.string.albums_filter_mine),
    FromApps(R.string.albums_filter_apps),
}

@Composable
fun AllAlbumsScreen(
    initial: AlbumFilter,
    onBack: () -> Unit,
    onOpenAlbum: (AlbumKey?) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: AlbumsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var filter by rememberSaveable { mutableStateOf(initial) }
    var creating by rememberSaveable { mutableStateOf(false) }
    val content = state as? AlbumsUiState.Content
    val albums = when (filter) {
        AlbumFilter.All -> content?.all
        AlbumFilter.Mine -> content?.mine
        AlbumFilter.FromApps -> content?.fromApps
    }.orEmpty()
    Column(modifier.fillMaxSize()) {
        SubPageHeader(
            title = stringResource(R.string.tab_albums),
            subtitle = content?.let { pluralStringResource(R.plurals.albums_count, albums.size, albums.size) },
            onBack = onBack,
        ) {
            IconButton({ creating = true }) {
                Icon(painterResource(R.drawable.ic_add), stringResource(R.string.albums_new))
            }
        }
        val show = stringResource(R.string.albums_show)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(TepalSizes.Space8),
            verticalArrangement = Arrangement.spacedBy(TepalSizes.Space8),
            modifier = Modifier
                .padding(start = TepalSizes.ScreenPadding, end = TepalSizes.ScreenPadding, bottom = TepalSizes.Space14)
                .selectableGroup()
                .semantics { contentDescription = show },
        ) {
            AlbumFilter.entries.forEach { Chip(stringResource(it.label), it == filter) { filter = it } }
        }
        if (state == AlbumsUiState.Loading) {
            LoadingPage()
        } else {
            val grid = rememberLazyGridState()
            val large = isLargeText()
            val showPlaceRow = albums.any { it.place != null }
            BoxWithConstraints(Modifier.fillMaxSize()) {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(cardColumns(maxWidth - TepalSizes.ScreenPadding * 2, large)),
                    state = grid,
                    contentPadding = PaddingValues(
                        start = TepalSizes.ScreenPadding,
                        end = TepalSizes.ScreenPadding,
                        bottom = TepalSizes.Space16,
                    ),
                    horizontalArrangement = Arrangement.spacedBy(TepalAlbumSizes.CardGap),
                    verticalArrangement = Arrangement.spacedBy(TepalAlbumSizes.CardGap),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    items(albums, key = { it.key?.let { key -> key.volume + "/" + key.relativePath } ?: "" }) { album ->
                        AlbumCard(album, { onOpenAlbum(it.key) }, showPlaceRow = showPlaceRow)
                    }
                }
            }
        }
    }
    if (creating) {
        NewAlbumSheet(
            onDismiss = { creating = false },
            onCreated = {
                creating = false
                onOpenAlbum(it)
            },
        )
    }
}

@Composable
private fun Chip(text: String, selected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = CircleShape,
        color = if (selected) colors.primary else colors.surfaceContainer,
        contentColor = if (selected) colors.onPrimary else colors.onSurface,
        modifier = Modifier.selectable(selected, onClick = onClick, role = Role.Tab),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .heightIn(min = TepalAlbumSizes.ChipHeight)
                .padding(horizontal = TepalSizes.Space20),
        ) {
            Text(text, style = MaterialTheme.typography.titleSmall)
        }
    }
}
