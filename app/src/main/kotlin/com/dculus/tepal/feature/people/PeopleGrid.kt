package com.dculus.tepal.feature.people

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.dculus.tepal.R
import com.dculus.tepal.core.faces.FaceIndex
import com.dculus.tepal.core.faces.FacesState
import com.dculus.tepal.core.faces.Person
import com.dculus.tepal.core.faces.SamePair
import com.dculus.tepal.core.ui.FaceImage
import com.dculus.tepal.core.ui.MessageCard
import com.dculus.tepal.core.ui.PillButton
import com.dculus.tepal.core.ui.SubPageHeader
import com.dculus.tepal.core.ui.TepalPeopleSizes
import com.dculus.tepal.core.ui.TepalRadii
import com.dculus.tepal.core.ui.TepalSizes
import com.dculus.tepal.core.ui.selection.LARGE_TEXT

/** Everyone who has been found: the named ones first, then the ones still to name. */
@Composable
internal fun PeopleGrid(
    state: FacesState.On,
    index: FaceIndex,
    pairs: List<SamePair>,
    partial: Boolean,
    onBack: () -> Unit,
    onSettings: () -> Unit,
    onProgress: () -> Unit,
    onCheck: () -> Unit,
    onPerson: (Person) -> Unit,
) {
    val named = remember(index) { index.named }
    val unnamed = remember(index) { index.unnamed }
    val done = state.activity == FacesState.On.Activity.Done
    Column(Modifier.fillMaxSize()) {
        SubPageHeader(
            title = stringResource(R.string.people_title),
            subtitle = counts(named.size, unnamed.size),
            onBack = onBack,
        ) { SettingsGear(onSettings) }
        LazyVerticalGrid(
            columns = GridCells.Adaptive(tileWidth()),
            contentPadding = PaddingValues(
                start = TepalSizes.ScreenPadding,
                end = TepalSizes.ScreenPadding,
                top = TepalSizes.Space8,
                bottom = TepalSizes.Space24,
            ),
            horizontalArrangement = Arrangement.spacedBy(TepalSizes.Space10),
            modifier = Modifier.fillMaxSize(),
        ) {
            if (!done) {
                card("progress") { ProgressLink(state, onProgress) }
            }
            if (partial) card("partial") { PartialNote() }
            if (pairs.isNotEmpty()) {
                card("same") { SameCard(pairs, onCheck) }
            }
            if (index.people.isEmpty()) {
                card("none") { Nobody(done, index.hidden.isNotEmpty()) }
            }
            section("named", R.string.people_named, named, onPerson)
            section("unnamed", R.string.people_unnamed, unnamed, onPerson)
        }
    }
}

private fun LazyGridScope.wide(key: String, content: @Composable () -> Unit) =
    item(key = key, span = { GridItemSpan(maxLineSpan) }, contentType = key) { content() }

/** A card at the top, with the room under it. */
private fun LazyGridScope.card(key: String, content: @Composable () -> Unit) =
    wide(key) { Box(Modifier.padding(bottom = TepalPeopleSizes.TileRowGap)) { content() } }

private fun LazyGridScope.section(key: String, title: Int, people: List<Person>, onPerson: (Person) -> Unit) {
    if (people.isEmpty()) return
    wide(key) { SectionHeader(stringResource(title), top = 0.dp) }
    items(people, key = { it.id }, contentType = { "person" }) { person ->
        PersonTile(person, { onPerson(person) }, Modifier.padding(bottom = TepalPeopleSizes.TileRowGap))
    }
}

/** "6 named, 3 without a name", leaving out whichever there is none of. */
@Composable
private fun counts(named: Int, unnamed: Int): String? {
    val first = if (named > 0) pluralStringResource(R.plurals.people_named_count, named, named) else null
    val second = if (unnamed > 0) pluralStringResource(R.plurals.people_unnamed_count, unnamed, unnamed) else null
    return if (first != null && second != null) {
        stringResource(R.string.people_counts, first, second)
    } else {
        first ?: second
    }
}

@Composable
private fun ProgressLink(state: FacesState.On, onClick: () -> Unit) {
    PeopleCard {
        PeopleRow(
            title = state.activity.words(),
            hint = stringResource(R.string.people_checked_value, state.checked, state.total),
            onClick = onClick,
            end = {
                Text(
                    stringResource(R.string.people_progress_link),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.secondary,
                )
            },
        )
    }
}

@Composable
private fun SameCard(pairs: List<SamePair>, onCheck: () -> Unit) {
    val pair = pairs.first()
    Surface(
        shape = RoundedCornerShape(TepalRadii.Card),
        color = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.fillMaxWidth(),
    ) {
        // With large text the button goes under the words, which would otherwise break into a narrow column.
        val stacked = LocalDensity.current.fontScale >= LARGE_TEXT
        Column(
            Modifier.padding(
                start = TepalSizes.Space16,
                end = TepalSizes.Space14,
                top = TepalSizes.Space12,
                bottom = TepalSizes.Space12,
            ),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(TepalSizes.Space12),
            ) {
                TwoFaces(pair)
                Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}) {
                    Text(stringResource(R.string.people_same), style = MaterialTheme.typography.labelLarge)
                    Text(
                        stringResource(R.string.people_same_count, pairs.size),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (!stacked) PillButton(stringResource(R.string.people_same_check), onCheck)
            }
            if (stacked) {
                PillButton(
                    stringResource(R.string.people_same_check),
                    onCheck,
                    Modifier.fillMaxWidth().padding(top = TepalSizes.Space8),
                )
            }
        }
    }
}

@Composable
private fun TwoFaces(pair: SamePair) {
    Box(Modifier.width(TepalPeopleSizes.CardFace * 2 - TepalPeopleSizes.CardFaceOverlap)) {
        FaceImage(pair.first.face, Modifier.size(TepalPeopleSizes.CardFace))
        FaceImage(
            pair.second.face,
            Modifier
                .offset(x = TepalPeopleSizes.CardFace - TepalPeopleSizes.CardFaceOverlap)
                .size(TepalPeopleSizes.CardFace)
                .border(TepalPeopleSizes.CardFaceRing, MaterialTheme.colorScheme.surfaceContainer, CircleShape),
        )
    }
}

@Composable
private fun Nobody(done: Boolean, someHidden: Boolean) {
    val (title, body) = when {
        someHidden -> R.string.people_all_hidden_title to R.string.people_all_hidden_body
        done -> R.string.people_none_title to R.string.people_none_body
        else -> R.string.people_none_yet_title to R.string.people_none_yet_body
    }
    MessageCard(R.drawable.ic_people_person, stringResource(title), stringResource(body))
}
