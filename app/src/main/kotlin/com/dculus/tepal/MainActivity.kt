package com.dculus.tepal

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.dculus.tepal.core.ui.TepalTheme
import com.dculus.tepal.navigation.TepalNavigation
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // The bottom bar already draws behind the system buttons; a system scrim would tint it.
        window.isNavigationBarContrastEnforced = false
        setContent {
            TepalTheme {
                TepalNavigation()
            }
        }
    }
}
