package com.dculus.tepal.feature.bin

import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.dculus.tepal.core.media.MediaChanges
import com.dculus.tepal.core.media.MediaRepository
import kotlinx.serialization.Serializable

@Serializable
data object BinRoute

/** The bin, full screen: the app must not put its bottom bar around it. */
fun NavGraphBuilder.binDestination(repository: MediaRepository, changes: MediaChanges, onBack: () -> Unit) {
    composable<BinRoute> {
        val model = viewModel<BinViewModel>(
            factory = viewModelFactory { initializer { BinViewModel(repository, changes) } },
        )
        BinScreen(model, onBack)
    }
}
