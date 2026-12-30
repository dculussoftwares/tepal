package com.dculus.tepal.feature.viewer

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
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
import com.dculus.tepal.core.ui.NoticeBar
import com.dculus.tepal.core.ui.PillButton
import com.dculus.tepal.core.ui.PillButtonColors
import com.dculus.tepal.core.ui.SystemBarIcons
import com.dculus.tepal.core.ui.TepalColors
import com.dculus.tepal.core.ui.TepalRadii
import com.dculus.tepal.core.ui.TepalTheme
import com.dculus.tepal.core.ui.TepalViewerSizes
import com.dculus.tepal.core.ui.thumbnailRequest
import kotlinx.coroutines.launch

private const val BACKDROP_PX = 1080

@Composable
fun ViewerScreen(
    model: ViewerViewModel,
    onBack: () -> Unit,
    onEdit: ((MediaItem) -> Unit)?,
    onAddToAlbum: ((MediaItem) -> Unit)?,
    video: VideoActions? = null,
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

    TepalTheme(darkTheme = true) {
        CompositionLocalProvider(LocalContentColor provides TepalColors.OnDark) {
            ViewerContent(model, state, onBack, onEdit, video)
        }
    }
    // Sheets follow the phone's theme: white in light, as designed.
    ViewerSheets(model, state, onAddToAlbum, video)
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

    BoxWithConstraints(Modifier.fillMaxSize().background(TepalColors.MediaBackground)) {
        val compact = maxHeight < TepalViewerSizes.CompactHeight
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
                                horizontal = TepalViewerSizes.FrameMargin,
                                vertical = if (compact) TepalViewerSizes.StripGap else TepalViewerSizes.FrameTopGap,
                            )
                        } else {
                            Modifier
                        },
                    ),
            ) {
                if (pager != null) {
                    MediaPager(
                        items, pager, controls, playback, location, model::toggleControls, Modifier.fillMaxSize(),
                    )
                } else if (state.failed) {
                    LibraryFailed(model)
                }
                SheetBackdrop(state.sheet)
            }
            if (controls && current != null) {
                if (current.isVideo) {
                    if (playback != null && !playback.failed) VideoControls(playback, compact)
                }
                if (pager != null && !compact) {
                    FilmStrip(
                        items = items,
                        current = pager.currentPage,
                        onSelect = { scope.launch { pager.scrollToPage(it) } },
                        modifier = Modifier.padding(bottom = TepalViewerSizes.FrameTopGap),
                    )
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
    Box(Modifier.fillMaxSize().background(TepalColors.MediaBackground)) {
        AsyncImage(
            model = remember(item.uri, item.modifiedAtSeconds) {
                thumbnailRequest(context, item, BACKDROP_PX)
            },
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxWidth()
                .height(height)
                .clip(RoundedCornerShape(TepalRadii.LargePhoto)),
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
            colors = PillButtonColors.of(TepalColors.OnDark),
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
