package com.dculus.tepal.feature.photos

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import com.dculus.tepal.R
import com.dculus.tepal.core.ui.PillButton
import com.dculus.tepal.core.ui.PillButtonColors
import com.dculus.tepal.core.ui.SideBySide
import com.dculus.tepal.core.ui.TepalRadii
import com.dculus.tepal.core.ui.TepalSizes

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

/** Tells someone who has not met face groups that they are there. */
@Composable
internal fun PeopleOfferCard(
    onSee: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Surface(
        shape = RoundedCornerShape(TepalRadii.Card),
        color = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = modifier.padding(top = TepalSizes.Space8).fillMaxWidth(),
    ) {
        Column(Modifier.padding(TepalSizes.Space16)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(TepalSizes.Space14),
                modifier = Modifier.semantics(mergeDescendants = true) {},
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(TepalSizes.MinTouchTarget)
                        .background(MaterialTheme.colorScheme.secondaryContainer, CircleShape),
                ) {
                    Icon(
                        painterResource(R.drawable.ic_people),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                }
                Column {
                    Text(
                        stringResource(R.string.people_intro_title),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.semantics { heading() },
                    )
                    Text(
                        stringResource(R.string.photos_people_stays),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            SideBySide(Modifier.padding(top = TepalSizes.Space14)) {
                PillButton(
                    stringResource(R.string.people_not_now),
                    onClose,
                    colors = PillButtonColors.of(MaterialTheme.colorScheme.onSurfaceVariant),
                    enabled = enabled,
                )
                PillButton(stringResource(R.string.photos_people_see), onSee, enabled = enabled)
            }
        }
    }
}
