package com.dculus.tepal.feature.swipe

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dculus.tepal.R
import com.dculus.tepal.core.media.MediaItem
import com.dculus.tepal.core.media.RunMediaRequests
import com.dculus.tepal.core.ui.LibraryFailedPage
import com.dculus.tepal.core.ui.LoadingPage
import com.dculus.tepal.core.ui.MessageCard
import com.dculus.tepal.core.ui.MessagePage
import com.dculus.tepal.core.ui.NoticeBar
import com.dculus.tepal.core.ui.PillButton
import com.dculus.tepal.core.ui.TepalSizes
import com.dculus.tepal.core.ui.openAppSettings

/** What the person can do on the pages of Swipe to clean. */
internal class SwipeActions(
    val onBack: () -> Unit = {},
    val onOpen: (PileKey) -> Unit = {},
    val onView: (MediaItem) -> Unit = {},
    val onDecide: (MediaItem, Boolean) -> Unit = { _, _ -> },
    val onUndo: () -> Unit = {},
    val onFavourite: (MediaItem) -> Unit = {},
    val onCheck: () -> Unit = {},
    val onMoveToBin: (List<MediaItem>) -> Unit = {},
    val onUndoBin: () -> Unit = {},
    val onNextMonth: () -> Unit = {},
    val onRate: () -> Unit = {},
    val onNotNow: () -> Unit = {},
)

@Composable
internal fun SwipeRouteScreen(
    onBack: () -> Unit,
    onView: (MediaItem) -> Unit,
    viewModel: SwipeViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val asking by viewModel.asking.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val context = LocalContext.current
    RunMediaRequests(viewModel.requests)
    val page = (state as? SwipeState.Content)?.page
    BackHandler(enabled = page != null && page != SwipePage.Pick) { viewModel.back() }

    val actions = SwipeActions(
        onBack = { if (!viewModel.back()) onBack() },
        onOpen = viewModel::open,
        onView = onView,
        onDecide = viewModel::decide,
        onUndo = viewModel::undo,
        onFavourite = viewModel::favourite,
        onCheck = viewModel::check,
        onMoveToBin = viewModel::moveToBin,
        onUndoBin = viewModel::undoBin,
        onNextMonth = viewModel::nextMonth,
        onRate = {
            viewModel.notNow()
            context.openPlayListing()
        },
        onNotNow = viewModel::notNow,
    )
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Box {
            SwipeContent(state, asking, actions, viewModel::retry)
            message?.let {
                val text = when (it) {
                    SwipeMessage.NothingChanged -> stringResource(R.string.swipe_nothing_changed)
                    SwipeMessage.Failed -> stringResource(R.string.swipe_failed)
                }
                Box(Modifier.align(Alignment.BottomCenter).safeDrawingPadding().padding(TepalSizes.Space16)) {
                    NoticeBar(text, onTimeout = viewModel::dismissMessage)
                }
            }
        }
    }
}

@Composable
internal fun SwipeContent(state: SwipeState, asking: Boolean, actions: SwipeActions, onRetry: () -> Unit = {}) {
    val context = LocalContext.current
    val content = state as? SwipeState.Content
    val pile = content?.pile
    val cleaned = content?.cleaned
    // The last page fills the whole window with colour, so it minds the system bars itself.
    if (content?.page == SwipePage.Done && pile != null && cleaned != null) {
        DonePage(pile, cleaned, asking, actions)
        return
    }
    Box(Modifier.fillMaxSize().safeDrawingPadding()) {
        when (state) {
            SwipeState.Loading -> LoadingPage()
            SwipeState.Failed -> LibraryFailedPage()
            SwipeState.NoAccess -> MessagePage {
                MessageCard(
                    R.drawable.ic_lock,
                    stringResource(R.string.photos_no_access_title),
                    stringResource(R.string.photos_no_access_ask),
                ) {
                    PillButton(stringResource(R.string.photos_open_settings), context::openAppSettings)
                }
            }
            is SwipeState.Content -> when {
                state.page == SwipePage.Deck && pile != null -> DeckPage(pile, asking, actions)
                state.page == SwipePage.Review && pile != null -> ReviewPage(pile, asking, actions)
                else -> PickPage(state.piles, actions)
            }
        }
    }
}
