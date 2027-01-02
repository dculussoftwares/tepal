package com.dculus.tepal.feature.viewer

import androidx.activity.compose.LocalActivity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.dculus.tepal.core.stats.Feature
import com.dculus.tepal.core.stats.Stats
import com.dculus.tepal.core.stats.StatsEvent
import com.dculus.tepal.R
import com.dculus.tepal.core.media.MediaItem
import com.dculus.tepal.core.media.rememberMediaRequestLauncher
import com.dculus.tepal.core.ui.LoadingPage
import com.dculus.tepal.core.ui.LocalTepalPalette
import com.dculus.tepal.core.ui.NoticeBar
import com.dculus.tepal.core.ui.PillButton
import com.dculus.tepal.core.ui.PillButtonColors
import com.dculus.tepal.core.ui.SystemBarIcons
import com.dculus.tepal.core.ui.TepalMediaTheme
import com.dculus.tepal.core.ui.TepalViewerSizes
import com.dculus.tepal.core.ui.thumbnailRequest
import kotlin.math.abs
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

private const val BACKDROP_PX = 1080
private val FILM_STRIP_AUTO_HIDE_DELAY = 2.seconds
private const val RAPID_SWIPE_WINDOW_MS = 1_800L
private const val FAST_FLICK_PAGE_WINDOW_MS = 600L
private val FAST_SWIPE_VELOCITY_DP = 1_500.dp
private const val UNSET_MS = -1L

@Composable
fun ViewerScreen(
    model: ViewerViewModel,
    onBack: () -> Unit,
    onEdit: ((MediaItem) -> Unit)?,
    onAddToAlbum: ((MediaItem) -> Unit)?,
    video: VideoActions? = null,
    photoTools: List<PhotoTool> = emptyList(),
) {
    val state by model.state.collectAsStateWithLifecycle()
    val launcher = rememberMediaRequestLauncher()
    LaunchedEffect(model, launcher) {
        model.prompts.collect { launcher.launch(it.requests, it.onOutcome) }
    }
    LaunchedEffect(state.closed) {
        if (state.closed) onBack()
    }
    SystemBars(visible = state.controlsVisible)

    TepalMediaTheme {
        CompositionLocalProvider(LocalContentColor provides LocalTepalPalette.current.onMedia) {
            ViewerContent(model, state, onBack, onEdit, video)
        }
    }
    // Sheets follow the app's theme: white in Day, as designed.
    ViewerSheets(model, state, onAddToAlbum, video, photoTools)
}

/** Light icons while the viewer is open, and no system bars at all while the controls are hidden. */
@Composable
private fun SystemBars(visible: Boolean) {
    val window = LocalActivity.current?.window ?: return
    val view = LocalView.current
    val controller = remember(window, view) { WindowCompat.getInsetsController(window, view) }
    SystemBarIcons(darkStatus = false, darkNavigation = false)
    DisposableEffect(controller) {
        onDispose { controller.show(WindowInsetsCompat.Type.systemBars()) }
    }
    LaunchedEffect(controller, visible) {
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (visible) {
            controller.show(WindowInsetsCompat.Type.systemBars())
        } else {
            controller.hide(WindowInsetsCompat.Type.systemBars())
        }
    }
}

@Composable
private fun ViewerContent(
    model: ViewerViewModel,
    state: ViewerState,
    onBack: () -> Unit,
    onEdit: ((MediaItem) -> Unit)?,
    video: VideoActions?,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val current = state.current
    val controls = state.controlsVisible || current == null
    val playback = rememberVideoPlayback(current, model)
    val location = rememberLocationAccess(model::needsLocationAccess)
    val items = state.items
    val pager = if (items.isEmpty()) {
        null
    } else {
        rememberPagerState(items.indexOfFirst { it.id == state.currentId }.coerceAtLeast(0)) { items.size }
    }
    if (pager != null) PagerSync(state, pager, model::onSettled)

    BoxWithConstraints(Modifier.fillMaxSize().background(LocalTepalPalette.current.media)) {
        val compact = maxHeight < TepalViewerSizes.CompactHeight
        val fastSwipeVelocityPx = with(LocalDensity.current) { FAST_SWIPE_VELOCITY_DP.toPx() }
        var filmStripVisible by remember(controls) { mutableStateOf(true) }
        var filmStripInteracting by remember { mutableStateOf(false) }
        var filmStripActivity by remember { mutableIntStateOf(0) }
        var fastSwipeTick by remember { mutableIntStateOf(0) }
        var lastPageChangeMs by remember { mutableLongStateOf(UNSET_MS) }
        var lastFastSwipeMs by remember { mutableLongStateOf(UNSET_MS) }
        var lastThumbnailSelectMs by remember { mutableLongStateOf(UNSET_MS) }
        val filmStripAvailable = controls && current != null && pager != null && !compact
        fun revealFilmStrip() {
            if (controls && !compact) {
                filmStripVisible = true
                filmStripActivity++
            }
        }
        LaunchedEffect(pager) {
            if (pager == null) return@LaunchedEffect
            snapshotFlow { pager.currentPage }.drop(1).collect {
                val now = withFrameNanos { it / 1_000_000L }
                if (lastThumbnailSelectMs != UNSET_MS && now - lastThumbnailSelectMs <= FAST_FLICK_PAGE_WINDOW_MS) {
                    return@collect
                }
                val rapid = lastPageChangeMs != UNSET_MS && now - lastPageChangeMs <= RAPID_SWIPE_WINDOW_MS
                val fast = lastFastSwipeMs != UNSET_MS && now - lastFastSwipeMs <= FAST_FLICK_PAGE_WINDOW_MS
                lastPageChangeMs = now
                if (rapid || fast) revealFilmStrip()
            }
        }
        LaunchedEffect(fastSwipeTick) {
            if (fastSwipeTick == 0) return@LaunchedEffect
            val now = withFrameNanos { it / 1_000_000L }
            lastFastSwipeMs = now
            if (lastPageChangeMs != UNSET_MS && now - lastPageChangeMs <= FAST_FLICK_PAGE_WINDOW_MS) {
                revealFilmStrip()
            }
        }
        LaunchedEffect(filmStripAvailable, filmStripVisible, filmStripInteracting, filmStripActivity, state.sheet != null) {
            if (filmStripAvailable && filmStripVisible && !filmStripInteracting && state.sheet == null) {
                delay(FILM_STRIP_AUTO_HIDE_DELAY)
                filmStripVisible = false
            }
        }
        // Not the keyboard: the picture behind the rename dialog should not move when it opens.
        val bars = WindowInsets.systemBars.union(WindowInsets.displayCutout)
        Column(Modifier.fillMaxSize().then(if (controls) Modifier.windowInsetsPadding(bars) else Modifier)) {
            if (controls) {
                ViewerTopBar(
                    current,
                    onBack,
                    onFavourite = model::toggleFavourite,
                    onDetails = model::showDetails,
                    town = current?.let { state.places[it.id] }?.place?.town,
                    // A video's bottom bar is taken by Trim and Save frame, so More moves up here.
                    onMore = if (current?.isVideo == true && video != null) model::showMore else null,
                )
            }
            Box(
                Modifier
                    .weight(1f)
                    .then(
                        if (controls) {
                            Modifier.padding(
                                vertical = if (compact) TepalViewerSizes.StripGap else TepalViewerSizes.FrameTopGap,
                            )
                        } else {
                            Modifier
                        },
                    ),
            ) {
                if (pager != null) {
                    MediaPager(
                        items,
                        pager,
                        controls,
                        playback,
                        location,
                        model::toggleControls,
                        Modifier
                            .fillMaxSize()
                            .detectFastHorizontalSwipe(fastSwipeVelocityPx) { fastSwipeTick++ },
                    )
                } else if (state.failed) {
                    LibraryFailed(model)
                } else if (!state.loaded) {
                    LoadingPage(
                        color = LocalTepalPalette.current.onMedia,
                        textColor = LocalTepalPalette.current.onMedia,
                    )
                }
                SheetBackdrop(state.sheet)
            }
            if (controls && current != null) {
                if (current.isVideo) {
                    if (playback != null && !playback.failed) VideoControls(playback, compact)
                }
                if (pager != null && !compact) {
                    AnimatedVisibility(
                        visible = filmStripVisible,
                        enter = fadeIn() + expandVertically(expandFrom = Alignment.Bottom),
                        exit = fadeOut() + shrinkVertically(shrinkTowards = Alignment.Bottom),
                    ) {
                        FilmStrip(
                            items = items,
                            current = pager.currentPage,
                            onSelect = {
                                filmStripActivity++
                                scope.launch {
                                    lastThumbnailSelectMs = withFrameNanos { nanos -> nanos / 1_000_000L }
                                    pager.scrollToPage(it)
                                }
                            },
                            onInteractingChanged = { filmStripInteracting = it },
                            modifier = Modifier.padding(bottom = TepalViewerSizes.FrameTopGap),
                        )
                    }
                }
                ViewerBottomBar(
                    isVideo = current.isVideo,
                    onEdit = onEdit?.let { edit -> { edit(current) } },
                    onShare = {
                        if (context.tryStart(shareIntent(current))) {
                            Stats.log(StatsEvent.FeatureUsed(Feature.Share))
                        } else {
                            model.showMessage(ViewerMessage.NoApp)
                        }
                    },
                    onDelete = model::delete,
                    onMore = model::showMore,
                    videoTools = video?.takeIf { current.isVideo }?.let { actions ->
                        // Nothing to cut or save from a video that will not play.
                        val playable = playback?.takeIf { !it.failed }
                        VideoTools(
                            onTrim = { actions.onTrim(current) },
                            onSaveFrame = { playable?.let { actions.onSaveFrame(current, it.pauseOnFrame()) } },
                            enabled = playable != null,
                        )
                    },
                    compact = compact,
                )
            }
        }
        Notice(
            model,
            state,
            Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = TepalViewerSizes.NoticeMargin, vertical = TepalViewerSizes.NoticeBottom),
        )
    }
}

/** Reports quick single-finger horizontal swipes without consuming events from the pager or zoom gestures. */
@Composable
private fun Modifier.detectFastHorizontalSwipe(minVelocityPx: Float, onFastSwipe: () -> Unit): Modifier {
    val latestOnFastSwipe by rememberUpdatedState(onFastSwipe)
    return pointerInput(minVelocityPx) {
        awaitEachGesture {
            val tracker = VelocityTracker()
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            tracker.addPosition(down.uptimeMillis, down.position)
            var pointerId = down.id
            var multiTouch = false
            while (true) {
                val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                if (event.changes.count { it.pressed } > 1) multiTouch = true
                val change = event.changes.firstOrNull { it.id == pointerId } ?: event.changes.firstOrNull() ?: break
                pointerId = change.id
                tracker.addPosition(change.uptimeMillis, change.position)
                if (event.changes.none { it.pressed }) {
                    if (!multiTouch) {
                        val velocity = tracker.calculateVelocity()
                        if (abs(velocity.x) >= minVelocityPx && abs(velocity.x) > abs(velocity.y)) {
                            latestOnFastSwipe()
                        }
                    }
                    break
                }
            }
        }
    }
}

/** While a sheet is open the picture moves to the top, as designed, so it stays in sight. */
@Composable
private fun SheetBackdrop(sheet: ViewerSheet?) {
    val height = when (sheet) {
        is ViewerSheet.Details -> TepalViewerSizes.DetailsBackdropHeight
        is ViewerSheet.More -> TepalViewerSizes.MoreBackdropHeight
        else -> return
    }
    val item = sheet.item
    val context = LocalContext.current
    Box(Modifier.fillMaxSize().background(LocalTepalPalette.current.media)) {
        AsyncImage(
            model = remember(item.uri, item.modifiedAtSeconds) {
                thumbnailRequest(context, item, BACKDROP_PX)
            },
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxWidth()
                .height(height),
        )
    }
}

@Composable
private fun LibraryFailed(model: ViewerViewModel) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.fillMaxSize(),
    ) {
        Text(
            text = stringResource(R.string.viewer_library_failed),
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(TepalViewerSizes.SheetPadding),
        )
        PillButton(
            text = stringResource(R.string.viewer_try_again),
            onClick = model::retry,
            colors = PillButtonColors.of(LocalTepalPalette.current.onMedia),
            border = outline(),
        )
    }
}

@Composable
private fun Notice(model: ViewerViewModel, state: ViewerState, modifier: Modifier) {
    val message = state.message
    when {
        state.undo != null -> NoticeBar(
            text = stringResource(R.string.viewer_binned),
            action = stringResource(R.string.viewer_undo),
            onAction = model::undo,
            onTimeout = model::dismissUndo,
            modifier = modifier,
        )
        state.saving -> NoticeBar(stringResource(R.string.viewer_saving), onTimeout = {}, modifier = modifier)
        message != null -> NoticeBar(stringResource(message.text), onTimeout = model::dismissMessage, modifier = modifier)
    }
}

private val ViewerMessage.text: Int
    get() = when (this) {
        ViewerMessage.CopySaved -> R.string.viewer_copy_saved
        ViewerMessage.NoSpace -> R.string.viewer_error_no_space
        ViewerMessage.StorageRemoved -> R.string.viewer_error_storage_removed
        ViewerMessage.Missing -> R.string.viewer_error_missing
        ViewerMessage.CouldNotSave -> R.string.viewer_error_save
        ViewerMessage.NameTaken -> R.string.viewer_name_taken
        ViewerMessage.CouldNotRename -> R.string.viewer_rename_failed
        ViewerMessage.NoApp -> R.string.viewer_no_app
        ViewerMessage.Failed -> R.string.viewer_failed
    }
