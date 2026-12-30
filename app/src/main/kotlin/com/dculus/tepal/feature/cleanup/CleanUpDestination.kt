package com.dculus.tepal.feature.cleanup

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.dculus.tepal.core.media.MediaItem
import com.dculus.tepal.core.ui.selection.SelectionState
import kotlinx.serialization.Serializable

@Serializable
data object CleanUpRoute

/**
 * The Clean up page, which goes beside the tabs.
 *
 * @param onView shows one of [ids] large.
 * @param selectable puts the actions on selected photos around the page, holding back what its check refuses.
 */
fun NavGraphBuilder.cleanUpScreen(
    onBack: () -> Unit,
    onView: (ids: List<Long>, id: Long) -> Unit,
    selectable: @Composable (
        check: suspend (List<MediaItem>) -> List<MediaItem>,
        content: @Composable (SelectionState) -> Unit,
    ) -> Unit,
) {
    composable<CleanUpRoute> {
        val viewModel = hiltViewModel<CleanUpViewModel>()
        selectable(viewModel::verify) { selection ->
            Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                Box(Modifier.safeDrawingPadding()) { CleanUpScreen(viewModel, selection, onBack, onView) }
            }
        }
    }
}
