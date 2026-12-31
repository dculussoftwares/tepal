package com.dculus.tepal.feature.cleanup

import android.text.format.Formatter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridItemSpanScope
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dculus.tepal.R
import com.dculus.tepal.core.media.MediaItem
import com.dculus.tepal.core.ui.DateLabels
import com.dculus.tepal.core.ui.LoadingPage
import com.dculus.tepal.core.ui.MessageCard
import com.dculus.tepal.core.ui.MessagePage
import com.dculus.tepal.core.ui.PillButton
import com.dculus.tepal.core.ui.SubPageHeader
import androidx.compose.ui.unit.dp
import com.dculus.tepal.core.ui.TepalSizes
import com.dculus.tepal.core.ui.pinchToResizeGrid
import com.dculus.tepal.core.ui.rememberGridColumns
import com.dculus.tepal.core.ui.rememberPinchGridState
import com.dculus.tepal.core.ui.selection.SelectionState
import com.dculus.tepal.core.ui.selection.SelectionTextButton
import com.dculus.tepal.core.ui.selection.SelectionTopBar
import java.time.Instant
import java.time.ZoneId

/** How many to each side the viewer can swipe through from a long section. */
private const val VIEW_REACH = 200

@Composable
internal fun CleanUpScreen(
    viewModel: CleanUpViewModel,
    selection: SelectionState,
    onBack: () -> Unit,
    onView: (ids: List<Long>, id: Long) -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    CleanUpContent(state, selection, onBack, onView, viewModel::retry)
}

@Composable
internal fun CleanUpContent(
    state: CleanUpState,
    selection: SelectionState,
    onBack: () -> Unit,
    onView: (ids: List<Long>, id: Long) -> Unit,
    onRetry: () -> Unit,
) {
    val content = state as? CleanUpState.Content
    // Nothing selected is not selecting: the bar over an empty selection would offer to select everything.
    LaunchedEffect(selection.active, selection.count) {
        if (selection.active && selection.count == 0) selection.stop()
    }
    // What is no longer listed must not stay selected out of sight.
    LaunchedEffect(content?.findings) {
        if (content == null) return@LaunchedEffect
        val findings = content.findings
        val listed = (findings.groups.flatten() + findings.screenshots + findings.videos).mapTo(HashSet()) { it.id }
        selection.retain(listed)
    }
    Column(Modifier.fillMaxSize()) {
        if (selection.active && selection.count > 0) {
            val bytes by remember(content, selection) {
                derivedStateOf { selection.ids.sumOf { content?.items?.get(it)?.sizeBytes ?: 0L } }
            }
            SelectionTopBar(
                count = selection.count,
                totalBytes = bytes,
                onClose = selection::stop,
                onSelectAll = {},
                onClear = selection::stop,
            )
        } else {
            SubPageHeader(stringResource(R.string.cleanup_title), onBack)
        }
        when (state) {
            CleanUpState.Loading -> LoadingPage()
            CleanUpState.NoAccess -> MessagePage {
                MessageCard(
                    R.drawable.ic_lock,
                    stringResource(R.string.photos_no_access_title),
                    stringResource(R.string.photos_no_access_ask),
                )
            }
            CleanUpState.Failed -> MessagePage {
                MessageCard(
                    R.drawable.ic_broken,
                    stringResource(R.string.photos_failed_title),
                    stringResource(R.string.photos_failed_body),
                ) {
                    PillButton(
                        stringResource(R.string.photos_try_again),
                        onRetry,
                        Modifier.fillMaxWidth(),
                    )
                }
            }
            is CleanUpState.Content -> Results(state, selection, onView)
        }
    }
}

@Composable
private fun Results(
    content: CleanUpState.Content,
    selection: SelectionState,
    onView: (ids: List<Long>, id: Long) -> Unit,
) {
    val findings = content.findings
    val margin = Modifier.padding(horizontal = TepalSizes.ScreenPadding, vertical = TepalSizes.Space4)
    // Above the list, so that it is seen wherever the list has been scrolled to.
    val emptied by remember(findings, selection) {
        derivedStateOf { emptiedGroups(findings.groups, selection.ids) }
    }
    if (emptied > 0) {
        Text(
            pluralStringResource(R.plurals.cleanup_no_copy_left, emptied, emptied),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.error,
            modifier = margin.semantics { liveRegion = LiveRegionMode.Polite },
        )
    }
    if (content.reading) {
        Text(
            stringResource(R.string.cleanup_reading, content.read, content.toRead),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = margin,
        )
        LinearProgressIndicator(
            progress = { content.read.toFloat() / content.toRead },
            color = MaterialTheme.colorScheme.secondary,
            modifier = margin.fillMaxWidth(),
        )
    }
    if (content.partial) {
        Text(
            stringResource(R.string.cleanup_partial),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = margin,
        )
    }
    if (!content.canProveCopies) {
        Text(
            stringResource(R.string.cleanup_no_location),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = margin,
        )
    }
    if (findings.isEmpty) {
        if (!content.reading) {
            MessagePage {
                MessageCard(
                    R.drawable.ic_check,
                    stringResource(R.string.cleanup_empty_title),
                    stringResource(R.string.cleanup_empty_body),
                )
            }
        }
        return
    }
    val locale = LocalConfiguration.current.locales[0]
    val labels = remember(locale) { DateLabels(locale) }
    val pinch = rememberPinchGridState()
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // Never smaller than the target size: the circle in the corner would cover the middle of the picture.
        val columns = rememberGridColumns(maxWidth, defaultMin = 2, minTileSize = 72.dp, maxCap = 6)
        val list = Listing(content, selection, labels, onView)
        val scroll = rememberLazyGridState()
        // Groups found later go above what is shown: whoever has not scrolled stays at the top and sees them.
        SideEffect {
            if (scroll.firstVisibleItemIndex == 0 && scroll.firstVisibleItemScrollOffset == 0) {
                scroll.requestScrollToItem(0)
            }
        }
        LazyVerticalGrid(
            state = scroll,
            columns = GridCells.Fixed(columns.count),
            contentPadding = PaddingValues(
                start = TepalSizes.PhotoGridPadding,
                end = TepalSizes.PhotoGridPadding,
                bottom = TepalSizes.Space12,
            ),
            horizontalArrangement = Arrangement.spacedBy(TepalSizes.TileGap),
            verticalArrangement = Arrangement.spacedBy(TepalSizes.TileGap),
            modifier = Modifier
                .fillMaxSize()
                .pinchToResizeGrid(pinch, columns),
        ) {
            val exact = Words(R.string.cleanup_exact, R.string.cleanup_exact_body, R.plurals.cleanup_copies)
            val alike = Words(R.string.cleanup_alike, R.string.cleanup_alike_body, R.plurals.cleanup_similar)
            groups("exact", findings.exact, exact, list)
            groups("alike", findings.lookAlikes, alike, list)
            section("shot", findings.screenshots, R.string.cleanup_screenshots, R.string.cleanup_screenshots_body, list)
            section("video", findings.videos, R.string.cleanup_videos, R.string.cleanup_videos_body, list)
        }
    }
}

private class Words(val title: Int, val body: Int, val count: Int)

private class Listing(
    val content: CleanUpState.Content,
    val selection: SelectionState,
    val labels: DateLabels,
    val onView: (ids: List<Long>, id: Long) -> Unit,
)

private val full: LazyGridItemSpanScope.() -> GridItemSpan =
    { GridItemSpan(maxLineSpan) }

private fun LazyGridScope.title(key: String, title: Int, body: Int) {
    item(key = "$key-title", span = full, contentType = "title") {
        Column(
            Modifier.padding(
                start = TepalSizes.PhotoGridHeaderInset,
                end = TepalSizes.PhotoGridHeaderInset,
                top = TepalSizes.Space12,
                bottom = TepalSizes.Space4,
            ),
        ) {
            Text(
                stringResource(title),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                stringResource(body),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** A section of groups, each of which should keep one. */
private fun LazyGridScope.groups(key: String, groups: List<List<Shot>>, words: Words, list: Listing) {
    if (groups.isEmpty()) return
    title(key, words.title, words.body)
    for (group in groups) {
        item(key = "$key-group-${group.first().id}", span = full, contentType = "group") {
            GroupHeader(group, words.count, list)
        }
        val ids = group.map { it.id }
        items(group, key = { "$key-${it.id}" }, contentType = { "tile" }) { shot ->
            Tile(shot, best = shot.id == ids.first(), ids, list)
        }
    }
}

/** A section with nothing to keep one of, so it has no button for many at once. */
private fun LazyGridScope.section(key: String, shots: List<Shot>, title: Int, body: Int, list: Listing) {
    if (shots.isEmpty()) return
    title(key, title, body)
    itemsIndexed(shots, key = { _, shot -> "$key-${shot.id}" }, contentType = { _, _ -> "tile" }) { at, shot ->
        val around = remember(at, shots) {
            shots.subList((at - VIEW_REACH).coerceAtLeast(0), (at + VIEW_REACH).coerceAtMost(shots.size)).map { it.id }
        }
        Tile(shot, best = false, around, list)
    }
}

@Composable
private fun GroupHeader(group: List<Shot>, count: Int, list: Listing) {
    val context = LocalContext.current
    val size = Formatter.formatShortFileSize(context, group.sumOf { it.sizeBytes })
    val name = pluralStringResource(count, group.size, group.size)
    val date = dateOf(list.content.items[group.first().id], list.labels)
    val action = stringResource(R.string.cleanup_all_but_best_of, name, date)
    Column(
        Modifier
            .fillMaxWidth()
            .padding(
                start = TepalSizes.PhotoGridHeaderInset,
                end = TepalSizes.PhotoGridHeaderInset,
                top = TepalSizes.Space4,
                bottom = TepalSizes.Space4,
            ),
    ) {
        Text(
            stringResource(R.string.cleanup_group, name, size),
            style = MaterialTheme.typography.titleSmall,
        )
        SelectionTextButton(
            stringResource(R.string.cleanup_all_but_best),
            {
                val chosen = selectAllButBest(group, list.content.findings.groups, list.selection.ids)
                list.selection.add(emptyList())
                list.selection.replace(chosen)
            },
            Modifier.semantics { contentDescription = action },
        )
    }
}

@Composable
private fun Tile(shot: Shot, best: Boolean, viewIds: List<Long>, list: Listing) {
    val item = list.content.items[shot.id] ?: return
    CleanUpTile(
        item = item,
        best = best,
        date = dateOf(item, list.labels),
        length = list.labels.length(item.durationMillis),
        selection = list.selection,
        onView = { list.onView(viewIds, shot.id) },
    )
}

@Composable
private fun dateOf(item: MediaItem?, labels: DateLabels): String {
    val millis = item?.takenAtMillis ?: 0
    if (millis <= 0) return stringResource(R.string.photos_no_date)
    return labels.date(Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalDate())
}
