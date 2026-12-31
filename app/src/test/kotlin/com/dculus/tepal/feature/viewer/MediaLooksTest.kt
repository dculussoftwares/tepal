package com.dculus.tepal.feature.viewer

import android.app.Application
import android.content.ComponentName
import androidx.activity.ComponentActivity
import androidx.compose.material3.ButtonColors
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.test.core.app.ApplicationProvider
import com.dculus.tepal.core.ui.TepalColors
import com.dculus.tepal.core.ui.TepalLook
import com.dculus.tepal.core.ui.TepalMediaTheme
import com.dculus.tepal.core.ui.TepalTheme
import com.dculus.tepal.feature.editor.lightPill
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

/** The controls of the viewer and the editor are green in Day and Tepal, and neutral in Night. */
@RunWith(RobolectricTestRunner::class)
class MediaLooksTest {
    @get:Rule(order = 0)
    val activity = object : ExternalResource() {
        override fun before() {
            val app = ApplicationProvider.getApplicationContext<Application>()
            shadowOf(app.packageManager).addActivityIfNotPresent(ComponentName(app, ComponentActivity::class.java))
        }
    }

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<ComponentActivity>()

    private data class Controls(val outline: Color, val pill: Color, val onPill: Color)

    private fun controls(outline: Color, pill: ButtonColors) = Controls(outline, pill.containerColor, pill.contentColor)

    private val green = Controls(TepalColors.MutedTextOnDark, TepalColors.Background, TepalColors.Ink)
    private val night = Controls(TepalColors.NightMutedOnMedia, TepalColors.NightInk, TepalColors.NightOnInk)

    @Test
    fun `viewer and editor controls follow the look`() {
        val viewer = mutableMapOf<TepalLook, Controls>()
        val editor = mutableMapOf<TepalLook, Controls>()
        compose.setContent {
            TepalLook.entries.forEach { look ->
                TepalTheme(look) {
                    // The editor takes the app's theme as it is; the viewer wraps it.
                    editor[look] = controls((outline().brush as SolidColor).value, lightPill())
                    TepalMediaTheme { viewer[look] = controls((outline().brush as SolidColor).value, lightPill()) }
                }
            }
        }
        compose.waitForIdle()
        val expected = mapOf(TepalLook.Day to green, TepalLook.Night to night, TepalLook.Tepal to green)
        assertEquals(expected, viewer)
        assertEquals(expected, editor)
    }
}
