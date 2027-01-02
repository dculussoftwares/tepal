package com.dculus.tepal.feature.clearer

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dculus.tepal.R
import com.dculus.tepal.core.clearer.ClearerError
import com.dculus.tepal.core.clearer.ClearerPhoto
import com.dculus.tepal.core.clearer.ClearerProgress
import com.dculus.tepal.core.ui.LocalTepalPalette
import com.dculus.tepal.core.ui.PillButton
import com.dculus.tepal.core.ui.PillButtonColors
import com.dculus.tepal.core.ui.SystemBarIcons
import com.dculus.tepal.core.ui.TepalClearerSizes
import com.dculus.tepal.core.ui.TepalRadii
import com.dculus.tepal.core.ui.TepalSheet
import com.dculus.tepal.core.ui.TepalSizes

@Composable
fun ClearerScreen(viewModel: ClearerViewModel, onClose: () -> Unit, onSaved: (Uri) -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val window = LocalWindowInfo.current.containerSize
    val screenPixels = window.width.toLong() * window.height

    val saved by rememberUpdatedState(onSaved)
    val close by rememberUpdatedState(onClose)
    LaunchedEffect(state.saved) {
        state.saved?.let {
            saved(it)
            close()
        }
    }
    BackHandler(enabled = state.saving != null, onBack = viewModel::cancelSave)

    Column(
        Modifier
            .fillMaxSize()
            .background(LocalTepalPalette.current.media)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
    ) {
        Header { if (state.saving != null) viewModel.cancelSave() else onClose() }
        val problem = state.problem
        if (problem != null) {
            ProblemContent(problem, onClose) { viewModel.retry(screenPixels) }
        } else {
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val card = @Composable { modifier: Modifier ->
                    PhotoCard(state, modifier.padding(TepalClearerSizes.CardPadding)) { viewModel.open(screenPixels, it) }
                }
                if (maxWidth > maxHeight) {
                    Row(Modifier.fillMaxSize()) {
                        card(
                            Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom)),
                        )
                        Panel(state, viewModel, onClose, Modifier.width(TepalClearerSizes.SidePanelWidth).fillMaxHeight())
                    }
                } else {
                    val limit = maxHeight * TepalClearerSizes.PANEL_HEIGHT_SHARE
                    Column(Modifier.fillMaxSize()) {
                        card(Modifier.weight(1f).fillMaxWidth())
                        Panel(state, viewModel, onClose, Modifier.fillMaxWidth().heightIn(max = limit))
                    }
                }
            }
        }
    }
    SystemBarIcons(
        darkStatus = false,
        darkNavigation = state.problem == null && !LocalTepalPalette.current.look.isDark,
        key = state.problem,
    )
    if (state.saving != null) KeepScreenOn()
    state.error?.let { ErrorSheet(it, viewModel::dismissError) }
}

@Composable
private fun KeepScreenOn() {
    val view = LocalView.current
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
}

@Composable
private fun Header(onBack: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(TepalSizes.Space4),
        modifier = Modifier.fillMaxWidth().padding(TepalClearerSizes.HeaderPadding),
    ) {
        val onMedia = LocalTepalPalette.current.onMedia
        IconButton(onBack, Modifier.size(TepalSizes.MinTouchTarget)) {
            Icon(painterResource(R.drawable.ic_back), stringResource(R.string.back), tint = onMedia)
        }
        Text(
            stringResource(R.string.clearer_title),
            style = MaterialTheme.typography.titleMedium,
            color = onMedia,
            modifier = Modifier.weight(1f).semantics { heading() },
        )
    }
}

@Composable
private fun PhotoCard(state: ClearerState, modifier: Modifier, onShape: (Float) -> Unit) {
    BoxWithConstraints(modifier.clip(RoundedCornerShape(TepalRadii.LargePhoto))) {
        val aspect = if (maxHeight.value > 0) maxWidth / maxHeight else 1f
        LaunchedEffect(Unit) { onShape(aspect) }
        val photo = state.photo
        val preview = state.preview
        when {
            photo != null && photo.isLarge -> WholePhoto(photo)
            preview != null -> Compare(preview, Modifier.fillMaxSize())
        }
        if (state.isLooking || photo == null) {
            val words = stringResource(if (photo == null) R.string.clearer_opening else R.string.clearer_looking)
            CircularProgressIndicator(
                color = LocalTepalPalette.current.onMedia,
                modifier = Modifier.align(Alignment.Center).semantics { contentDescription = words },
            )
        }
    }
}

@Composable
private fun Panel(state: ClearerState, viewModel: ClearerViewModel, onClose: () -> Unit, modifier: Modifier) {
    Surface(
        shape = RoundedCornerShape(topStart = TepalRadii.Card, topEnd = TepalRadii.Card),
        color = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = modifier,
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(TepalSizes.Space12),
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom))
                .padding(TepalClearerSizes.PanelPadding),
        ) {
            val photo = state.photo
            val saving = state.saving
            when {
                saving != null -> Saving(saving, viewModel::cancelSave)
                photo != null && photo.isLarge -> {
                    PanelTitle(stringResource(R.string.clearer_large_title))
                    PanelText(stringResource(R.string.clearer_large_body, photo.width, photo.height))
                    PillButton(stringResource(R.string.clearer_go_back), onClose, Modifier.fillMaxWidth())
                }
                state.previewFailed && state.preview == null -> {
                    PanelTitle(stringResource(R.string.clearer_look_failed))
                    PanelText(stringResource(R.string.clearer_error_other))
                    PillButton(
                        stringResource(R.string.clearer_retry),
                        { viewModel.lookAt(0.5f, 0.5f) },
                        Modifier.fillMaxWidth(),
                    )
                }
                else -> Offer(state, viewModel)
            }
        }
    }
}

@Composable
private fun Offer(state: ClearerState, viewModel: ClearerViewModel) {
    val photo = state.photo
    Row(
        horizontalArrangement = Arrangement.spacedBy(TepalSizes.Space16),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(TepalSizes.Space4)) {
            PanelTitle(stringResource(R.string.clearer_offer))
            if (photo != null) {
                PanelText(
                    stringResource(R.string.clearer_size, photo.width, photo.height, photo.width * 2, photo.height * 2),
                )
            }
        }
        if (photo != null) Overview(photo, state.preview?.area, viewModel::lookAt)
    }
    PanelText(stringResource(R.string.clearer_faces))
    val preview = state.preview
    if (preview != null) PanelText(saveTime(preview.wholeMillis))
    if (photo?.losesPlace == true) PanelText(stringResource(R.string.clearer_no_place))
    if (state.previewFailed) PanelText(stringResource(R.string.clearer_look_failed))
    PillButton(
        stringResource(R.string.clearer_save),
        viewModel::save,
        Modifier.fillMaxWidth(),
        enabled = preview != null,
    )
    Row(
        horizontalArrangement = Arrangement.spacedBy(TepalSizes.Space8, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth(),
    ) {
        val muted = MaterialTheme.colorScheme.onSurfaceVariant
        Icon(
            painterResource(R.drawable.ic_people_phone),
            contentDescription = null,
            tint = muted,
            modifier = Modifier.size(TepalClearerSizes.NoteIcon),
        )
        Text(stringResource(R.string.clearer_original), style = MaterialTheme.typography.bodySmall, color = muted)
    }
}

private const val MINUTE = 60_000L

@Composable
private fun saveTime(millis: Long): String {
    if (millis < MINUTE) return stringResource(R.string.clearer_time_short)
    val minutes = minutes(millis)
    return pluralStringResource(R.plurals.clearer_time, minutes, minutes)
}

/** Rounded up, so that nobody waits longer than they were told. */
internal fun minutes(millis: Long) = ((millis + MINUTE - 1) / MINUTE).toInt()

@Composable
private fun Saving(progress: ClearerProgress, onCancel: () -> Unit) {
    Box(Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
        PanelTitle(stringResource(if (progress.isResting) R.string.clearer_resting else R.string.clearer_saving))
    }
    val left = progress.leftMillis
    PanelText(
        when {
            progress.isResting -> stringResource(R.string.clearer_resting_body)
            left == null || left == 0L -> stringResource(R.string.clearer_saving_body)
            left < MINUTE -> stringResource(R.string.clearer_left_short)
            else -> minutes(left).let { pluralStringResource(R.plurals.clearer_left, it, it) }
        },
    )
    LinearProgressIndicator(
        progress = { progress.part },
        color = MaterialTheme.colorScheme.tertiary,
        trackColor = MaterialTheme.colorScheme.outlineVariant,
        modifier = Modifier.fillMaxWidth(),
    )
    PillButton(
        stringResource(R.string.clearer_cancel), onCancel, Modifier.fillMaxWidth(), colors = PillButtonColors.soft(),
    )
}

@Composable
private fun PanelTitle(text: String) = Text(
    text,
    fontSize = TepalClearerSizes.TitleText,
    lineHeight = TepalClearerSizes.TitleLineHeight,
    style = MaterialTheme.typography.titleLarge,
    modifier = Modifier.semantics { heading() },
)

@Composable
private fun PanelText(text: String) =
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
private fun ProblemContent(problem: ClearerProblem, onClose: () -> Unit, onRetry: () -> Unit) {
    val message = when (problem) {
        ClearerProblem.Gone -> R.string.clearer_problem_gone
        ClearerProblem.Unreadable -> R.string.clearer_problem_unreadable
        ClearerProblem.Kind -> R.string.clearer_problem_kind
        ClearerProblem.SeeThrough -> R.string.clearer_problem_see_through
        ClearerProblem.NoMemory -> R.string.clearer_error_memory
        ClearerProblem.LibraryFailed -> R.string.clearer_problem_library
    }
    val palette = LocalTepalPalette.current
    val light = PillButtonColors.of(palette.onLightButton, palette.lightButton)
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(TepalSizes.Space12, Alignment.CenterVertically),
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom))
            .padding(TepalSizes.ScreenPadding),
    ) {
        Text(
            stringResource(message),
            style = MaterialTheme.typography.titleLarge,
            color = palette.onMedia,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics { heading() },
        )
        if (problem == ClearerProblem.LibraryFailed || problem == ClearerProblem.NoMemory) {
            PillButton(stringResource(R.string.clearer_retry), onRetry, colors = light)
        }
        PillButton(stringResource(R.string.clearer_go_back), onClose, colors = light)
    }
}

@Composable
private fun ErrorSheet(error: ClearerError, onDismiss: () -> Unit) {
    val message = when (error) {
        ClearerError.NoSpace -> R.string.clearer_error_space
        ClearerError.NoMemory -> R.string.clearer_error_memory
        ClearerError.Gone -> R.string.clearer_problem_gone
        ClearerError.Changed -> R.string.clearer_error_changed
        ClearerError.Unreadable -> R.string.clearer_problem_unreadable
        ClearerError.Failed -> R.string.clearer_error_other
    }
    TepalSheet(onDismiss, overMedia = true) {
        Column(verticalArrangement = Arrangement.spacedBy(TepalSizes.Space12)) {
            PanelTitle(stringResource(R.string.clearer_error_title))
            PanelText(stringResource(message))
            PillButton(stringResource(R.string.clearer_ok), onDismiss, Modifier.fillMaxWidth())
        }
    }
}
