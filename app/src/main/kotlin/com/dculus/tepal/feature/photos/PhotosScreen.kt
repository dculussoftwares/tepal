package com.dculus.tepal.feature.photos

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.MediaStore
import androidx.activity.compose.ReportDrawnWhen
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dculus.tepal.R
import com.dculus.tepal.core.data.ThemeChoice
import com.dculus.tepal.core.media.MediaItem
import com.dculus.tepal.core.media.PhotoPermissions
import com.dculus.tepal.core.places.PlaceName
import com.dculus.tepal.core.ui.DateLabels
import com.dculus.tepal.core.ui.LoadingPage
import com.dculus.tepal.core.ui.MessageCard
import com.dculus.tepal.core.ui.MessagePage
import com.dculus.tepal.core.ui.PillButton
import com.dculus.tepal.core.ui.PillButtonColors
import com.dculus.tepal.core.ui.rememberAccessRequest
import com.dculus.tepal.core.ui.openAppSettings
import com.dculus.tepal.core.ui.ScreenTitle
import com.dculus.tepal.core.ui.SettingsButton
import com.dculus.tepal.core.ui.Swap
import com.dculus.tepal.core.ui.TepalSizes
import com.dculus.tepal.core.ui.ThemeSheet
import com.dculus.tepal.core.ui.pinchToResizeGrid
import com.dculus.tepal.core.ui.rememberGridColumns
import com.dculus.tepal.core.ui.rememberPinchGridState
import com.dculus.tepal.core.ui.selection.SelectionState

/** What the person can do from this screen, apart from browsing what is on it. */
data class PhotosActions(
    val onOpen: (MediaItem) -> Unit = {},
    /** Android's permission dialog: to allow, to choose some, or to change the choice. */
    val onAskAccess: () -> Unit = {},
    val onAllowAll: () -> Unit = {},
    val onOpenSettings: () -> Unit = {},
    val onRetry: () -> Unit = {},
    val onSettings: () -> Unit = {},
    val onTheme: (ThemeChoice) -> Unit = {},
    /** Null when the device has no camera app. */
    val onOpenCamera: (() -> Unit)? = null,
    val onSeePeople: () -> Unit = {},
    val onClosePeopleCard: () -> Unit = {},
)

@Composable
fun PhotosScreen(
    onOpen: (MediaItem) -> Unit,
    selection: SelectionState,
    onSettings: () -> Unit,
    onOpenPeople: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: PhotosViewModel = hiltViewModel(),
    memories: (@Composable (enabled: Boolean) -> Unit)? = null,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val theme by viewModel.theme.collectAsStateWithLifecycle()
    val peopleCard by viewModel.peopleCard.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val placeNames = viewModel.placeNames.collectAsStateWithLifecycle()
    // So Android's "fully drawn" time means the photos are there, not just an empty screen.
    ReportDrawnWhen { state != PhotosUiState.Loading }
    val request = rememberAccessRequest(
        onAnswer = viewModel::onAccessMayHaveChanged,
        onBlocked = context::openAppSettings,
    )
    var hasCamera by remember { mutableStateOf(context.hasCameraApp()) }
    LifecycleResumeEffect(viewModel) {
        viewModel.onReturn()
        hasCamera = context.hasCameraApp()
        onPauseOrDispose {}
    }
    PhotosContent(
        state = state,
        canAskAgain = request.canAskAgain,
        canChooseSome = PhotoPermissions.canChooseSome(Build.VERSION.SDK_INT),
        actions = PhotosActions(
            onOpen = onOpen,
            onAskAccess = request.ask,
            // After a second "only these", Android's dialog drops "Allow all" for the picker, and
            // only settings can give full access.
            onAllowAll = if (request.canAskAgain) request.ask else context::openAppSettings,
            onOpenSettings = context::openAppSettings,
            onRetry = viewModel::retry,
            onSettings = onSettings,
            onTheme = viewModel::setTheme,
            onOpenCamera = if (hasCamera) context::openCamera else null,
            onSeePeople = {
                viewModel.onPeopleCardOpened()
                onOpenPeople()
            },
            onClosePeopleCard = viewModel::closePeopleCard,
        ),
        selection = selection,
        modifier = modifier,
        placeNames = { placeNames.value },
        theme = theme,
        peopleCard = peopleCard,
        memories = memories,
    )
}

@Composable
internal fun PhotosContent(
    state: PhotosUiState,
    canAskAgain: Boolean,
    canChooseSome: Boolean,
    actions: PhotosActions,
    modifier: Modifier = Modifier,
    selection: SelectionState = remember { SelectionState() },
    placeNames: () -> Map<Long, PlaceName> = { emptyMap() },
    theme: ThemeChoice = ThemeChoice.System,
    peopleCard: Boolean = false,
    memories: (@Composable (enabled: Boolean) -> Unit)? = null,
) {
    var choosingTheme by rememberSaveable { mutableStateOf(false) }
    // There is nothing to select on these screens, and no way to leave selection from them.
    val nothingToSelect = state == PhotosUiState.NoAccess || state is PhotosUiState.Empty
    LaunchedEffect(nothingToSelect) {
        if (nothingToSelect) selection.stop()
    }
    Column(modifier.fillMaxSize()) {
        if (state is PhotosUiState.Content) {
            PhotosHeader(state.timeline, selection, theme, { choosingTheme = true }, actions.onSettings)
        } else {
            ScreenTitle(stringResource(R.string.tab_photos)) { SettingsButton(actions.onSettings) }
        }
        when (state) {
            PhotosUiState.Loading -> LoadingPage()
            PhotosUiState.NoAccess -> NoAccess(canAskAgain, canChooseSome, actions)
            PhotosUiState.Failed -> MessagePage {
                MessageCard(
                    R.drawable.ic_broken,
                    stringResource(R.string.photos_failed_title),
                    stringResource(R.string.photos_failed_body),
                ) {
                    PillButton(stringResource(R.string.photos_try_again), actions.onRetry, Modifier.fillMaxWidth())
                }
            }
            is PhotosUiState.Empty -> Empty(state, canChooseSome, actions)
            is PhotosUiState.Content -> Library(state, selection, canChooseSome, actions, placeNames, peopleCard, memories)
        }
    }
    if (choosingTheme) {
        ThemeSheet(
            selected = theme,
            onSelect = {
                choosingTheme = false
                actions.onTheme(it)
            },
            onDismiss = { choosingTheme = false },
        )
    }
}

@Composable
private fun NoAccess(canAskAgain: Boolean, canChooseSome: Boolean, actions: PhotosActions) {
    MessagePage {
        MessageCard(
            R.drawable.ic_lock,
            stringResource(R.string.photos_no_access_title),
            stringResource(
                when {
                    canAskAgain -> R.string.photos_no_access_ask
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> R.string.photos_no_access_blocked
                    else -> R.string.photos_no_access_blocked_old
                },
            ),
            modifier = Modifier.padding(top = messageTop()),
        ) {
            PillButton(
                stringResource(if (canAskAgain) R.string.welcome_allow else R.string.photos_open_settings),
                if (canAskAgain) actions.onAskAccess else actions.onOpenSettings,
                Modifier.fillMaxWidth(),
                icon = R.drawable.ic_arrow_forward,
            )
            if (canChooseSome) {
                PillButton(
                    stringResource(R.string.photos_choose_some),
                    actions.onAskAccess,
                    Modifier.fillMaxWidth(),
                    colors = PillButtonColors.soft(),
                )
            }
        }
    }
}

@Composable
private fun messageTop(): Dp =
    // The design's gap, given up when large text needs the room.
    if (LocalConfiguration.current.fontScale > 1.3f) 0.dp else TepalSizes.MessageCardTop - TepalSizes.Space16

@Composable
private fun Empty(state: PhotosUiState.Empty, canChooseSome: Boolean, actions: PhotosActions) {
    val partial = state.partial
    MessagePage {
        if (partial) {
            LimitedBanner(state.shared, canChooseSome, actions.onAskAccess, actions.onAllowAll)
        }
        MessageCard(
            R.drawable.ic_photos,
            stringResource(R.string.photos_empty_title),
            stringResource(if (state.shared > 0) R.string.photos_empty_hidden else R.string.photos_empty_body),
            modifier = if (partial) Modifier else Modifier.padding(top = messageTop()),
        ) {
            actions.onOpenCamera?.let {
                PillButton(
                    stringResource(R.string.photos_open_camera),
                    it,
                    Modifier.fillMaxWidth(),
                    icon = R.drawable.ic_camera,
                )
            }
        }
    }
}

@Composable
private fun Library(
    state: PhotosUiState.Content,
    selection: SelectionState,
    canChooseSome: Boolean,
    actions: PhotosActions,
    placeNames: () -> Map<Long, PlaceName>,
    peopleCard: Boolean,
    memories: (@Composable (enabled: Boolean) -> Unit)?,
) {
    val timeline = state.timeline
    var view by rememberSaveable { mutableStateOf(PhotosView.Days) }
    val daysState = rememberLazyGridState()
    val monthsState = rememberLazyListState()
    val yearsState = rememberLazyListState()
    val locale = LocalConfiguration.current.locales[0]
    val labels = remember(locale, timeline) { DateLabels(locale) }
    val leading = if (state.partial) 1 else 0

    // A lazy list holds on to what was first on screen. At the top, new photos must show instead.
    // The memories row is above the days: at the top it comes into view, further down nothing moves.
    remember(timeline, peopleCard, memories != null) {
        Snapshot.withoutReadObservation {
            if (daysState.isAtTop()) daysState.requestScrollToItem(0)
            if (monthsState.firstVisibleItemIndex == 0 && monthsState.firstVisibleItemScrollOffset == 0) {
                monthsState.requestScrollToItem(0)
            }
            if (yearsState.firstVisibleItemIndex == 0 && yearsState.firstVisibleItemScrollOffset == 0) {
                yearsState.requestScrollToItem(0)
            }
        }
        timeline
    }

    val banner: (@Composable () -> Unit)? = if (state.partial) {
        { LimitedBanner(state.shared, canChooseSome, actions.onAskAccess, actions.onAllowAll) }
    } else {
        null
    }

    // Only among the days: Months and Years are for finding a date.
    val offer: (@Composable () -> Unit)? = if (peopleCard) {
        {
            // Kept in place while selecting, so no tile moves under the finger, but it cannot be used.
            PeopleOfferCard(actions.onSeePeople, actions.onClosePeopleCard, enabled = !selection.active)
        }
    } else {
        null
    }

    val row: (@Composable () -> Unit)? = memories?.let { show -> { show(!selection.active) } }

    // Selecting happens among the photos themselves; the view chosen before comes back afterwards.
    val shown = if (selection.active) PhotosView.Days else view
    Swap(
        showSecond = selection.active,
        first = { ViewSwitch(shown, { view = it }, Modifier.padding(horizontal = TepalSizes.ScreenPadding)) },
        second = { SelectionHint() },
    )
    val pinch = rememberPinchGridState()
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val columns = rememberGridColumns(maxWidth)
        val above = leading + listOfNotNull(offer, row).size
        val index = remember(timeline, columns.count, above) { DaysIndex(timeline.days, columns.count, above) }
        when (shown) {
            PhotosView.Days ->
                DaysGrid(
                    timeline, index, columns.count, daysState, labels, banner, selection, actions.onOpen,
                    gridModifier = Modifier.pinchToResizeGrid(pinch, columns),
                    placeNames = placeNames,
                    offer = offer,
                    memories = row,
                )
            PhotosView.Months -> MonthsList(timeline.months, monthsState, labels, banner, onMonth = { i ->
                val month = timeline.months[i].month
                daysState.requestScrollToItem(index.headerOfDay(timeline.firstDayOf(month)))
                view = PhotosView.Days
            })
            PhotosView.Years -> YearsList(timeline.years, yearsState, labels, banner, onYear = { i ->
                val year = timeline.years[i].year
                monthsState.requestScrollToItem(leading + timeline.firstMonthOf(year))
                view = PhotosView.Months
            })
        }
    }
}

private fun LazyGridState.isAtTop() =
    firstVisibleItemIndex == 0 && firstVisibleItemScrollOffset == 0

private fun Context.cameraIntent() = Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)

private fun Context.hasCameraApp(): Boolean = cameraIntent().resolveActivity(packageManager) != null

private fun Context.openCamera() {
    try {
        startActivity(cameraIntent())
    } catch (_: ActivityNotFoundException) {
        // Uninstalled since we looked.
    }
}
