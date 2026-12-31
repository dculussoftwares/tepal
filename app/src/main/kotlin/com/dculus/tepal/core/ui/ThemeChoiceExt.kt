package com.dculus.tepal.core.ui

import android.app.Activity
import android.app.UiModeManager
import android.content.res.Resources
import android.os.Build
import androidx.compose.runtime.Composable
import com.dculus.tepal.R
import com.dculus.tepal.core.data.ThemeChoice

@Composable
fun ThemeChoice.look(): TepalLook = when (this) {
    ThemeChoice.System -> systemLook()
    ThemeChoice.Day -> TepalLook.Day
    ThemeChoice.Night -> TepalLook.Night
    ThemeChoice.Tepal -> TepalLook.Tepal
}

/**
 * Tells Android the choice, so that the splash screen of the next start already has the right colours. Android 11
 * cannot be told, and its splash screen follows the phone.
 */
fun Activity.applyTheme(theme: ThemeChoice) {
    // What shows for a moment when the window is resized or the app comes back.
    window.setBackgroundDrawableResource(
        if (theme == ThemeChoice.Night) R.color.window_background_black else R.color.window_background,
    )
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
    val mode = when (theme) {
        ThemeChoice.System -> UiModeManager.MODE_NIGHT_AUTO
        ThemeChoice.Day -> UiModeManager.MODE_NIGHT_NO
        ThemeChoice.Night, ThemeChoice.Tepal -> UiModeManager.MODE_NIGHT_YES
    }
    getSystemService(UiModeManager::class.java).setApplicationNightMode(mode)
    // Android knows only light and dark, and dark is green.
    splashScreen.setSplashScreenTheme(
        if (theme == ThemeChoice.Night) R.style.Theme_Tepal_Splash_Night else Resources.ID_NULL,
    )
}
