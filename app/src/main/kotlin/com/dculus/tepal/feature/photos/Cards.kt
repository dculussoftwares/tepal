package com.dculus.tepal.feature.photos

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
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
import com.dculus.tepal.core.ui.PillButton
import com.dculus.tepal.core.ui.PillButtonColors
import com.dculus.tepal.core.ui.TepalRadii
import com.dculus.tepal.core.ui.TepalSizes

/** The design's card for a screen with nothing to show: icon, title, a sentence, then buttons. */
@Composable
internal fun MessageCard(
    @DrawableRes icon: Int,
    title: String,
    body: String,
    modifier: Modifier = Modifier,
    buttons: @Composable () -> Unit = {},
) {
    Surface(
        shape = RoundedCornerShape(TepalRadii.Hero),
        color = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = modifier.widthIn(max = TepalSizes.ContentMaxWidth).fillMaxWidth(),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(
                start = TepalSizes.MessageCardPadding,
                end = TepalSizes.MessageCardPadding,
                top = TepalSizes.MessageCardPaddingTop,
                bottom = TepalSizes.MessageCardPadding,
            ),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(TepalSizes.MessageIconBox)
                    .background(
                        MaterialTheme.colorScheme.secondaryContainer,
                        RoundedCornerShape(TepalRadii.IconBox),
                    ),
            ) {
                Icon(
                    painterResource(icon),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(TepalSizes.MessageIcon),
                )
            }
            Text(
                title,
                style = MaterialTheme.typography.titleLarge,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .padding(top = TepalSizes.Space20, bottom = TepalSizes.Space8)
                    .semantics { heading() },
            )
            Text(
                body,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Column(
                verticalArrangement = Arrangement.spacedBy(TepalSizes.Space8),
                modifier = Modifier.fillMaxWidth().padding(top = TepalSizes.Space16),
            ) {
                buttons()
            }
        }
    }
}

/** Puts a card where the design has it, and lets large text scroll. */
@Composable
internal fun MessagePage(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = TepalSizes.ScreenPadding, vertical = TepalSizes.Space16),
        verticalArrangement = Arrangement.spacedBy(TepalSizes.Space16),
    ) {
        content()
    }
}

@Composable
internal fun LimitedBanner(
    count: Int,
    canAddMore: Boolean,
    onAddMore: () -> Unit,
    onAllowAll: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(TepalRadii.Card),
        color = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface,
        // Clear of the Days, Months and Years switch.
        modifier = modifier.padding(top = TepalSizes.Space8).fillMaxWidth(),
    ) {
        Column(Modifier.padding(horizontal = TepalSizes.Space16, vertical = TepalSizes.Space14)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(TepalSizes.Space14),
                modifier = Modifier.semantics(mergeDescendants = true) {},
            ) {
                Text(
                    stringResource(R.string.photos_count, count),
                    style = MaterialTheme.typography.displaySmall,
                )
                Column {
                    Text(
                        pluralStringResource(R.plurals.photos_shared, count),
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Text(stringResource(R.string.photos_shared_only), style = MaterialTheme.typography.bodyMedium)
                }
            }
            SideBySide(Modifier.padding(top = TepalSizes.Space10)) {
                if (canAddMore) {
                    PillButton(
                        stringResource(R.string.photos_add_more),
                        onAddMore,
                        icon = R.drawable.ic_add,
                        colors = PillButtonColors.soft(),
                    )
                }
                PillButton(stringResource(R.string.photos_allow_all), onAllowAll)
            }
        }
    }
}
