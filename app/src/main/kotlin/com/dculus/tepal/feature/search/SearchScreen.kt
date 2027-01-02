package com.dculus.tepal.feature.search

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridItemSpanScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.unit.dp
import com.dculus.tepal.R
import com.dculus.tepal.core.describe.DescribeState
import com.dculus.tepal.core.faces.Person
import com.dculus.tepal.core.media.Album
import com.dculus.tepal.core.media.AlbumKey
import com.dculus.tepal.core.media.MediaItem
import com.dculus.tepal.core.places.PlaceGroup
import com.dculus.tepal.core.search.SearchResult
import com.dculus.tepal.core.search.Suggestions
import com.dculus.tepal.core.ui.DateLabels
import com.dculus.tepal.core.ui.FaceImage
import com.dculus.tepal.core.ui.FastScroller
import com.dculus.tepal.core.ui.LoadingPage
import com.dculus.tepal.core.ui.MediaThumbnail
import com.dculus.tepal.core.ui.MessageCard
import com.dculus.tepal.core.ui.MessagePage
import com.dculus.tepal.core.ui.PhotoTile
import com.dculus.tepal.core.ui.PillButton
import com.dculus.tepal.core.ui.ScreenTitle
import com.dculus.tepal.core.ui.SettingsButton
import com.dculus.tepal.core.ui.Swap
import com.dculus.tepal.core.ui.TepalRadii
import com.dculus.tepal.core.ui.TepalSizes
import com.dculus.tepal.core.ui.pinchToResizeGrid
import com.dculus.tepal.core.ui.rememberGridColumns
import com.dculus.tepal.core.ui.rememberPinchGridState
import com.dculus.tepal.core.ui.openAppSettings
import com.dculus.tepal.core.ui.selection.SelectButton
import com.dculus.tepal.core.ui.selection.SelectionState
import com.dculus.tepal.core.ui.selection.SelectionTopBar
import com.dculus.tepal.core.ui.selection.dragSelect
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId

/** Where the screen leads. [onOpen] gets the words too, so that the viewer can swipe through the same results. */
internal data class SearchActions(
    val onOpen: (MediaItem, String) -> Unit = { _, _ -> },
    val onOpenAlbum: (AlbumKey) -> Unit = {},
    val onOpenPlace: (Int) -> Unit = {},
    val onSettings: () -> Unit = {},
    val onOpenAppSettings: () -> Unit = {},
    val onRetry: () -> Unit = {},
    val onOpenPerson: (Long) -> Unit = {},
    val onOpenPeople: () -> Unit = {},
    val onCloseFacesCard: () -> Unit = {},
    /** The ids are everything the description found, in the order shown. */
    val onOpenDescribed: (MediaItem, List<Long>) -> Unit = { _, _ -> },
    /** The page about search by description. */
    val onDescribe: () -> Unit = {},
    val onCloseDescribeCard: () -> Unit = {},
)

/** What the page knows about search by description. */
internal data class DescribeLook(
    val state: DescribeState = DescribeState.Unknown,
    val card: Boolean = false,
    val examples: List<String> = emptyList(),
)

@Composable
internal fun SearchScreen(
    selection: SelectionState,
    onOpen: (MediaItem, String) -> Unit,
    onOpenAlbum: (AlbumKey) -> Unit,
    onOpenPlace: (Int) -> Unit,
    onSettings: () -> Unit,
    onOpenPerson: (Long) -> Unit,
    onOpenPeople: () -> Unit,
    onOpenDescribed: (MediaItem, List<Long>) -> Unit,
    onDescribe: () -> Unit,
    viewModel: SearchViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val facesCard by viewModel.facesCard.collectAsStateWithLifecycle()
    val describeState by viewModel.describeState.collectAsStateWithLifecycle()
    val describeCard by viewModel.describeCard.collectAsStateWithLifecycle()
    val examples by viewModel.examples.collectAsStateWithLifecycle()
    val context = LocalContext.current
    SearchContent(
        state = state,
        query = viewModel.query,
        onQuery = viewModel::onQuery,
        selection = selection,
        actions = SearchActions(
            onOpen,
            onOpenAlbum,
            onOpenPlace,
            onSettings,
            context::openAppSettings,
            viewModel::retry,
            onOpenPerson,
            onOpenPeople,
            viewModel::closeFacesCard,
            onOpenDescribed,
            onDescribe,
            viewModel::closeDescribeCard,
        ),
        facesCard = facesCard,
        describe = DescribeLook(describeState, describeCard, examples),
    )
}

@Composable
internal fun SearchContent(
    state: SearchUiState,
    query: String,
    onQuery: (String) -> Unit,
    selection: SelectionState,
    actions: SearchActions,
    facesCard: FacesCard? = null,
    describe: DescribeLook = DescribeLook(),
) {
    val content = state as? SearchUiState.Content
    val found = content?.answer as? Answer.Found
    val items = remember(found) { found?.run { result.items + described.best + described.maybe }.orEmpty() }
    // A photo that is no longer among the results must not stay selected out of sight.
    LaunchedEffect(content) {
        if (content == null) return@LaunchedEffect
        if (items.isEmpty()) selection.stop() else selection.retain(items.mapTo(HashSet()) { it.id })
    }
    BoxWithConstraints(Modifier.fillMaxSize().imePadding()) {
        val short = maxHeight < TepalSizes.ShortHeight
        Column(Modifier.fillMaxSize()) {
            Swap(
                showSecond = selection.active,
                first = {
                    Column {
                        // With the keyboard up on a phone held sideways, the box matters more than the title.
                        if (!short) {
                            ScreenTitle(stringResource(R.string.tab_search)) { SettingsButton(actions.onSettings) }
                        }
                        if (content != null) Box(Modifier.padding(horizontal = TepalSizes.ScreenPadding)) {
                            SearchBox(query, onQuery, describes = describe.state is DescribeState.On)
                        }
                    }
                },
                second = { SelectionTopBar(items, selection) },
            )
            when (state) {
                SearchUiState.Loading -> LoadingPage()
                SearchUiState.NoAccess -> MessagePage {
                    MessageCard(
                        R.drawable.ic_lock,
                        stringResource(R.string.photos_no_access_title),
                        stringResource(R.string.photos_no_access_ask),
                    ) {
                        PillButton(
                            stringResource(R.string.photos_open_settings),
                            actions.onOpenAppSettings,
                            Modifier.fillMaxWidth(),
                        )
                    }
                }
                SearchUiState.Failed -> MessagePage {
                    MessageCard(
                        R.drawable.ic_broken,
                        stringResource(R.string.photos_failed_title),
                        stringResource(R.string.photos_failed_body),
                    ) {
                        PillButton(stringResource(R.string.photos_try_again), actions.onRetry, Modifier.fillMaxWidth())
                    }
                }
                is SearchUiState.Content -> when (val answer = state.answer) {
                    is Answer.Start -> Start(state.partial, answer.suggestions, facesCard, describe, onQuery, actions)
                    is Answer.Nothing -> MessagePage {
                        if (state.partial) PartialNote()
                        MessageCard(
                            R.drawable.ic_search,
                            stringResource(R.string.search_nothing_title),
                            stringResource(
                                if (describe.state is DescribeState.On) R.string.describe_nothing else R.string.search_nothing_body,
                            ) +
                                if (answer.placesUnknown) " " + stringResource(R.string.search_nothing_no_places) else "",
                            Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                        )
                        if (describe.state is DescribeState.On && describe.state.checked < describe.state.total) {
                            SoFar(describe.state)
                        }
                    }
                    is Answer.Found -> Results(state.partial, answer, items, describe.state, selection, actions)
                }
            }
        }
    }
}

@Composable
private fun SearchBox(query: String, onQuery: (String) -> Unit, describes: Boolean) {
    val focus = LocalFocusManager.current
    TextField(
        value = query,
        onValueChange = onQuery,
        singleLine = true,
        shape = CircleShape,
        textStyle = MaterialTheme.typography.bodyLarge,
        placeholder = {
            Text(
                stringResource(if (describes) R.string.describe_hint else R.string.search_hint),
                style = MaterialTheme.typography.bodyLarge,
            )
        },
        leadingIcon = { Icon(painterResource(R.drawable.ic_search), contentDescription = null) },
        trailingIcon = if (query.isEmpty()) {
            null
        } else {
            {
                IconButton({ onQuery("") }) {
                    Icon(painterResource(R.drawable.ic_select_close), stringResource(R.string.search_clear))
                }
            }
        },
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search, autoCorrectEnabled = false),
        keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
        colors = TextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
        ),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun PartialNote() {
    Text(
        stringResource(R.string.search_partial),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun Heading(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.padding(top = TepalSizes.Space8).semantics { heading() },
    )
}

@Composable
private fun Start(
    partial: Boolean,
    suggestions: Suggestions,
    facesCard: FacesCard?,
    describe: DescribeLook,
    onQuery: (String) -> Unit,
    actions: SearchActions,
) {
    val videos = stringResource(R.string.search_videos)
    val favourites = stringResource(R.string.search_favourites)
    val screenshots = stringResource(R.string.search_screenshots)
    val kinds = listOfNotNull(
        videos.takeIf { suggestions.videos },
        favourites.takeIf { suggestions.favourites },
        screenshots.takeIf { suggestions.screenshots },
    )
    Column(
        verticalArrangement = Arrangement.spacedBy(TepalSizes.Space8),
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = TepalSizes.ScreenPadding, vertical = TepalSizes.Space12),
    ) {
        if (describe.card) DescribeCard(actions.onDescribe, actions.onCloseDescribeCard)
        DescribeProgress(describe.state, actions.onDescribe)
        // One offer at a time, so that the page is not all cards.
        when (facesCard.takeIf { !describe.card }) {
            FacesCard.Offer -> OfferCard(actions.onOpenPeople, actions.onCloseFacesCard)
            FacesCard.NamePeople -> NameRow(actions.onOpenPeople, actions.onCloseFacesCard)
            null -> Unit
        }
        if (partial) PartialNote()
        Chips(stringResource(R.string.describe_chips), describe.examples, onQuery)
        Faces(suggestions.people, onQuery)
        if (suggestions.places.isNotEmpty()) {
            Heading(stringResource(R.string.search_places))
            PlaceTiles(suggestions.places, actions.onOpenPlace)
        }
        Chips(stringResource(R.string.describe_years_and_types), suggestions.years.map { "$it" } + kinds, onQuery)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Chips(title: String, words: List<String>, onQuery: (String) -> Unit) {
    if (words.isEmpty()) return
    val focus = LocalFocusManager.current
    Heading(title)
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(TepalSizes.Space8),
        verticalArrangement = Arrangement.spacedBy(TepalSizes.Space8),
    ) {
        words.forEach { word ->
            Surface(
                onClick = {
                    focus.clearFocus()
                    onQuery(word)
                },
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainer,
                contentColor = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.heightIn(min = TepalSizes.MinTouchTarget),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        word,
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(horizontal = TepalSizes.ButtonPadding, vertical = TepalSizes.Space8),
                    )
                }
            }
        }
    }
}

@Composable
private fun Results(
    partial: Boolean,
    found: Answer.Found,
    /** Everything shown, in order. */
    all: List<MediaItem>,
    describeState: DescribeState,
    selection: SelectionState,
    actions: SearchActions,
) {
    val (query, result, described) = found
    val items = result.items
    val describedIds = remember(described) { (described.best + described.maybe).map { it.id } }
    val state = rememberLazyGridState()
    val focus = LocalFocusManager.current
    // New words start at the top; coming back from the viewer stays put.
    var shown by rememberSaveable { mutableStateOf(query) }
    LaunchedEffect(query) {
        if (query != shown) {
            shown = query
            state.scrollToItem(0)
        }
    }
    // Scrolling the results puts the keyboard away.
    LaunchedEffect(state.isScrollInProgress) {
        if (state.isScrollInProgress) focus.clearFocus()
    }
    val locale = LocalConfiguration.current.locales[0]
    val labels = remember(locale) { DateLabels(locale) }
    val zone = remember { ZoneId.systemDefault() }
    val noDate = stringResource(R.string.photos_no_date)
    fun date(item: MediaItem) = item.takenAtMillis.takeIf { it > 0 }
        ?.let { Instant.ofEpochMilli(it).atZone(zone).toLocalDate() }
    val pinch = rememberPinchGridState()
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val columns = rememberGridColumns(maxWidth)
        Box(Modifier.fillMaxSize()) {
            LazyVerticalGrid(
                columns = GridCells.Fixed(columns.count),
                state = state,
                contentPadding = PaddingValues(
                    start = TepalSizes.PhotoGridPadding,
                    end = TepalSizes.PhotoGridPadding,
                    bottom = TepalSizes.Space12,
                ),
                horizontalArrangement = Arrangement.spacedBy(TepalSizes.TileGap),
                verticalArrangement = Arrangement.spacedBy(TepalSizes.TileGap),
                modifier = Modifier
                    .fillMaxSize()
                    .dragSelect(state, selection, all, TepalSizes.PhotoGridPadding)
                    .pinchToResizeGrid(pinch, columns),
            ) {
                val wide: LazyGridItemSpanScope.() -> GridItemSpan = { GridItemSpan(maxLineSpan) }
                if (partial) {
                    item(key = "partial", span = wide) {
                        Box(Modifier.padding(horizontal = TepalSizes.PhotoGridHeaderInset)) { PartialNote() }
                    }
                }
                if (result.people.isNotEmpty()) {
                    item(key = "people", span = wide) { People(result.people, actions.onOpenPerson) }
                }
                if (result.places.isNotEmpty()) {
                    item(key = "places", span = wide) { Places(result.places, actions.onOpenPlace) }
                }
                if (result.albums.isNotEmpty()) {
                    item(key = "albums", span = wide) { Albums(result.albums, actions.onOpenAlbum) }
                }
                if (items.isNotEmpty() || described.isEmpty) item(key = "count", span = wide) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(
                            start = TepalSizes.PhotoGridHeaderInset,
                            end = TepalSizes.PhotoGridHeaderInset,
                            top = TepalSizes.Space4,
                            bottom = TepalSizes.Space4,
                        ),
                    ) {
                        Text(
                            pluralStringResource(R.plurals.search_found, items.size, items.size),
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.weight(1f).semantics {
                                heading()
                                liveRegion = LiveRegionMode.Polite
                            },
                        )
                        if (items.isNotEmpty() && !selection.active) SelectButton(selection::start)
                    }
                }
                items(items, key = { it.id }, contentType = { "tile" }) { item ->
                    PhotoTile(
                        item,
                        date(item)?.let(labels::date) ?: noDate,
                        labels.length(item.durationMillis),
                        selection,
                        { actions.onOpen(it, query) },
                        Modifier.aspectRatio(1f),
                    )
                }
                described(
                    described,
                    describeState,
                    firstButton = if (items.isEmpty() && !selection.active) ({ SelectButton(selection::start) }) else null,
                    tile = { item, modifier, large ->
                        PhotoTile(
                            item,
                            date(item)?.let(labels::date) ?: noDate,
                            labels.length(item.durationMillis),
                            selection,
                            { actions.onOpenDescribed(it, describedIds) },
                            modifier,
                            radius = if (large) TepalRadii.LargePhoto else 0.dp,
                        )
                    },
                    small = Modifier.aspectRatio(1f),
                )
            }
            FastScroller(
                state,
                labelAt = { i ->
                    // The sections above the photos have no date; near enough for a label.
                    items.getOrNull(i)?.let(::date)?.let { labels.month(YearMonth.from(it)) }
                },
            )
        }
    }
}

@Composable
private fun People(people: List<Person>, onOpen: (Long) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(TepalSizes.Space8)) {
        Box(Modifier.padding(horizontal = TepalSizes.PhotoGridHeaderInset)) {
            Heading(stringResource(R.string.search_people))
        }
        LazyRow(
            contentPadding = PaddingValues(horizontal = TepalSizes.PhotoGridHeaderInset),
            horizontalArrangement = Arrangement.spacedBy(TepalSizes.Space8),
        ) {
            items(people, key = { it.id }) { person ->
                val count = person.items.size
                Match(
                    // The name beside it says who it is.
                    picture = { FaceImage(person.face, it) },
                    name = person.name.orEmpty(),
                    detail = pluralStringResource(R.plurals.search_person_photos, count, count),
                ) { onOpen(person.id) }
            }
        }
    }
}

@Composable
private fun Places(places: List<PlaceGroup>, onOpen: (Int) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(TepalSizes.Space8)) {
        Box(Modifier.padding(horizontal = TepalSizes.PhotoGridHeaderInset)) {
            Heading(stringResource(R.string.search_places))
        }
        LazyRow(
            contentPadding = PaddingValues(horizontal = TepalSizes.PhotoGridHeaderInset),
            horizontalArrangement = Arrangement.spacedBy(TepalSizes.Space8),
        ) {
            items(places, key = { it.name.place.id }) { group ->
                Cover(group.items.first(), group.name.label, group.items.size) { onOpen(group.name.place.id) }
            }
        }
    }
}

@Composable
private fun Albums(albums: List<Album>, onOpen: (AlbumKey) -> Unit) {
    val names = remember(albums) { albums.groupingBy { it.name.lowercase() }.eachCount() }
    Column(verticalArrangement = Arrangement.spacedBy(TepalSizes.Space8)) {
        Box(Modifier.padding(horizontal = TepalSizes.PhotoGridHeaderInset)) {
            Heading(stringResource(R.string.search_albums))
        }
        LazyRow(
            contentPadding = PaddingValues(horizontal = TepalSizes.PhotoGridHeaderInset),
            horizontalArrangement = Arrangement.spacedBy(TepalSizes.Space8),
        ) {
            items(albums, key = { "${it.key.volume}/${it.key.relativePath}" }) { album ->
                // The folder tells apart albums of one name.
                val name = if (names.getValue(album.name.lowercase()) > 1) {
                    album.key.relativePath.trimEnd('/')
                } else {
                    album.name
                }
                Cover(album.cover, name, album.count) { onOpen(album.key) }
            }
        }
    }
}

/** One place or album that the words name: its newest photo, its name, how many. */
@Composable
private fun Cover(cover: MediaItem?, name: String, count: Int, onClick: () -> Unit) {
    Match(
        picture = { modifier ->
            if (cover != null) MediaThumbnail(cover, modifier.clip(RoundedCornerShape(TepalRadii.SmallTile)))
        },
        name = name,
        detail = pluralStringResource(R.plurals.photos_items, count, count),
        onClick = onClick,
    )
}

/** Something the words name: a picture, what it is called and one line about it. */
@Composable
private fun Match(picture: @Composable (Modifier) -> Unit, name: String, detail: String, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(TepalRadii.LargeTile),
        color = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(TepalSizes.Space10),
            modifier = Modifier
                .clickable(role = Role.Button, onClick = onClick)
                .padding(TepalSizes.Space8),
        ) {
            picture(Modifier.size(TepalSizes.MinTouchTarget))
            Column(Modifier.widthIn(max = TepalSizes.TileTarget * 2).padding(end = TepalSizes.Space8)) {
                Text(name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
