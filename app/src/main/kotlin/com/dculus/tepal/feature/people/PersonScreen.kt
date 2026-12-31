package com.dculus.tepal.feature.people

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import com.dculus.tepal.R
import com.dculus.tepal.core.faces.Person
import com.dculus.tepal.core.media.MediaItem
import com.dculus.tepal.core.ui.ConfirmSheet
import com.dculus.tepal.core.ui.DateLabels
import com.dculus.tepal.core.ui.FaceImage
import com.dculus.tepal.core.ui.FastScroller
import com.dculus.tepal.core.ui.LoadingPage
import com.dculus.tepal.core.ui.MessageCard
import com.dculus.tepal.core.ui.MessagePage
import com.dculus.tepal.core.ui.PhotoTile
import com.dculus.tepal.core.ui.PillButton
import com.dculus.tepal.core.ui.PillButtonColors
import com.dculus.tepal.core.ui.SubPageHeader
import com.dculus.tepal.core.ui.Swap
import com.dculus.tepal.core.ui.TepalPeopleSizes
import com.dculus.tepal.core.ui.TepalSheet
import com.dculus.tepal.core.ui.TepalSizes
import com.dculus.tepal.core.ui.TepalViewerSizes
import com.dculus.tepal.core.ui.pinchToResizeGrid
import com.dculus.tepal.core.ui.rememberGridColumns
import com.dculus.tepal.core.ui.rememberPinchGridState
import com.dculus.tepal.core.ui.selection.SelectButton
import com.dculus.tepal.core.ui.selection.SelectionState
import com.dculus.tepal.core.ui.selection.SelectionTopBar
import com.dculus.tepal.core.ui.selection.dragSelect
import java.time.Instant
import java.time.ZoneId

/** What the page is doing besides showing photos. */
internal enum class PersonMode { Photos, MainPhoto, Join }

private enum class PersonSheet { None, More, Name }

/** Everything a person's page can ask for. */
internal class PersonActions(
    val onBack: () -> Unit,
    val onOpen: (MediaItem, personIds: List<Long>) -> Unit,
    val onWith: (Long?) -> Unit,
    val onRename: (String) -> Unit,
    val onJoinNamesake: (Person) -> Unit,
    val onMainPhoto: (Long) -> Unit,
    val onJoin: (Person) -> Unit,
    val onHide: () -> Unit,
)

/** The photos of one person, by month. */
@Composable
internal fun PersonScreen(ui: PersonUi, soFar: Boolean, selection: SelectionState, actions: PersonActions) {
    var mode by rememberSaveable { mutableStateOf(PersonMode.Photos) }
    var sheet by rememberSaveable { mutableStateOf(PersonSheet.None) }
    var joinWith by rememberSaveable { mutableLongStateOf(NOBODY) }
    val person = ui.person
    val items = ui.items
    // A photo that is no longer shown must not stay selected out of sight.
    LaunchedEffect(ui.ready, items) {
        if (!ui.ready) return@LaunchedEffect
        if (items.isEmpty()) selection.stop() else selection.retain(items.mapTo(HashSet()) { it.id })
    }
    // A screen reader can still ask to select while a photo is being picked; that is not what a tap does there.
    LaunchedEffect(mode, selection.active) { if (mode != PersonMode.Photos && selection.active) selection.stop() }
    BackHandler(enabled = mode != PersonMode.Photos) { mode = PersonMode.Photos }
    Column(Modifier.fillMaxSize()) {
        when (mode) {
            PersonMode.Photos -> Swap(
                showSecond = selection.active,
                first = {
                    Header(ui, actions.onBack, selection) { sheet = PersonSheet.More }
                },
                second = { SelectionTopBar(items, selection) },
            )
            PersonMode.MainPhoto -> SubPageHeader(
                title = stringResource(R.string.people_main_photo),
                subtitle = stringResource(R.string.people_main_photo_tap),
                onBack = { mode = PersonMode.Photos },
            )
            PersonMode.Join -> SubPageHeader(
                title = stringResource(R.string.people_join),
                subtitle = person?.name,
                onBack = { mode = PersonMode.Photos },
            )
        }
        when {
            !ui.ready -> LoadingPage(text = stringResource(R.string.people_loading))
            person == null -> MessagePage {
                MessageCard(
                    R.drawable.ic_people_person,
                    stringResource(R.string.people_empty_title),
                    stringResource(R.string.people_empty_body),
                )
            }
            mode == PersonMode.Join -> Others(ui.others) { joinWith = it.id }
            else -> Photos(ui, person, selection, mode, actions, onAddName = { sheet = PersonSheet.Name }) {
                actions.onMainPhoto(it.id)
                mode = PersonMode.Photos
            }
        }
    }

    if (person == null) return
    when (sheet) {
        PersonSheet.None -> Unit
        PersonSheet.More -> MoreSheet(
            person,
            onDismiss = { sheet = PersonSheet.None },
            onName = { sheet = PersonSheet.Name },
            onMainPhoto = {
                sheet = PersonSheet.None
                selection.stop()
                mode = PersonMode.MainPhoto
            },
            onJoin = {
                sheet = PersonSheet.None
                selection.stop()
                mode = PersonMode.Join
            },
            onHide = {
                sheet = PersonSheet.None
                actions.onHide()
            },
        )
        PersonSheet.Name -> NameSheet(
            person,
            ui.everyone,
            soFar,
            onSave = actions.onRename,
            onJoin = actions.onJoinNamesake,
            onDismiss = { sheet = PersonSheet.None },
        )
    }
    val other = ui.others.firstOrNull { it.id == joinWith }
    if (other != null) {
        val name = person.name ?: other.name
        ConfirmSheet(
            title = stringResource(R.string.people_join_title),
            message = name?.let { stringResource(R.string.people_join_body, it) }
                ?: stringResource(R.string.people_join_body_unnamed),
            confirm = stringResource(R.string.people_join_confirm),
            cancel = stringResource(R.string.people_cancel),
            onConfirm = {
                joinWith = NOBODY
                mode = PersonMode.Photos
                actions.onJoin(other)
            },
            onDismiss = { joinWith = NOBODY },
        )
    }
}

private const val NOBODY = Long.MIN_VALUE

@Composable
private fun Header(ui: PersonUi, onBack: () -> Unit, selection: SelectionState, onMore: () -> Unit) {
    val person = ui.person
    val name = person?.name
    SubPageHeader(
        title = if (person == null) {
            stringResource(R.string.people_title)
        } else {
            name ?: stringResource(R.string.people_no_name_yet)
        },
        subtitle = person?.let { subtitle(it.items.size, ui.firstYear, ui.lastYear) },
        onBack = onBack,
    ) {
        if (person != null) {
            SelectButton(selection::start)
            IconButton(onClick = onMore, modifier = Modifier.size(TepalSizes.MinTouchTarget)) {
                Icon(
                    painterResource(R.drawable.ic_viewer_more),
                    contentDescription = name?.let { stringResource(R.string.people_more_for, it) }
                        ?: stringResource(R.string.people_more),
                )
            }
        }
    }
}

@Composable
private fun subtitle(count: Int, first: Int?, last: Int?): String {
    val photos = photoCount(count)
    if (first == null || last == null) return photos
    val labels = labels()
    val years = if (first == last) {
        labels.year(first)
    } else {
        stringResource(R.string.people_years, labels.year(first), labels.year(last))
    }
    return stringResource(R.string.people_person_subtitle, photos, years)
}

@Composable
private fun labels(): DateLabels {
    val locale = LocalConfiguration.current.locales[0]
    return remember(locale) { DateLabels(locale) }
}

@Composable
private fun Photos(
    ui: PersonUi,
    person: Person,
    selection: SelectionState,
    mode: PersonMode,
    actions: PersonActions,
    onAddName: () -> Unit,
    onPickMain: (MediaItem) -> Unit,
) {
    val state = rememberLazyGridState()
    val labels = labels()
    val zone = remember { ZoneId.systemDefault() }
    val noDate = stringResource(R.string.people_no_date)
    val pinch = rememberPinchGridState()
    val latest by rememberUpdatedState(ui)
    val open: (MediaItem) -> Unit = remember(mode, actions) {
        if (mode == PersonMode.MainPhoto) {
            onPickMain
        } else {
            { item -> actions.onOpen(item, listOfNotNull(latest.personId, latest.withId)) }
        }
    }
    // The face and the chips come before the first month.
    val above = 1
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val columns = rememberGridColumns(maxWidth)
        Box(Modifier.fillMaxSize()) {
            LazyVerticalGrid(
                columns = GridCells.Fixed(columns.count),
                state = state,
                contentPadding = PaddingValues(
                    start = TepalSizes.PhotoGridPadding,
                    end = TepalSizes.PhotoGridPadding,
                    // Room to bring the last photos above the undo bar.
                    bottom = TepalSizes.MessageCardTop,
                ),
                horizontalArrangement = Arrangement.spacedBy(TepalSizes.TileGap),
                verticalArrangement = Arrangement.spacedBy(TepalSizes.TileGap),
                modifier = Modifier
                    .fillMaxSize()
                    .then(
                        if (mode == PersonMode.Photos) {
                            Modifier.dragSelect(state, selection, ui.items, TepalSizes.PhotoGridPadding)
                        } else {
                            Modifier
                        },
                    )
                    .pinchToResizeGrid(pinch, columns),
            ) {
                item(key = "face", span = { GridItemSpan(maxLineSpan) }, contentType = "face") {
                    FaceAndChips(ui, person, actions.onWith, onAddName)
                }
                items(
                    ui.rows,
                    key = { row ->
                        when (row) {
                            is PersonRow.Month -> "month of ${row.firstId}"
                            is PersonRow.Photo -> row.item.id
                        }
                    },
                    span = { GridItemSpan(if (it is PersonRow.Month) maxLineSpan else 1) },
                    contentType = { if (it is PersonRow.Month) "month" else "tile" },
                ) { row ->
                    when (row) {
                        is PersonRow.Month -> SectionHeader(
                            row.month?.let(labels::month) ?: noDate,
                            Modifier.padding(horizontal = TepalSizes.PhotoGridHeaderInset),
                        ) {
                            if (selection.active && row === ui.rows.first()) {
                                Text(
                                    stringResource(R.string.people_tap_select),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        is PersonRow.Photo -> {
                            val item = row.item
                            val date = item.takenAtMillis.takeIf { it > 0 }
                                ?.let { Instant.ofEpochMilli(it).atZone(zone).toLocalDate() }
                            PhotoTile(
                                item,
                                date?.let(labels::date) ?: noDate,
                                labels.length(item.durationMillis),
                                selection,
                                open,
                                Modifier.aspectRatio(1f),
                            )
                        }
                    }
                }
            }
            FastScroller(state, labelAt = { i -> ui.rows.getOrNull(i - above)?.month?.let(labels::month) })
        }
    }
}

@Composable
private fun FaceAndChips(ui: PersonUi, person: Person, onWith: (Long?) -> Unit, onAddName: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.fillMaxWidth().padding(top = TepalSizes.Space4),
    ) {
        val name = person.name
        val description = name ?: stringResource(R.string.people_no_name_yet)
        FaceImage(
            person.face,
            Modifier.size(TepalPeopleSizes.PageFace).semantics { contentDescription = description },
        )
        if (name == null) {
            PillButton(
                stringResource(R.string.people_add_name),
                onAddName,
                Modifier.padding(top = TepalSizes.Space12),
                icon = R.drawable.ic_people_name,
            )
        }
        if (ui.chips.isNotEmpty()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(TepalSizes.Space8, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(TepalSizes.Space8),
                modifier = Modifier.fillMaxWidth().padding(
                    top = TepalSizes.Space14,
                    start = TepalSizes.Space16,
                    end = TepalSizes.Space16,
                ),
            ) {
                Chip(stringResource(R.string.people_all), ui.withId == null) { onWith(null) }
                ui.chips.forEach { other ->
                    Chip(stringResource(R.string.people_with, other.name.orEmpty()), ui.withId == other.id) {
                        onWith(other.id)
                    }
                }
            }
        }
    }
}

@Composable
private fun Chip(text: String, chosen: Boolean, onClick: () -> Unit) {
    PillButton(
        text = text,
        onClick = onClick,
        minHeight = TepalPeopleSizes.ChipHeight,
        textSize = TepalPeopleSizes.TileText,
        colors = with(MaterialTheme.colorScheme) {
            if (chosen) {
                PillButtonColors.of(onPrimary, container = primary)
            } else {
                PillButtonColors.of(onSurface, container = surfaceContainer)
            }
        },
        modifier = Modifier.semantics {
            role = Role.Tab
            selected = chosen
        },
    )
}

/** Everyone else, to pick who is the same person. */
@Composable
private fun Others(others: List<Person>, onPick: (Person) -> Unit) {
    if (others.isEmpty()) {
        MessagePage {
            MessageCard(
                R.drawable.ic_people_join,
                stringResource(R.string.people_join_nobody_title),
                stringResource(R.string.people_join_nobody_body),
            )
        }
        return
    }
    LazyColumn(
        contentPadding = PaddingValues(horizontal = TepalSizes.ScreenPadding, vertical = TepalSizes.Space8),
        modifier = Modifier.fillMaxSize(),
    ) {
        items(others, key = { it.id }) { other ->
            val count = photoCount(other.items.size)
            PeopleRow(
                title = other.name ?: stringResource(R.string.people_no_name),
                hint = count,
                onClick = { onPick(other) },
                start = { FaceImage(other.face, Modifier.size(TepalPeopleSizes.ListFace)) },
            )
            RowLine()
        }
    }
}

@Composable
private fun MoreSheet(
    person: Person,
    onDismiss: () -> Unit,
    onName: () -> Unit,
    onMainPhoto: () -> Unit,
    onJoin: () -> Unit,
    onHide: () -> Unit,
) {
    val name = person.name
    TepalSheet(onDismiss) {
        Text(
            name ?: stringResource(R.string.people_no_name_yet),
            style = MaterialTheme.typography.titleLarge.copy(
                fontSize = TepalViewerSizes.SheetTitleText,
                lineHeight = TepalViewerSizes.SheetTitleLineHeight,
            ),
            modifier = Modifier.semantics { heading() },
        )
        PeopleRow(
            title = stringResource(if (name == null) R.string.people_add_name else R.string.people_change_name),
            hint = name,
            onClick = onName,
            start = { IconCircle(R.drawable.ic_people_name) },
            modifier = Modifier.padding(top = TepalSizes.Space8),
        )
        RowLine()
        PeopleRow(
            title = stringResource(R.string.people_main_photo),
            hint = stringResource(R.string.people_main_photo_hint),
            onClick = onMainPhoto,
            start = { IconCircle(R.drawable.ic_viewer_image) },
        )
        RowLine()
        PeopleRow(
            title = stringResource(R.string.people_join),
            hint = stringResource(R.string.people_join_hint),
            onClick = onJoin,
            start = { IconCircle(R.drawable.ic_people_join) },
        )
        RowLine()
        PeopleRow(
            title = stringResource(R.string.people_hide),
            hint = stringResource(R.string.people_hide_hint),
            onClick = onHide,
            start = { IconCircle(R.drawable.ic_people_hide) },
        )
        PillButton(
            stringResource(R.string.people_close),
            onDismiss,
            Modifier.fillMaxWidth().padding(top = TepalViewerSizes.SheetButtonGap),
        )
    }
}

