package com.dculus.tepal.feature.albums

import android.text.format.DateFormat
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dculus.tepal.R
import com.dculus.tepal.core.media.AlbumKey
import com.dculus.tepal.core.ui.LoadingPage
import com.dculus.tepal.core.ui.MessageCard
import com.dculus.tepal.core.ui.MessagePage
import com.dculus.tepal.core.ui.PillButton
import com.dculus.tepal.core.ui.ScreenTitle
import com.dculus.tepal.core.ui.SettingsButton
import com.dculus.tepal.core.ui.TepalAlbumSizes
import com.dculus.tepal.core.ui.TepalAlbumsHomeSizes
import com.dculus.tepal.core.ui.TepalRadii
import com.dculus.tepal.core.ui.TepalSizes
import com.dculus.tepal.core.ui.openAppSettings
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private const val APP_ROWS = 3

@Composable
fun AlbumsScreen(
    onOpenAlbum: (AlbumKey?) -> Unit,
    onSeeAll: (AlbumFilter) -> Unit,
    onOpenBin: () -> Unit,
    onSettings: () -> Unit,
    modifier: Modifier = Modifier,
    /** Null until a place is known. */
    onOpenPlaces: (() -> Unit)? = null,
    /** Always offered: with face groups off it leads to what they are. */
    onOpenPeople: () -> Unit = {},
    onOpenPerson: (Long) -> Unit = {},
    viewModel: AlbumsViewModel = hiltViewModel(),
    peopleViewModel: AlbumsPeopleViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val people by peopleViewModel.row.collectAsStateWithLifecycle()
    var creating by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    AlbumsContent(
        state = state,
        onOpenAlbum = onOpenAlbum,
        onSeeAll = onSeeAll,
        onOpenBin = onOpenBin,
        onNewAlbum = { creating = true },
        onOpenSettings = context::openAppSettings,
        onRetry = viewModel::retry,
        onSettings = onSettings,
        modifier = modifier,
        onOpenPlaces = onOpenPlaces,
        onOpenPeople = onOpenPeople,
        people = people,
        onOpenPerson = onOpenPerson,
    )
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
internal fun AlbumsContent(
    state: AlbumsUiState,
    onOpenAlbum: (AlbumKey?) -> Unit,
    onSeeAll: (AlbumFilter) -> Unit,
    onOpenBin: () -> Unit,
    onNewAlbum: () -> Unit,
    onOpenSettings: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    onSettings: () -> Unit = {},
    onOpenPlaces: (() -> Unit)? = null,
    onOpenPeople: () -> Unit = {},
    people: PeopleRow = PeopleRow.Find,
    onOpenPerson: (Long) -> Unit = {},
) {
    Column(modifier.fillMaxSize()) {
        ScreenTitle(stringResource(R.string.tab_albums)) {
            if (state is AlbumsUiState.Content) {
                IconButton(onNewAlbum) {
                    Icon(painterResource(R.drawable.ic_add), stringResource(R.string.albums_new))
                }
            }
            SettingsButton(onSettings)
        }
        when (state) {
            AlbumsUiState.Loading -> LoadingPage()
            AlbumsUiState.NoAccess -> MessagePage {
                MessageCard(
                    R.drawable.ic_lock,
                    stringResource(R.string.photos_no_access_title),
                    stringResource(R.string.photos_no_access_ask),
                ) {
                    PillButton(
                        stringResource(R.string.photos_open_settings),
                        onOpenSettings,
                        Modifier.fillMaxWidth(),
                    )
                }
            }
            AlbumsUiState.Failed -> MessagePage {
                MessageCard(
                    R.drawable.ic_broken,
                    stringResource(R.string.photos_failed_title),
                    stringResource(R.string.photos_failed_body),
                ) {
                    PillButton(stringResource(R.string.photos_try_again), onRetry, Modifier.fillMaxWidth())
                }
            }
            is AlbumsUiState.Content -> Library(
                state,
                people,
                onOpenAlbum,
                onSeeAll,
                onOpenPeople,
                onOpenPerson,
                onOpenBin,
                onOpenPlaces,
            )
        }
    }
}

@Composable
private fun Library(
    state: AlbumsUiState.Content,
    people: PeopleRow,
    onOpenAlbum: (AlbumKey?) -> Unit,
    onSeeAll: (AlbumFilter) -> Unit,
    onOpenPeople: () -> Unit,
    onOpenPerson: (Long) -> Unit,
    onOpenBin: () -> Unit,
    onOpenPlaces: (() -> Unit)?,
) {
    val margin = Modifier.padding(horizontal = TepalSizes.ScreenPadding)
    val open: (AlbumEntry) -> Unit = { onOpenAlbum(it.key) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = TepalSizes.Space16)) {
        item(key = "top") {
            Tiles(
                listOf(
                    TileSpec(R.drawable.ic_viewer_heart, R.string.albums_favourites) { onOpenAlbum(null) },
                    onOpenPlaces?.let { TileSpec(R.drawable.ic_viewer_location, R.string.albums_places, it) },
                    TileSpec(R.drawable.ic_bin, R.string.albums_bin, onOpenBin),
                ),
                margin.padding(top = TepalSizes.Space10),
            )
        }
        item(key = "people") {
            PeopleSection(people, onOpenPeople, onOpenPerson)
        }
        item(key = "mine") {
            SectionHeader(
                stringResource(R.string.albums_mine),
                stringResource(R.string.albums_see_all_count, state.all.size),
                stringResource(R.string.albums_see_all_mine),
            ) { onSeeAll(AlbumFilter.All) }
            val own = state.own
            if (own.isEmpty()) {
                Text(
                    stringResource(R.string.albums_none_mine),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = margin,
                )
            } else {
                CoverRows(own, open, margin)
            }
        }
        val apps = state.fromApps
        if (apps.isNotEmpty()) {
            item(key = "apps") {
                SectionHeader(
                    stringResource(R.string.albums_from_apps),
                    stringResource(R.string.albums_see_all),
                    stringResource(R.string.albums_see_all_from_apps),
                ) { onSeeAll(AlbumFilter.FromApps) }
                Surface(
                    shape = RoundedCornerShape(TepalRadii.Card),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    modifier = margin.fillMaxWidth(),
                ) {
                    Column(
                        Modifier.padding(horizontal = TepalAlbumSizes.ListPadding, vertical = TepalSizes.Space4),
                    ) {
                        val shown = apps.take(APP_ROWS)
                        shown.forEachIndexed { i, album ->
                            AppRow(album, open)
                            if (i != shown.lastIndex) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            }
                        }
                    }
                }
            }
        }
    }
}

private class TileSpec(@DrawableRes val icon: Int, @StringRes val label: Int, val onClick: () -> Unit)

/**
 * The shortcuts side by side, each with its icon above its name, or a line to itself with very large text or on a very
 * narrow screen. A null tile is not shown, but still counts: Places can arrive late, and the others must not move to
 * another layout when it does.
 */
@Composable
private fun Tiles(tiles: List<TileSpec?>, modifier: Modifier = Modifier) {
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.titleSmall
    // Places is measured even while it is not there.
    val labels = listOf(R.string.albums_favourites, R.string.albums_places, R.string.albums_bin).map { stringResource(it) }
    BoxWithConstraints(modifier.fillMaxWidth().animateContentSize()) {
        val density = LocalDensity.current
        val widest = with(density) { labels.maxOf { measurer.measure(it, style).size.width }.toDp() }
        val share = (maxWidth - TepalSizes.Space8 * (tiles.size - 1)) / tiles.size
        val shown = tiles.filterNotNull()
        if (share >= widest + TepalSizes.Space8) {
            Row(horizontalArrangement = Arrangement.spacedBy(TepalSizes.Space8)) {
                shown.forEach { Tile(it, stacked = true, Modifier.weight(1f)) }
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(TepalSizes.Space8)) {
                shown.forEach { Tile(it, stacked = false, Modifier.fillMaxWidth()) }
            }
        }
    }
}

@Composable
private fun Tile(tile: TileSpec, stacked: Boolean, modifier: Modifier = Modifier) {
    Surface(
        onClick = tile.onClick,
        shape = if (stacked) RoundedCornerShape(TepalAlbumsHomeSizes.TileRadius) else CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = modifier,
    ) {
        val icon: @Composable () -> Unit = {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(TepalAlbumsHomeSizes.TileCircle)
                    .background(MaterialTheme.colorScheme.secondaryContainer, CircleShape),
            ) {
                Icon(
                    painterResource(tile.icon),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(TepalAlbumsHomeSizes.TileIcon),
                )
            }
        }
        val name: @Composable () -> Unit = {
            Text(stringResource(tile.label), style = MaterialTheme.typography.titleSmall)
        }
        if (stacked) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(TepalAlbumsHomeSizes.TileGap),
                modifier = Modifier.padding(horizontal = TepalSizes.Space4, vertical = TepalSizes.Space12),
            ) {
                icon()
                name()
            }
        } else {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(TepalSizes.Space12),
                modifier = Modifier.padding(TepalSizes.Space8),
            ) {
                icon()
                name()
            }
        }
    }
}

@Composable
internal fun SectionHeader(title: String, action: String, actionLabel: String, onAction: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = TepalSizes.ScreenPadding, end = TepalSizes.Space8, top = TepalSizes.Space8),
    ) {
        Text(
            title,
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.weight(1f).semantics { heading() },
        )
        TextButton(onAction, Modifier.semantics { contentDescription = actionLabel }) {
            Text(action, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.secondary)
        }
    }
}

@Composable
private fun AppRow(album: AlbumEntry, onOpen: (AlbumEntry) -> Unit) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val newest = newestLabel(album.newestAtMillis)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(TepalSizes.Space12),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClickLabel = stringResource(R.string.albums_open)) { onOpen(album) }
            .heightIn(min = TepalAlbumSizes.ListRowHeight)
            .padding(vertical = TepalSizes.Space8),
    ) {
        Cover(album.cover, TepalAlbumSizes.ListCoverRadius, Modifier.size(TepalAlbumSizes.ListCover))
        Column(Modifier.weight(1f)) {
            Text(
                album.title(),
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
            )
            Text(album.countText(), style = MaterialTheme.typography.bodySmall, color = muted)
            album.placeText()?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.labelSmall,
                    color = muted,
                    maxLines = 1,
                    overflow = TextOverflow.MiddleEllipsis,
                )
            }
            // Beside the name there is no room for it at large text.
            if (isLargeText()) Text(newest, style = MaterialTheme.typography.bodySmall, color = muted)
        }
        if (!isLargeText()) Text(newest, style = MaterialTheme.typography.bodyMedium, color = muted)
    }
}

/** "Today", "Yesterday", or the date. */
@Composable
private fun newestLabel(millis: Long): String {
    if (millis <= 0) return ""
    val date = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalDate()
    val today = LocalDate.now()
    val locale = LocalConfiguration.current.locales[0]
    return when (date) {
        today -> stringResource(R.string.albums_today)
        today.minusDays(1) -> stringResource(R.string.albums_yesterday)
        else -> remember(locale, date, today) {
            val skeleton = if (date.year == today.year) "dMMM" else "dMMMy"
            DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, skeleton), locale).format(date)
        }
    }
}
