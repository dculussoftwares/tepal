package com.dculus.tepal.feature.settings

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import kotlinx.serialization.Serializable

@Serializable
data object SettingsRoute

@Serializable
data object LicencesRoute

fun NavHostController.openSettings() = navigate(SettingsRoute) { launchSingleTop = true }

/** Full screen pages, which go beside the tabs. */
fun NavGraphBuilder.settingsScreens(
    navController: NavHostController,
    onOpenBin: () -> Unit,
    onOpenPeople: () -> Unit,
    onOpenPeopleSettings: () -> Unit,
    onOpenHidden: () -> Unit,
    onDescribe: () -> Unit,
) {
    composable<SettingsRoute> {
        Page {
            SettingsScreen(
                onBack = { navController.popBackStack<SettingsRoute>(inclusive = true) },
                onOpenBin = onOpenBin,
                onLicences = { navController.navigate(LicencesRoute) { launchSingleTop = true } },
                onOpenPeople = onOpenPeople,
                onOpenPeopleSettings = onOpenPeopleSettings,
                onOpenHidden = onOpenHidden,
                onDescribe = onDescribe,
            )
        }
    }
    composable<LicencesRoute> {
        Page { LicencesScreen(onBack = { navController.popBackStack<LicencesRoute>(inclusive = true) }) }
    }
}

@Composable
private fun Page(content: @Composable () -> Unit) {
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Box(Modifier.safeDrawingPadding()) { content() }
    }
}
