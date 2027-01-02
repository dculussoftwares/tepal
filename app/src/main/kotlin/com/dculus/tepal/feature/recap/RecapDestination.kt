package com.dculus.tepal.feature.recap

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import kotlinx.serialization.Serializable

@Serializable
data object RecapRoute

fun NavGraphBuilder.recapScreen(onBack: () -> Unit) {
    composable<RecapRoute> { RecapScreen(onBack) }
}
