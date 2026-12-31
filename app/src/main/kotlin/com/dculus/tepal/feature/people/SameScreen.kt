package com.dculus.tepal.feature.people

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import com.dculus.tepal.R
import com.dculus.tepal.core.faces.Person
import com.dculus.tepal.core.faces.SamePair
import com.dculus.tepal.core.ui.FaceImage
import com.dculus.tepal.core.ui.MediaThumbnail
import com.dculus.tepal.core.ui.MessageCard
import com.dculus.tepal.core.ui.PillButton
import com.dculus.tepal.core.ui.PillButtonColors
import com.dculus.tepal.core.ui.TepalPeopleSizes
import com.dculus.tepal.core.ui.TepalRadii
import com.dculus.tepal.core.ui.TepalSelectionSizes
import com.dculus.tepal.core.ui.TepalSizes

/** "Same person?": one pair at a time. A null [pair] means there is nothing left to ask. */
@Composable
internal fun SameScreen(
    pair: SamePair?,
    position: Int,
    total: Int,
    busy: Boolean,
    onClose: () -> Unit,
    onYes: (SamePair) -> Unit,
    onNo: (SamePair) -> Unit,
    onSkip: (SamePair) -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().padding(
                start = TepalSelectionSizes.HeaderStart,
                top = TepalSizes.TitlePaddingTop,
                end = TepalSizes.TitlePaddingEnd,
                bottom = TepalSizes.TitlePaddingBottom,
            ),
        ) {
            IconButton(onClick = onClose) {
                Icon(painterResource(R.drawable.ic_select_close), stringResource(R.string.people_same_stop))
            }
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(R.string.people_same),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.semantics { heading() },
                )
                if (pair != null) {
                    Text(
                        stringResource(R.string.people_same_of, position, total),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    )
                }
            }
        }
        // The answers scroll with the rest, so large text and a phone on its side hide nothing.
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = TepalSizes.ScreenPadding, vertical = TepalSizes.Space8),
        ) {
            Column(Modifier.widthIn(max = TepalSizes.ContentMaxWidth)) {
                if (pair == null) {
                    MessageCard(
                        R.drawable.ic_people_join,
                        stringResource(R.string.people_same_done_title),
                        stringResource(R.string.people_same_done_body),
                    ) {
                        PillButton(stringResource(R.string.people_same_done_back), onClose, Modifier.fillMaxWidth())
                    }
                } else {
                    PairCard(pair)
                    Answers(pair, busy, onYes, onNo, onSkip)
                }
            }
        }
    }
}

@Composable
private fun PairCard(pair: SamePair) {
    Surface(
        shape = RoundedCornerShape(TepalRadii.Card),
        color = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(TepalSizes.Space20)) {
            Row(horizontalArrangement = Arrangement.spacedBy(TepalSizes.Space14)) {
                Half(pair.first, Modifier.weight(1f))
                Half(pair.second, Modifier.weight(1f))
            }
            Text(
                stringResource(R.string.people_same_second),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = TepalSizes.Space20, bottom = TepalSizes.Space8),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(TepalPeopleSizes.PairThumbGap)) {
                val items = pair.second.items.take(TepalPeopleSizes.PAIR_THUMBS)
                items.forEach {
                    MediaThumbnail(
                        it,
                        Modifier
                            .weight(1f)
                            .height(TepalPeopleSizes.PairThumbHeight)
                            .clip(RoundedCornerShape(TepalRadii.PhotoTile)),
                    )
                }
                repeat(TepalPeopleSizes.PAIR_THUMBS - items.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun Half(person: Person, modifier: Modifier) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier.semantics(mergeDescendants = true) {},
    ) {
        FaceImage(person.face, Modifier.fillMaxWidth().aspectRatio(1f))
        Text(
            person.name ?: stringResource(R.string.people_no_name),
            style = MaterialTheme.typography.titleMedium.copy(fontSize = TepalPeopleSizes.SectionText),
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = TepalSizes.Space10),
        )
        Text(
            photoCount(person.items.size),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun Answers(
    pair: SamePair,
    busy: Boolean,
    onYes: (SamePair) -> Unit,
    onNo: (SamePair) -> Unit,
    onSkip: (SamePair) -> Unit,
) {
    val name = pair.first.name
    Text(
        name?.let { stringResource(R.string.people_same_explain, it) }
            ?: stringResource(R.string.people_same_explain_unnamed),
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(
            start = TepalSizes.Space4,
            end = TepalSizes.Space4,
            top = TepalSizes.Space16,
            bottom = TepalSizes.Space24,
        ),
    )
    Row(horizontalArrangement = Arrangement.spacedBy(TepalSizes.Space10), modifier = Modifier.fillMaxWidth()) {
        PillButton(
            stringResource(R.string.people_same_no),
            { onNo(pair) },
            Modifier.weight(1f),
            colors = PillButtonColors.of(
                MaterialTheme.colorScheme.onSurface,
                container = MaterialTheme.colorScheme.surfaceContainer,
            ),
        )
        PillButton(
            stringResource(R.string.people_same_yes),
            { if (!busy) onYes(pair) },
            Modifier.weight(1.6f),
        )
    }
    TextButton(
        onClick = { onSkip(pair) },
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = TepalSizes.Space4)
            .heightIn(min = TepalSizes.MinTouchTarget),
    ) {
        Text(
            stringResource(R.string.people_same_skip),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.secondary,
        )
    }
    // Room for the undo bar, so it covers none of the answers.
    Spacer(Modifier.height(TepalSizes.MessageCardTop))
}
