package com.dculus.tepal

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.dculus.tepal.core.media.MediaChanges
import com.dculus.tepal.core.media.MediaRepository
import com.dculus.tepal.core.ui.TepalTheme
import com.dculus.tepal.feature.photos.RootViewModel
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject lateinit var repository: MediaRepository

    @Inject lateinit var changes: MediaChanges

    private val root: RootViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        super.onCreate(savedInstanceState)
        splash.setKeepOnScreenCondition { root.showWelcome.value == null }
        enableEdgeToEdge()
        // The bottom bar already draws behind the system buttons; a system scrim would tint it.
        window.isNavigationBarContrastEnforced = false
        setContent {
            TepalTheme {
                TepalRoot(root, repository, changes)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // Access may have changed in Android's settings or a dialog while we were not in front.
        repository.onAccessMayHaveChanged()
    }
}
