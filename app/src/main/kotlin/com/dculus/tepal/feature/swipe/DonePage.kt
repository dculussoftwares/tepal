package com.dculus.tepal.feature.swipe

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import com.dculus.tepal.R
import com.dculus.tepal.core.ui.LocalTepalPalette
import com.dculus.tepal.core.ui.PillButton
import com.dculus.tepal.core.ui.PillButtonColors
import com.dculus.tepal.core.ui.SystemBarIcons
import com.dculus.tepal.core.ui.TepalRadii
import com.dculus.tepal.core.ui.TepalSizes
import com.dculus.tepal.core.ui.TepalSwipeSizes

@Composable
internal fun DonePage(pile: PileView, cleaned: Cleaned, asking: Boolean, actions: SwipeActions) {
    val palette = LocalTepalPalette.current
    // The page is the hero colour, which is dark in every look.
    SystemBarIcons(darkStatus = false, darkNavigation = false)
    BoxWithConstraints(Modifier.fillMaxSize().background(palette.hero).safeDrawingPadding()) {
        val room = maxHeight
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        ) {
            // At least as tall as the screen, so the question sits at the bottom.
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth().widthIn(max = TepalSizes.ContentMaxWidth).heightIn(min = room),
            ) {
                Summary(pile, cleaned, asking, actions)
                if (cleaned.askRating) RatingCard(actions) else Spacer(Modifier)
            }
        }
    }
}

@Composable
private fun Summary(pile: PileView, cleaned: Cleaned, asking: Boolean, actions: SwipeActions) {
    val palette = LocalTepalPalette.current
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = TepalSizes.Space20)
            .padding(top = TepalSwipeSizes.DoneTop, bottom = TepalSizes.Space16),
    ) {
        Box(
            Modifier.size(TepalSwipeSizes.DoneMark).background(palette.heroButton, CircleShape),
            Alignment.Center,
        ) {
            Icon(
                painterResource(R.drawable.ic_check),
                contentDescription = null,
                tint = palette.onHeroButton,
                modifier = Modifier.size(TepalSwipeSizes.DoneMarkIcon),
            )
        }
        val through = pile.cards.isEmpty() && pile.marked.isEmpty()
        Text(
            when {
                !through -> stringResource(R.string.swipe_moved)
                pile.key is PileKey.Month -> stringResource(R.string.swipe_month_done, shortPileName(pile.key))
                else -> stringResource(R.string.swipe_pile_done)
            },
            style = MaterialTheme.typography.titleLarge,
            color = palette.onHero,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = TepalSizes.Space20).semantics { heading() },
        )
        Text(
            size(cleaned.bytes),
            style = MaterialTheme.typography.displayLarge,
            color = palette.onHero,
            maxLines = 1,
            autoSize = TextAutoSize.StepBased(
                minFontSize = TepalSwipeSizes.DoneNumberMin,
                maxFontSize = TepalSwipeSizes.DoneNumber,
            ),
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        val words = if (cleaned.photosOnly) R.plurals.swipe_done_photos else R.plurals.swipe_done_items
        Text(
            pluralStringResource(words, cleaned.count, cleaned.count),
            style = MaterialTheme.typography.titleMedium,
            color = palette.onHero,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = TepalSwipeSizes.DoneTextWidth),
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(TepalSizes.Space10),
            verticalArrangement = Arrangement.spacedBy(TepalSizes.Space10),
            modifier = Modifier.fillMaxWidth().padding(top = TepalSizes.Space28),
        ) {
            PillButton(
                stringResource(R.string.swipe_undo),
                actions.onUndoBin,
                Modifier.weight(1f),
                icon = R.drawable.ic_undo,
                colors = PillButtonColors.textOnHero(),
                border = BorderStroke(TepalSwipeSizes.DoneButtonStroke, palette.onHero),
                enabled = !asking,
            )
            PillButton(
                stringResource(if (pile.hasNext) R.string.swipe_next_month else R.string.swipe_finish),
                if (pile.hasNext) actions.onNextMonth else actions.onBack,
                Modifier.weight(1f),
                colors = PillButtonColors.onHero(),
                enabled = !asking,
            )
        }
    }
}

@Composable
private fun RatingCard(actions: SwipeActions) {
    Surface(
        shape = RoundedCornerShape(TepalRadii.Card),
        color = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.fillMaxWidth().padding(TepalSizes.Space20),
    ) {
        Column(Modifier.padding(horizontal = TepalSizes.Space16, vertical = TepalSizes.Space14)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(TepalSizes.Space12),
            ) {
                Box(
                    Modifier
                        .size(TepalSwipeSizes.RatingCircle)
                        .background(MaterialTheme.colorScheme.secondaryContainer, CircleShape),
                    Alignment.Center,
                ) {
                    Icon(
                        painterResource(R.drawable.ic_swipe_star),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.size(TepalSizes.ButtonIcon),
                    )
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        stringResource(R.string.swipe_rate_title),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.semantics { heading() },
                    )
                    Text(
                        stringResource(R.string.swipe_rate_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(TepalSizes.Space8),
                modifier = Modifier.fillMaxWidth().padding(top = TepalSizes.Space8),
            ) {
                PillButton(stringResource(R.string.swipe_rate), actions.onRate, Modifier.weight(1f))
                PillButton(
                    stringResource(R.string.swipe_rate_not_now),
                    actions.onNotNow,
                    colors = PillButtonColors.of(MaterialTheme.colorScheme.secondary),
                    minHeight = TepalSizes.MinTouchTarget,
                )
            }
        }
    }
}
