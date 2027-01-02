package com.dculus.tepal.feature.phototext

import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dculus.tepal.R
import com.dculus.tepal.core.ui.LocalTepalPalette
import com.dculus.tepal.core.ui.SystemBarIcons
import com.dculus.tepal.core.ui.TepalEditorSizes
import com.dculus.tepal.core.ui.TepalPhotoTextSizes
import kotlinx.coroutines.launch

internal class PhotoTextActions(
    val onBack: () -> Unit = {},
    val onDownload: () -> Unit = {},
    val onConfirm: () -> Unit = {},
    val onRetry: () -> Unit = {},
    val onCopy: (String) -> Unit = {},
    /** Null starts choosing with no line yet. */
    val onChoose: (Int?) -> Unit = {},
    val onToggle: (Int) -> Unit = {},
    val onStopChoosing: () -> Unit = {},
)

@Composable
internal fun PhotoTextScreen(viewModel: PhotoTextViewModel, onBack: () -> Unit, onCopied: () -> Unit) {
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val activity = LocalActivity.current
    val scope = rememberCoroutineScope()
    val system = LocalClipboard.current
    val clipboard = remember(system) { PrivateClipboard(system) }
    BackHandler(enabled = ui.chosen != null) { viewModel.stopChoosing() }
    // Also for words picked by holding a finger on them.
    CompositionLocalProvider(LocalClipboard provides clipboard) {
        PhotoTextContent(
            ui,
            PhotoTextActions(
                onBack = onBack,
                onDownload = viewModel::download,
                onConfirm = { activity?.let(viewModel::confirm) },
                onRetry = viewModel::retry,
                onCopy = { text ->
                    scope.launch {
                        clipboard.copy(text)
                        onCopied()
                        viewModel.stopChoosing()
                        // Newer phones say so themselves.
                        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                            Toast.makeText(context, R.string.phototext_copied, Toast.LENGTH_SHORT).show()
                        }
                    }
                },
                onChoose = viewModel::choose,
                onToggle = viewModel::toggle,
                onStopChoosing = viewModel::stopChoosing,
            ),
        )
    }
    // The screen is dark in every theme, but the navigation bar sits on the panel, which follows the theme.
    SystemBarIcons(darkStatus = false, darkNavigation = !LocalTepalPalette.current.look.isDark)
}

@Composable
internal fun PhotoTextContent(ui: PhotoTextUi, actions: PhotoTextActions) {
    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .background(LocalTepalPalette.current.media)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
    ) {
        val wide = maxWidth > maxHeight
        val panelLimit = maxHeight * TepalPhotoTextSizes.PANEL_SHARE
        val photo = @Composable { modifier: Modifier ->
            val found = (ui.step as? PhotoTextStep.Found)?.text
            Box(modifier.padding(TepalPhotoTextSizes.PreviewPadding), contentAlignment = Alignment.Center) {
                if (ui.item != null) {
                    MarkedPhoto(
                        item = ui.item,
                        lines = found?.lines.orEmpty(),
                        chosen = ui.chosen,
                        onLine = { if (ui.chosen == null) actions.onChoose(it) else actions.onToggle(it) },
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
        if (wide) {
            Row(Modifier.fillMaxSize()) {
                Column(Modifier.weight(1f)) {
                    TopBar(actions.onBack)
                    photo(Modifier.weight(1f).fillMaxWidth())
                }
                PhotoTextPanel(ui, actions, Modifier.width(TepalEditorSizes.SidePanelWidth).fillMaxHeight(), sideways = true)
            }
        } else {
            Column(Modifier.fillMaxSize()) {
                TopBar(actions.onBack)
                photo(Modifier.weight(1f).fillMaxWidth())
                PhotoTextPanel(ui, actions, Modifier.fillMaxWidth().heightIn(max = panelLimit), sideways = false)
            }
        }
    }
}

@Composable
private fun TopBar(onBack: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().padding(TepalEditorSizes.TopBarPadding),
    ) {
        val colour = LocalTepalPalette.current.onMedia
        IconButton(onClick = onBack) {
            Icon(painterResource(R.drawable.ic_back), stringResource(R.string.back), tint = colour)
        }
        Text(
            stringResource(R.string.phototext_title),
            style = MaterialTheme.typography.titleMedium,
            color = colour,
            modifier = Modifier.padding(start = TepalEditorSizes.TopBarGap).semantics { heading() },
        )
    }
}
