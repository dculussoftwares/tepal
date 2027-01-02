package com.dculus.tepal

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dculus.tepal.core.data.SettingsStore
import com.dculus.tepal.core.media.AppVisibility
import com.dculus.tepal.core.media.LocationPermission
import com.dculus.tepal.core.media.MediaChanges
import com.dculus.tepal.core.media.MediaRepository
import com.dculus.tepal.core.memories.OpenRequests
import com.dculus.tepal.core.ui.GridColumnPreference
import com.dculus.tepal.core.ui.LocalGridColumns
import com.dculus.tepal.core.ui.TepalTheme
import com.dculus.tepal.core.ui.applyTheme
import com.dculus.tepal.core.ui.look
import com.dculus.tepal.core.ui.setThemeBarIcons
import com.dculus.tepal.feature.memories.widget.openRequestOf
import com.dculus.tepal.feature.photos.RootViewModel
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject lateinit var repository: MediaRepository

    @Inject lateinit var changes: MediaChanges

    @Inject lateinit var settings: SettingsStore

    @Inject lateinit var visibility: AppVisibility

    @Inject lateinit var location: LocationPermission

    @Inject lateinit var opens: OpenRequests

    private val root: RootViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        super.onCreate(savedInstanceState)
        // Waiting for the settings too means the first frame already has the chosen theme.
        splash.setKeepOnScreenCondition { root.showWelcome.value == null || settings.settings.value == null }
        // Not again after a rotation.
        if (savedInstanceState == null) openRequestOf(intent)?.let { opens.pending.value = it }
        enableEdgeToEdge()
        // The bottom bar already draws behind the system buttons; a system scrim would tint it.
        window.isNavigationBarContrastEnforced = false
        setContent {
            val saved by settings.settings.collectAsStateWithLifecycle()
            val theme = saved?.theme ?: return@setContent
            val look = theme.look()
            val dark = look.isDark
            LaunchedEffect(theme) { applyTheme(theme) }
            // The system bar icons follow the app's theme, which may not be the phone's.
            LaunchedEffect(dark) {
                enableEdgeToEdge(
                    statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark },
                    navigationBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark },
                )
                window.isNavigationBarContrastEnforced = false
                window.setThemeBarIcons(dark = !dark)
            }
            val gridColumns = remember(saved?.gridColumns, settings) {
                GridColumnPreference(saved?.gridColumns, settings::setGridColumns)
            }
            TepalTheme(look) {
                CompositionLocalProvider(LocalGridColumns provides gridColumns) {
                    TepalRoot(root, repository, changes, settings, opens)
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        openRequestOf(intent)?.let { opens.pending.value = it }
    }

    override fun onStart() {
        super.onStart()
        visibility.visible.value = true
    }

    override fun onStop() {
        visibility.visible.value = false
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        // Access may have changed in Android's settings or a dialog while we were not in front.
        repository.onAccessMayHaveChanged()
        location.refresh()
    }
}
