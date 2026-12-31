package com.dculus.tepal.feature.editor

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dculus.tepal.R
import com.dculus.tepal.core.ui.LocalTepalPalette
import com.dculus.tepal.core.ui.PillButton
import com.dculus.tepal.core.ui.PillButtonColors
import com.dculus.tepal.core.ui.SystemBarIcons
import com.dculus.tepal.core.ui.TepalEditorSizes
import com.dculus.tepal.core.ui.TepalSizes

@Composable
fun EditorScreen(viewModel: EditorViewModel, onClose: () -> Unit, onSaved: (android.net.Uri) -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val window = LocalWindowInfo.current.containerSize
    val screenPixels = window.width.toLong() * window.height

    LaunchedEffect(viewModel) { viewModel.load(screenPixels) }
    val saved by rememberUpdatedState(onSaved)
    val close by rememberUpdatedState(onClose)
    LaunchedEffect(state.saved) {
        state.saved?.let {
            saved(it)
            close()
        }
    }

    // Off when there is nothing to lose, so the system's own back animation shows.
    BackHandler(enabled = state.saving != null || state.hasChanges) {
        if (state.saving != null) viewModel.cancelSave() else viewModel.askToLeave(true)
    }
    val leave = {
        if (state.hasChanges) viewModel.askToLeave(true) else onClose()
    }

    Box(Modifier.fillMaxSize().background(LocalTepalPalette.current.media)) {
        val problem = state.problem
        when {
            problem != null -> ProblemContent(problem, onClose) { viewModel.retry(screenPixels) }
            state.photo == null -> {
                TopBar(canUndo = false, canSave = false, onBack = onClose, onUndo = {}, onSave = {})
                val loading = stringResource(R.string.editor_loading)
                CircularProgressIndicator(
                    color = LocalTepalPalette.current.onMedia,
                    modifier = Modifier.align(Alignment.Center).semantics { contentDescription = loading },
                )
            }
            else -> EditContent(state, viewModel, leave)
        }
    }
    DarkStatusBar(state.tab)

    if (state.askToLeave) {
        UnsavedSheet(
            onKeep = { viewModel.askToLeave(false) },
            onDiscard = {
                viewModel.askToLeave(false)
                onClose()
            },
        )
    }
    state.notice?.let { NoticeSheet(it, onCancel = viewModel::dismissNotice, onSave = viewModel::confirmSave) }
    state.saveError?.let { ErrorSheet(it, onDismiss = viewModel::dismissError) }
    val writing = state.writing
    if (writing != null && state.photo != null) {
        WritingSheet(
            existing = state.params.texts.firstOrNull { it.id == writing }?.words.orEmpty(),
            isNew = writing == NEW_TEXT,
            onCancel = { viewModel.write(null) },
            onDone = viewModel::finishWriting,
        )
    }
}

/** The screen is dark in every theme, but the navigation bar sits on the tools panel, which follows the theme. */
@Composable
private fun DarkStatusBar(key: Any) = SystemBarIcons(
    darkStatus = false,
    darkNavigation = !LocalTepalPalette.current.look.isDark,
    key = key,
)

@Composable
private fun EditContent(state: EditorState, viewModel: EditorViewModel, onBack: () -> Unit) {
    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
    ) {
        val wide = maxWidth > maxHeight
        val panelLimit = maxHeight * TepalEditorSizes.PANEL_HEIGHT_SHARE
        val topBar = @Composable {
            TopBar(
                canUndo = state.canUndo && state.saving == null,
                canSave = state.hasChanges && state.saving == null,
                onBack = onBack,
                onUndo = viewModel::undo,
                onSave = viewModel::save,
            )
        }
        val preview = @Composable { modifier: Modifier ->
            Box(modifier.padding(TepalEditorSizes.PreviewPadding)) {
                EditorPreview(
                    state = state,
                    onDrag = viewModel::dragCrop,
                    onDragEnd = viewModel::endChange,
                    onSelectText = viewModel::selectText,
                    onDragText = viewModel::dragText,
                )
                state.saving?.let { SavingOverlay(it, viewModel::cancelSave) }
            }
        }
        if (wide) {
            Row(Modifier.fillMaxSize()) {
                Column(Modifier.weight(1f)) {
                    topBar()
                    preview(Modifier.weight(1f).fillMaxWidth())
                }
                ToolsPanel(state, viewModel, Modifier.width(TepalEditorSizes.SidePanelWidth), sideways = true)
            }
        } else {
            Column(Modifier.fillMaxSize()) {
                topBar()
                preview(Modifier.weight(1f).fillMaxWidth())
                ToolsPanel(state, viewModel, Modifier.fillMaxWidth().heightIn(max = panelLimit), sideways = false)
            }
        }
    }
}

@Composable
private fun TopBar(canUndo: Boolean, canSave: Boolean, onBack: () -> Unit, onUndo: () -> Unit, onSave: () -> Unit) {
    // With large text the title gets a line of its own rather than being squeezed away.
    val stacked = LocalDensity.current.fontScale >= TepalEditorSizes.STACK_TITLE_AT_FONT_SCALE
    val title = @Composable { modifier: Modifier ->
        Text(
            text = stringResource(R.string.editor_title),
            style = MaterialTheme.typography.titleMedium,
            color = LocalTepalPalette.current.onMedia,
            modifier = modifier.semantics { heading() },
        )
    }
    Column(Modifier.fillMaxWidth().padding(TepalEditorSizes.TopBarPadding)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(TepalEditorSizes.TopBarGap),
        ) {
            BarButton(R.drawable.ic_editor_back, R.string.editor_back, true, onBack)
            if (stacked) Box(Modifier.weight(1f)) else title(Modifier.weight(1f))
            BarButton(R.drawable.ic_editor_undo, R.string.editor_undo, canUndo, onUndo)
            PillButton(
                text = stringResource(R.string.editor_save),
                onClick = onSave,
                enabled = canSave,
                colors = ButtonDefaults.buttonColors(
                    containerColor = LocalTepalPalette.current.lightButton,
                    contentColor = LocalTepalPalette.current.onLightButton,
                    disabledContainerColor = LocalTepalPalette.current.lightButton
                        .copy(alpha = TepalEditorSizes.DISABLED_ALPHA),
                    disabledContentColor = LocalTepalPalette.current.onLightButton,
                ),
            )
        }
        if (stacked) title(Modifier.padding(start = TepalSizes.TitlePaddingStart))
    }
}

@Composable
private fun BarButton(icon: Int, description: Int, enabled: Boolean, onClick: () -> Unit) {
    IconButton(onClick = onClick, enabled = enabled, modifier = Modifier.size(TepalSizes.MinTouchTarget)) {
        Icon(
            painter = painterResource(icon),
            contentDescription = stringResource(description),
            tint = LocalTepalPalette.current.onMedia.copy(alpha = if (enabled) 1f else TepalEditorSizes.DISABLED_ALPHA),
        )
    }
}

@Composable
private fun ProblemContent(problem: EditorProblem, onClose: () -> Unit, onRetry: () -> Unit) {
    val message = when (problem) {
        EditorProblem.Video -> R.string.editor_problem_video
        EditorProblem.Gone -> R.string.editor_problem_gone
        EditorProblem.Unsupported -> R.string.editor_problem_unsupported
        EditorProblem.Unreadable -> R.string.editor_problem_unreadable
        EditorProblem.LibraryFailed -> R.string.editor_problem_library
    }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(TepalEditorSizes.SheetGap, Alignment.CenterVertically),
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .verticalScroll(rememberScrollState())
            .padding(TepalEditorSizes.PanelPadding),
    ) {
        Text(
            text = stringResource(message),
            style = MaterialTheme.typography.titleLarge,
            color = LocalTepalPalette.current.onMedia,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics { heading() },
        )
        if (problem == EditorProblem.LibraryFailed) {
            PillButton(stringResource(R.string.editor_retry), onRetry, colors = lightPill())
        }
        PillButton(stringResource(R.string.editor_go_back), onClose, colors = lightPill())
    }
}

/** The light button used on the dark screen, in every theme. */
@Composable
internal fun lightPill() =
    with(LocalTepalPalette.current) { PillButtonColors.of(onLightButton, lightButton) }
