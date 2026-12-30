package com.dculus.tepal

import android.app.Activity
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dculus.tepal.core.media.MediaChanges
import com.dculus.tepal.core.media.MediaRepository
import com.dculus.tepal.feature.photos.RootViewModel
import com.dculus.tepal.feature.photos.WelcomeScreen
import com.dculus.tepal.navigation.TepalNavigation

@Composable
fun TepalRoot(viewModel: RootViewModel, repository: MediaRepository, changes: MediaChanges) {
    val showWelcome by viewModel.showWelcome.collectAsStateWithLifecycle()
    when (showWelcome) {
        true -> {
            LightSystemIcons()
            WelcomeScreen(onAnswer = viewModel::onWelcomeAnswered)
        }
        false -> TepalNavigation(repository, changes)
        null -> Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {}
    }
}

/** The welcome screen is green from edge to edge, so the status bar needs white icons. */
@Composable
private fun LightSystemIcons() {
    val activity: Activity = LocalActivity.current ?: return
    DisposableEffect(activity) {
        val window = activity.window
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        val status = controller.isAppearanceLightStatusBars
        val navigation = controller.isAppearanceLightNavigationBars
        controller.isAppearanceLightStatusBars = false
        controller.isAppearanceLightNavigationBars = false
        onDispose {
            controller.isAppearanceLightStatusBars = status
            controller.isAppearanceLightNavigationBars = navigation
        }
    }
}
