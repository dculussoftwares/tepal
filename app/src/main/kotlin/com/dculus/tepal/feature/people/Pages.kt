package com.dculus.tepal.feature.people

import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dculus.tepal.R
import com.dculus.tepal.core.faces.FacesState
import com.dculus.tepal.core.faces.Person
import com.dculus.tepal.core.faces.SamePair
import com.dculus.tepal.core.media.MediaItem
import com.dculus.tepal.core.media.PhotoAccess
import com.dculus.tepal.core.ui.LoadingPage
import com.dculus.tepal.core.ui.selection.SelectionState

/*
 * Each page with its view model, apart from navigation, so tests can drive them.
 */

/** Where the People pages lead. */
internal class PeopleNavigation(
    val back: () -> Unit,
    val settings: () -> Unit,
    val person: (Long) -> Unit,
    val progress: () -> Unit = {},
    val check: () -> Unit = {},
)

/** The main entry: asking first, the download, the first look through the photos, or everyone who was found. */
@Composable
internal fun PeopleHomePage(model: PeopleViewModel, navigation: PeopleNavigation) {
    val state by model.state.collectAsStateWithLifecycle()
    val index by model.index.collectAsStateWithLifecycle()
    val notice by model.edits.notice.collectAsStateWithLifecycle()
    val activity = LocalActivity.current
    // Decided once per visit, so the page does not change under the person when the first face is found.
    var scanning by rememberSaveable { mutableStateOf<Boolean?>(null) }
    val current = state
    LaunchedEffect(current, index.ready) {
        when {
            // Not yet known says nothing: the choice saved before the app was killed still holds.
            current == FacesState.Unknown -> Unit
            current !is FacesState.On -> scanning = null
            scanning == null && index.ready ->
                scanning = current.activity != FacesState.On.Activity.Done && index.people.isEmpty()
        }
    }
    if (current == FacesState.Off) {
        IntroScreen(onTurnOn = model::turnOn, onBack = navigation.back)
        return
    }
    PeoplePage(notice, model::undo, model.edits::dismiss) {
        when (current) {
            is FacesState.Getting -> GettingScreen(
                current,
                navigation.back,
                navigation.settings,
                onConfirm = { activity?.let(model::confirmDownload) },
            )
            is FacesState.GetFailed ->
                GetFailedScreen(current.reason, navigation.back, navigation.settings, onRetry = model::turnOn)
            is FacesState.On -> when {
                !index.ready || scanning == null -> LoadingPage(text = stringResource(R.string.people_loading))
                scanning == true -> ScanPage(model, current, navigation, onSeePeople = { scanning = false })
                else -> {
                    val access by model.access.collectAsStateWithLifecycle()
                    val checking by model.checking.collectAsStateWithLifecycle()
                    val pairs = remember(index.pairs, checking.handled) {
                        index.pairs.filter { it.key !in checking.handled }
                    }
                    PeopleGrid(
                        current,
                        index,
                        pairs,
                        partial = access == PhotoAccess.Partial,
                        onBack = navigation.back,
                        onSettings = navigation.settings,
                        onProgress = navigation.progress,
                        onCheck = {
                            model.startChecking()
                            navigation.check()
                        },
                        onPerson = { navigation.person(it.id) },
                    )
                }
            }
            else -> LoadingPage(text = stringResource(R.string.people_loading))
        }
    }
}

/** The progress of looking for faces, with names for the ones found so far. */
@Composable
private fun ScanPage(
    model: PeopleViewModel,
    state: FacesState.On,
    navigation: PeopleNavigation,
    onSeePeople: () -> Unit,
) {
    val index by model.index.collectAsStateWithLifecycle()
    val access by model.access.collectAsStateWithLifecycle()
    val onlyWhileCharging by model.onlyWhileCharging.collectAsStateWithLifecycle(true)
    var namingId by rememberSaveable { mutableStateOf<Long?>(null) }
    ScanScreen(
        state,
        index,
        partial = access == PhotoAccess.Partial,
        onlyWhileCharging = onlyWhileCharging,
        onBack = navigation.back,
        onSettings = navigation.settings,
        onPause = model::setPaused,
        onWatched = model::setWatched,
        onSeePeople = onSeePeople,
        onPerson = { person: Person -> if (person.name == null) namingId = person.id else navigation.person(person.id) },
    )
    val naming = index.people.firstOrNull { it.id == namingId }
    if (naming != null) {
        NameSheet(
            naming,
            index.people,
            soFar = state.activity != FacesState.On.Activity.Done,
            onSave = { model.rename(naming.id, it) },
            onJoin = { model.joinNamesake(naming.id, it) },
            onDismiss = { namingId = null },
        )
    }
}

/** The progress page on its own, reached again from the People page or its settings. */
@Composable
internal fun PeopleScanPage(model: PeopleViewModel, navigation: PeopleNavigation, onSeePeople: () -> Unit) {
    val state by model.state.collectAsStateWithLifecycle()
    val notice by model.edits.notice.collectAsStateWithLifecycle()
    val current = state
    // Turned off from the settings behind it, there is nothing left to show.
    LaunchedEffect(current) { if (current == FacesState.Off) navigation.back() }
    PeoplePage(notice, model::undo, model.edits::dismiss) {
        if (current is FacesState.On) {
            ScanPage(model, current, navigation, onSeePeople)
        } else {
            LoadingPage(text = stringResource(R.string.people_loading))
        }
    }
}

@Composable
internal fun SamePersonPage(model: PeopleViewModel, onClose: () -> Unit) {
    val index by model.index.collectAsStateWithLifecycle()
    val checking by model.checking.collectAsStateWithLifecycle()
    val busy by model.edits.busy.collectAsStateWithLifecycle()
    val notice by model.edits.notice.collectAsStateWithLifecycle()
    val remaining = remember(index.pairs, checking.handled) { index.pairs.filter { it.key !in checking.handled } }
    PeoplePage(notice, model::undo, model.edits::dismiss) {
        if (!index.ready) {
            LoadingPage(text = stringResource(R.string.people_loading))
        } else {
            SameScreen(
                pair = remaining.firstOrNull(),
                position = checking.done + 1,
                total = checking.done + remaining.size,
                busy = busy,
                onClose = onClose,
                onYes = model::same,
                onNo = model::notSame,
                onSkip = { pair: SamePair -> model.skip(pair) },
            )
        }
    }
}

/** [selection] comes from the frame around the page, which has the actions on selected photos. */
@Composable
internal fun PersonPage(
    model: PersonViewModel,
    selection: SelectionState,
    soFar: Boolean,
    onBack: () -> Unit,
    onOpen: (MediaItem, List<Long>) -> Unit,
) {
    val ui by model.ui.collectAsStateWithLifecycle()
    val busy by model.edits.busy.collectAsStateWithLifecycle()
    val notice by model.edits.notice.collectAsStateWithLifecycle()
    // Hidden, joined elsewhere or with no photos left: leave, unless there is still something to undo here.
    val gone = ui.ready && ui.person == null && !busy && notice?.undo == null
    LaunchedEffect(gone) { if (gone) onBack() }
    PeoplePage(notice, model::undo, model.edits::dismiss) {
        val actions = remember(model, onBack, onOpen) {
            PersonActions(
                onBack = onBack,
                onOpen = onOpen,
                onWith = model::showWith,
                onRename = model::rename,
                onJoinNamesake = { model.join(model.ui.value.personId, it) },
                onMainPhoto = model::setMainPhoto,
                onJoin = model::join,
                onHide = model::hide,
            )
        }
        PersonScreen(ui, soFar, selection, actions)
    }
}

@Composable
internal fun SettingsPage(
    model: PeopleSettingsViewModel,
    onBack: () -> Unit,
    onTurnOn: () -> Unit,
    onHidden: () -> Unit,
    onProgress: () -> Unit,
    onTurnedOff: () -> Unit,
) {
    val state by model.state.collectAsStateWithLifecycle()
    val index by model.index.collectAsStateWithLifecycle()
    val onlyWhileCharging by model.onlyWhileCharging.collectAsStateWithLifecycle(true)
    val spaceUsed by model.spaceUsed.collectAsStateWithLifecycle()
    val notice by model.edits.notice.collectAsStateWithLifecycle()
    val turnedOff by model.turnedOff.collectAsStateWithLifecycle()
    LaunchedEffect(model) { model.countSpace() }
    LaunchedEffect(turnedOff) {
        if (turnedOff) {
            model.leftAfterTurningOff()
            onTurnedOff()
        }
    }
    PeoplePage(notice, onDismissNotice = model.edits::dismiss) {
        PeopleSettingsScreen(
            state,
            index,
            onlyWhileCharging,
            spaceUsed,
            onBack = onBack,
            onTurnOn = onTurnOn,
            onTurnOff = model::turnOff,
            onOnlyWhileCharging = model::setOnlyWhileCharging,
            onHidden = onHidden,
            onProgress = onProgress,
        )
    }
}

@Composable
internal fun HiddenPage(model: PeopleSettingsViewModel, onBack: () -> Unit) {
    val index by model.index.collectAsStateWithLifecycle()
    val notice by model.edits.notice.collectAsStateWithLifecycle()
    PeoplePage(notice, onDismissNotice = model.edits::dismiss) {
        HiddenPeopleScreen(index.hidden, onBack) { model.showAgain(it.id) }
    }
}
