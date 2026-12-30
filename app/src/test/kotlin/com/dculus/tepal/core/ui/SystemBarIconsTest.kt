package com.dculus.tepal.core.ui

import android.app.Application
import android.content.ComponentName
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.core.view.WindowCompat
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class SystemBarIconsTest {
    @get:Rule(order = 0)
    val hostActivity = object : ExternalResource() {
        override fun before() {
            val app = ApplicationProvider.getApplicationContext<Application>()
            shadowOf(app.packageManager)
                .addActivityIfNotPresent(ComponentName(app, ComponentActivity::class.java))
        }
    }

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val controller get() = compose.activity.window.let { WindowCompat.getInsetsController(it, it.decorView) }
    private val now
        get() = compose.runOnIdle {
            controller.isAppearanceLightStatusBars to controller.isAppearanceLightNavigationBars
        }

    @Test
    fun `the newest screen wins whichever leaves first, and the start comes back`() {
        compose.runOnIdle {
            controller.isAppearanceLightStatusBars = true
            controller.isAppearanceLightNavigationBars = true
        }
        var viewer by mutableStateOf(true)
        var editor by mutableStateOf(false)
        compose.setContent {
            if (viewer) SystemBarIcons(darkStatus = false, darkNavigation = false)
            if (editor) SystemBarIcons(darkStatus = false, darkNavigation = true)
        }
        assertEquals(false to false, now)

        // To the editor: both for a moment, then the viewer leaves.
        editor = true
        assertEquals(false to true, now)
        viewer = false
        assertEquals(false to true, now)

        // And back.
        viewer = true
        assertEquals(false to false, now)
        editor = false
        assertEquals(false to false, now)

        viewer = false
        assertEquals(true to true, now)
    }

    @Test
    fun `a screen that leaves gives back the theme's icons, even when the theme came later`() {
        fun theme(darkIcons: Boolean) = compose.runOnIdle { compose.activity.window.setThemeBarIcons(darkIcons) }
        var green by mutableStateOf(true)
        theme(darkIcons = true)
        compose.setContent { if (green) SystemBarIcons(darkStatus = false, darkNavigation = false) }
        assertEquals(false to false, now)

        theme(darkIcons = false)
        green = false
        assertEquals(false to false, now)

        // Nor does a new theme take away what a screen on show asked for.
        green = true
        theme(darkIcons = true)
        assertEquals(false to false, now)
        green = false
        assertEquals(true to true, now)
    }
}
