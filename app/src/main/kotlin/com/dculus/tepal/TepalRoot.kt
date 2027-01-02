package com.dculus.tepal

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dculus.tepal.core.data.SettingsStore
import com.dculus.tepal.core.media.MediaChanges
import com.dculus.tepal.core.media.MediaRepository
import com.dculus.tepal.core.memories.OpenRequests
import com.dculus.tepal.core.ui.SystemBarIcons
import com.dculus.tepal.feature.consent.ConsentGate
import com.dculus.tepal.feature.photos.RootViewModel
import com.dculus.tepal.feature.photos.WelcomeScreen
import com.dculus.tepal.navigation.TepalNavigation

@Composable
fun TepalRoot(
    viewModel: RootViewModel,
    repository: MediaRepository,
    changes: MediaChanges,
    settings: SettingsStore,
    opens: OpenRequests,
) {
    val showWelcome by viewModel.showWelcome.collectAsStateWithLifecycle()
    when (showWelcome) {
        true -> {
            // The hero colour from edge to edge.
            SystemBarIcons(darkStatus = false, darkNavigation = false)
            WelcomeScreen(onAnswer = viewModel::onWelcomeAnswered)
        }
        false -> ConsentGate { TepalNavigation(repository, changes, settings, opens) }
        null -> Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {}
    }
}
