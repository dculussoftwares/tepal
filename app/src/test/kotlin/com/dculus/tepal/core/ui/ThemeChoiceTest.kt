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
                TepalTheme(darkTheme = choice.isDark()) { seen[choice] = MaterialTheme.colorScheme.background }
            }
        }
        compose.waitForIdle()
        return seen
    }

    @Test
    @Config(qualifiers = "notnight")
    fun `on a light phone only the dark choice is dark`() {
        val light = TepalColors.Background
        assertEquals(
            mapOf(ThemeChoice.System to light, ThemeChoice.Light to light, ThemeChoice.Dark to TepalColors.MediaBackground),
            backgrounds(),
        )
    }

    @Test
    @Config(qualifiers = "night")
    fun `on a dark phone only the light choice is light`() {
        val dark = TepalColors.MediaBackground
        assertEquals(
            mapOf(ThemeChoice.System to dark, ThemeChoice.Light to TepalColors.Background, ThemeChoice.Dark to dark),
            backgrounds(),
        )
    }
}
