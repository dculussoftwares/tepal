package com.dculus.tepal.feature.swipe

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.clickable
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.dculus.tepal.R
import com.dculus.tepal.core.ui.LocalTepalPalette
import com.dculus.tepal.core.ui.MediaThumbnail
import com.dculus.tepal.core.ui.SubPageHeader
import com.dculus.tepal.core.ui.TepalRadii
import com.dculus.tepal.core.ui.TepalSizes
import com.dculus.tepal.core.ui.TepalSwipeSizes

private val tabs = listOf(R.string.swipe_by_month, R.string.swipe_whatsapp, R.string.swipe_screenshots)

private fun PileKey.tab() = when (this) {
    is PileKey.Month -> 0
    PileKey.WhatsApp -> 1
    PileKey.Screenshots -> 2
}

@Composable
internal fun PickPage(piles: List<PileRow>, actions: SwipeActions) {
    var chosen by rememberSaveable { mutableIntStateOf(0) }
    val present = piles.mapTo(sortedSetOf()) { it.key.tab() }
    val tab = if (chosen in present) chosen else present.firstOrNull() ?: 0
    val shown = piles.filter { it.key.tab() == tab }
    Column(Modifier.fillMaxSize()) {
        SubPageHeader(stringResource(R.string.swipe_title), actions.onBack)
        LazyColumn(
            contentPadding = PaddingValues(horizontal = TepalSizes.ScreenPadding, vertical = TepalSizes.Space4),
            modifier = Modifier.fillMaxSize(),
        ) {
            item {
                Text(
                    stringResource(R.string.swipe_pick_hint),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = TepalSizes.Space14),
                )
            }
            if (present.size > 1) {
                item {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(TepalSizes.Space8),
                        verticalArrangement = Arrangement.spacedBy(TepalSizes.Space8),
                        modifier = Modifier.padding(bottom = TepalSizes.Space16),
                    ) {
                        present.forEach { Chip(stringResource(tabs[it]), it == tab) { chosen = it } }
                    }
                }
            }
            if (shown.isEmpty()) {
                item { Quiet(stringResource(R.string.swipe_pick_empty)) }
            }
            // One card around all the rows, drawn row by row so that only those in view are made.
            itemsIndexed(shown, key = { _, row -> row.key.text }) { i, row ->
                val top = if (i == 0) TepalRadii.Card else 0.dp
                val bottom = if (i == shown.lastIndex) TepalRadii.Card else 0.dp
                Surface(
                    shape = RoundedCornerShape(topStart = top, topEnd = top, bottomStart = bottom, bottomEnd = bottom),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                ) {
                    Column(Modifier.clickable(role = Role.Button) { actions.onOpen(row.key) }) {
                        Line(row)
                        if (i != shown.lastIndex) {
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant,
                                modifier = Modifier.padding(horizontal = TepalSwipeSizes.RowsPadding),
                            )
                        }
                    }
                }
            }
            item { Quiet(stringResource(R.string.swipe_pick_promise)) }
        }
    }
}

@Composable
private fun Line(row: PileRow) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(TepalSizes.Space12),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = TepalSwipeSizes.RowHeight)
            .padding(horizontal = TepalSwipeSizes.RowsPadding, vertical = TepalSizes.Space8),
    ) {
        MediaThumbnail(
            row.cover,
            Modifier.size(TepalSwipeSizes.RowPicture).clip(RoundedCornerShape(TepalSwipeSizes.RowPictureRadius)),
        )
        Column(Modifier.weight(1f)) {
            Text(pileName(row.key), style = MaterialTheme.typography.titleMedium)
            Text(
                pluralStringResource(R.plurals.swipe_items, row.count, row.count, size(row.bytes)),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        val status = when (row.status) {
            PileStatus.New -> null
            PileStatus.CarryOn -> R.string.swipe_carry_on
            PileStatus.Done -> R.string.swipe_done_word
        }
        if (status != null) {
            Text(
                stringResource(status),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.secondary,
            )
        }
    }
}

@Composable
private fun Chip(text: String, selected: Boolean, onClick: () -> Unit) {
    val palette = LocalTepalPalette.current
    Surface(
        shape = CircleShape,
        color = if (selected) palette.segment else MaterialTheme.colorScheme.surfaceContainer,
        contentColor = if (selected) palette.onSegment else MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.selectable(selected, role = Role.Tab, onClick = onClick),
    ) {
        Text(
            text,
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier
                .heightIn(min = TepalSwipeSizes.ChipHeight)
                .padding(horizontal = TepalSizes.Space16, vertical = TepalSizes.Space14),
        )
    }
}

@Composable
private fun Quiet(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(TepalSizes.Space16),
    )
}
