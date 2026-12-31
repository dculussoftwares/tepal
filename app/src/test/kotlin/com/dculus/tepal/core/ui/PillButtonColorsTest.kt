package com.dculus.tepal.core.ui

import android.app.Application
import android.content.ComponentName
import androidx.activity.ComponentActivity
import androidx.compose.material3.ButtonColors
import androidx.compose.runtime.key
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class PillButtonColorsTest {
    // A bare activity to draw into; the app's manifest does not declare one.
    @get:Rule(order = 0)
    val activity = object : ExternalResource() {
        override fun before() {
            val application = ApplicationProvider.getApplicationContext<Application>()
            shadowOf(application.packageManager)
                .addActivityIfNotPresent(ComponentName(application, ComponentActivity::class.java))
        }
    }

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun `the button on the hero colour is white in Day and Tepal, and follows Night`() {
        val colors = mutableMapOf<TepalLook, ButtonColors>()
        compose.setContent {
            TepalLook.entries.forEach { look ->
                key(look) { TepalTheme(look) { colors[look] = PillButtonColors.onHero() } }
            }
        }
        compose.waitForIdle()

        val white = ButtonColors(TepalColors.Surface, TepalColors.Ink, TepalColors.Surface, TepalColors.MutedText)
        assertEquals(white, colors[TepalLook.Day])
        assertEquals(white, colors[TepalLook.Tepal])
        assertEquals(
            ButtonColors(
                TepalColors.NightInk,
                TepalColors.NightOnInk,
                TepalColors.NightInk,
                TepalColors.NightMutedText,
            ),
            colors[TepalLook.Night],
        )
    }
}
