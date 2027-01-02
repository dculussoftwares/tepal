package com.dculus.tepal.feature.people

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.lifecycle.compose.LifecycleStartEffect
import com.dculus.tepal.R
import com.dculus.tepal.core.faces.FaceIndex
import com.dculus.tepal.core.faces.FacesState
import com.dculus.tepal.core.faces.Person
import com.dculus.tepal.core.ui.HeroProgress
import com.dculus.tepal.core.ui.PillButton
import com.dculus.tepal.core.ui.PillButtonColors
import com.dculus.tepal.core.ui.SubPageHeader
import com.dculus.tepal.core.ui.TepalPeopleSizes
import com.dculus.tepal.core.ui.TepalSizes

/** Wider cells for larger text, so names keep whole words. */
@Composable
internal fun tileWidth(): Dp = TepalPeopleSizes.TileMin * LocalDensity.current.fontScale.coerceIn(1f, 1.5f)

@Composable
internal fun FacesState.On.Activity.words(): String = stringResource(
    when (this) {
        FacesState.On.Activity.Running -> R.string.people_scan_running
        FacesState.On.Activity.Paused -> R.string.people_scan_paused
        FacesState.On.Activity.WaitingForCharger -> R.string.people_scan_charger
        FacesState.On.Activity.WaitingForBattery -> R.string.people_scan_battery
        FacesState.On.Activity.Done -> R.string.people_scan_done
    },
)

/** How far looking through the photos has got, and who has been found so far. */
@Composable
internal fun ScanScreen(
    state: FacesState.On,
    index: FaceIndex,
    partial: Boolean,
    onlyWhileCharging: Boolean,
    onBack: () -> Unit,
    onSettings: () -> Unit,
    onPause: (Boolean) -> Unit,
    onWatched: (Boolean) -> Unit,
    onSeePeople: () -> Unit,
    onPerson: (Person) -> Unit,
) {
    // Photos are checked without waiting for a charger only while this is in front of the person.
    LifecycleStartEffect(Unit) {
        onWatched(true)
        onStopOrDispose { onWatched(false) }
    }
    Column(Modifier.fillMaxSize()) {
        SubPageHeader(
            title = stringResource(R.string.people_title),
            subtitle = state.activity.words(),
            subtitleModifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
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
            item(key = "progress", span = { GridItemSpan(maxLineSpan) }, contentType = "progress") {
                Column {
                    Progress(state, onPause)
                    if (state.activity != FacesState.On.Activity.Done) {
                        Text(
                            stringResource(
                                if (onlyWhileCharging) {
                                    R.string.people_scan_leave_charging
                                } else {
                                    R.string.people_scan_leave_battery
                                },
                            ),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(
                                start = TepalSizes.Space4,
                                end = TepalSizes.Space4,
                                top = TepalSizes.Space14,
                            ),
                        )
                    }
                    if (partial) PartialNote()
                }
            }
            if (index.people.isNotEmpty()) {
                item(key = "found", span = { GridItemSpan(maxLineSpan) }, contentType = "header") {
                    SectionHeader(stringResource(R.string.people_found)) { SeePeople(onSeePeople) }
                }
                items(index.people, key = { it.id }, contentType = { "person" }) { person ->
                    PersonTile(person, { onPerson(person) }, Modifier.padding(bottom = TepalPeopleSizes.TileRowGap))
                }
            } else if (state.activity == FacesState.On.Activity.Done) {
                item(key = "none", span = { GridItemSpan(maxLineSpan) }, contentType = "link") {
                    SeePeople(onSeePeople)
                }
            }
        }
    }
}

@Composable
private fun SeePeople(onClick: () -> Unit) {
    TextButton(onClick = onClick, modifier = Modifier.heightIn(min = TepalSizes.MinTouchTarget)) {
        Text(
            stringResource(R.string.people_see),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.secondary,
        )
    }
}

@Composable
private fun Progress(state: FacesState.On, onPause: (Boolean) -> Unit) {
    val paused = state.activity == FacesState.On.Activity.Paused
    HeroProgress(
        title = stringResource(R.string.people_checked),
        number = String.format(LocalConfiguration.current.locales[0], "%,d", state.checked),
        of = stringResource(R.string.people_checked_of, state.total),
        fraction = if (state.total > 0) (state.checked.toFloat() / state.total).coerceIn(0f, 1f) else 0f,
        button = if (state.activity == FacesState.On.Activity.Done) {
            null
        } else {
            {
                PillButton(
                    text = stringResource(if (paused) R.string.people_continue else R.string.people_pause),
                    onClick = { onPause(!paused) },
                    icon = if (paused) R.drawable.ic_play else R.drawable.ic_viewer_pause,
                    colors = PillButtonColors.onHero(),
                )
            }
        },
    )
}
