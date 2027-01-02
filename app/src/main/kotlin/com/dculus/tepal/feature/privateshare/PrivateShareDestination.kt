package com.dculus.tepal.feature.privateshare

import androidx.compose.runtime.LaunchedEffect
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import kotlinx.serialization.Serializable

/** Sharing clean copies of these photos. */
@Serializable
data class PrivateShareRoute(val ids: List<Long>)

/** The most photos the Tools tab offers at once. */
const val PRIVATE_SHARE_MOST = 20

fun NavGraphBuilder.privateShareScreen(onBack: () -> Unit) {
    composable<PrivateShareRoute> { entry ->
        val ids = entry.toRoute<PrivateShareRoute>().ids
        val model = hiltViewModel<PrivateShareViewModel>()
        LaunchedEffect(model) { model.start(ids) }
        PrivateShareScreen(model, onBack)
    }
}
