package com.dculus.tepal.feature.albums

import android.text.format.DateFormat
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
    cleanUp: @Composable () -> Unit = {},
    /** Always offered: with face groups off it leads to what they are. */
    onOpenPeople: () -> Unit = {},
    viewModel: AlbumsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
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
        cleanUp = cleanUp,
        onOpenPeople = onOpenPeople,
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
    cleanUp: @Composable () -> Unit = {},
    onOpenPeople: () -> Unit = {},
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
            is AlbumsUiState.Content ->
                Library(state, onOpenAlbum, onSeeAll, onOpenPeople, onOpenBin, onOpenPlaces, cleanUp)
        }
    }
}

@Composable
private fun Library(
    state: AlbumsUiState.Content,
    onOpenAlbum: (AlbumKey?) -> Unit,
    onSeeAll: (AlbumFilter) -> Unit,
    onOpenPeople: () -> Unit,
    onOpenBin: () -> Unit,
    onOpenPlaces: (() -> Unit)?,
    cleanUp: @Composable () -> Unit,
) {
    val margin = Modifier.padding(horizontal = TepalSizes.ScreenPadding)
    val open: (AlbumEntry) -> Unit = { onOpenAlbum(it.key) }
    LazyColumn(Modifier.fillMaxSize()) {
        // One item: the card comes a moment late, and as an item of its own would arrive scrolled out of view.
        item(key = "top") {
            Column {
                cleanUp()
                Pills(
                    listOfNotNull(
                        PillSpec(R.drawable.ic_people, R.string.albums_people, onOpenPeople),
                        onOpenPlaces?.let { PillSpec(R.drawable.ic_viewer_location, R.string.albums_places, it) },
                        PillSpec(R.drawable.ic_bin, R.string.albums_bin, onOpenBin),
                    ),
                    margin.padding(top = TepalSizes.Space8),
                )
            }
        }
        item(key = "mine") {
            SectionHeader(
                stringResource(R.string.albums_mine),
                stringResource(R.string.albums_see_all_count, state.all.size),
                stringResource(R.string.albums_see_all_mine),
            ) { onSeeAll(AlbumFilter.All) }
            if (state.mine.isEmpty()) {
                Text(
                    stringResource(R.string.albums_none_mine),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = margin,
                )
            } else {
                CardRows(state.mine, open, rows = 2, modifier = margin)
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
                    modifier = margin.fillMaxWidth().padding(bottom = TepalSizes.Space16),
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

private class PillSpec(@DrawableRes val icon: Int, @StringRes val label: Int, val onClick: () -> Unit)

/**
 * The shortcuts side by side. Each has its icon beside its name where that fits, the icon above it where only that
 * does, as on a narrow phone, and a line to itself where neither does, as with very large text.
 */
@Composable
private fun Pills(pills: List<PillSpec>, modifier: Modifier = Modifier) {
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.titleSmall
    val labels = pills.map { stringResource(it.label) }
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val density = LocalDensity.current
        val widest = with(density) { labels.maxOf { measurer.measure(it, style).size.width }.toDp() }
        val share = (maxWidth - TepalSizes.Space8 * (pills.size - 1)) / pills.size
        // Padding, circle and gap come before the name.
        val beside = share >= TepalAlbumSizes.IconCircle + TepalSizes.Space8 * 2 + widest + TepalSizes.Space4
        if (beside || share >= widest + TepalSizes.Space8) {
            Row(horizontalArrangement = Arrangement.spacedBy(TepalSizes.Space8)) {
                pills.forEach { Pill(it, stacked = !beside, Modifier.weight(1f)) }
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(TepalSizes.Space8)) {
                pills.forEach { Pill(it, stacked = false, Modifier.fillMaxWidth()) }
            }
        }
    }
}

@Composable
private fun Pill(pill: PillSpec, stacked: Boolean, modifier: Modifier = Modifier) {
    Surface(
        onClick = pill.onClick,
        shape = if (stacked) RoundedCornerShape(TepalRadii.Card) else CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = modifier,
    ) {
        val icon: @Composable () -> Unit = {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(TepalAlbumSizes.IconCircle)
                    .background(MaterialTheme.colorScheme.secondaryContainer, CircleShape),
            ) {
                Icon(
                    painterResource(pill.icon),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                )
            }
        }
        val name: @Composable () -> Unit = {
            Text(stringResource(pill.label), style = MaterialTheme.typography.titleSmall)
        }
        if (stacked) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(TepalSizes.Space4),
                modifier = Modifier.padding(vertical = TepalSizes.Space8),
            ) {
                icon()
                name()
            }
        } else {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(TepalSizes.Space8),
                // Less at the end, so three fit side by side on a 390dp screen.
                modifier = Modifier.padding(
                    start = TepalSizes.Space8,
                    top = TepalSizes.Space8,
                    end = TepalSizes.Space4,
                    bottom = TepalSizes.Space8,
                ),
            ) {
                icon()
                name()
            }
        }
    }
}

@Composable
private fun SectionHeader(title: String, action: String, actionLabel: String, onAction: () -> Unit) {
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
