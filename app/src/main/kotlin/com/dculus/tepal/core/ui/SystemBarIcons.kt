package com.dculus.tepal.core.ui

import android.view.Window
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsControllerCompat
import java.util.WeakHashMap

private class BarIcons(val darkStatus: Boolean, val darkNavigation: Boolean)

/** What each screen on show asks for, oldest first. The first entry is the theme's. Main thread only. */
private val asked = WeakHashMap<Window, MutableList<BarIcons>>()

/**
 * Sets whether the system bar icons are dark while this is on screen. While one screen replaces another both are
 * shown for a moment and the old one leaves last, so the newest always wins, whatever the order they leave in.
 *
 * Asks again when [key] changes.
 */
@Composable
fun SystemBarIcons(darkStatus: Boolean, darkNavigation: Boolean, key: Any? = null) {
    val window = LocalActivity.current?.window ?: return
    DisposableEffect(window, darkStatus, darkNavigation, key) {
        // The compat controller: on Android 11 the platform call cannot clear what edge to edge has set.
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        val all = asked.getOrPut(window) {
            mutableListOf(
                BarIcons(controller.isAppearanceLightStatusBars, controller.isAppearanceLightNavigationBars),
            )
        }
        val mine = BarIcons(darkStatus, darkNavigation)
        all += mine
        controller.show(mine)
        onDispose {
            all -= mine
            controller.show(all.last())
            if (all.size == 1) asked.remove(window)
        }
    }
}

/** What the app's theme needs. A screen on show that asked for something else keeps it until it leaves. */
fun Window.setThemeBarIcons(dark: Boolean) {
    val controller = WindowCompat.getInsetsController(this, decorView)
    val theme = BarIcons(darkStatus = dark, darkNavigation = dark)
    val all = asked[this]
    all?.set(0, theme)
    controller.show(all?.last() ?: theme)
}

private fun WindowInsetsControllerCompat.show(icons: BarIcons) {
    isAppearanceLightStatusBars = icons.darkStatus
    isAppearanceLightNavigationBars = icons.darkNavigation
}
