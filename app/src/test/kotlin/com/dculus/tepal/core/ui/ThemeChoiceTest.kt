package com.dculus.tepal.core.ui

import android.app.Application
import android.content.ComponentName
import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.test.core.app.ApplicationProvider
import com.dculus.tepal.core.data.ThemeChoice
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
class ThemeChoiceTest {
    @get:Rule(order = 0)
    val activity = object : ExternalResource() {
        override fun before() {
            val app = ApplicationProvider.getApplicationContext<Application>()
            shadowOf(app.packageManager).addActivityIfNotPresent(ComponentName(app, ComponentActivity::class.java))
        }
    }

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<ComponentActivity>()

    private fun backgrounds(): Map<ThemeChoice, Color> {
        val seen = mutableMapOf<ThemeChoice, Color>()
        compose.setContent {
            ThemeChoice.entries.forEach { choice ->
                TepalTheme(choice.look()) { seen[choice] = MaterialTheme.colorScheme.background }
            }
        }
        compose.waitForIdle()
        return seen
    }

    private val chosen = mapOf(
        ThemeChoice.Day to TepalColors.Background,
        ThemeChoice.Night to TepalColors.NightBackground,
        ThemeChoice.Tepal to TepalColors.MediaBackground,
    )

    @Test
    @Config(qualifiers = "notnight")
    fun `on a light phone the phone's setting is Day`() {
        assertEquals(chosen + (ThemeChoice.System to TepalColors.Background), backgrounds())
    }

    @Test
    @Config(qualifiers = "night")
    fun `on a dark phone the phone's setting is Tepal, and the other choices stay as they are`() {
        assertEquals(chosen + (ThemeChoice.System to TepalColors.MediaBackground), backgrounds())
    }
}
