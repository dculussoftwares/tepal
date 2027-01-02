package com.dculus.tepal.feature.tools

import android.content.ComponentName
import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.dculus.tepal.R
import com.dculus.tepal.core.ui.TepalTheme
import com.dculus.tepal.core.ui.ToolRow
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class ToolsScreenTest {
    @get:Rule(order = 0)
    val activity = object : ExternalResource() {
        override fun before() {
            val app = RuntimeEnvironment.getApplication()
            shadowOf(app.packageManager).addActivityIfNotPresent(ComponentName(app, ComponentActivity::class.java))
        }
    }

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val opened = mutableListOf<String>()

    private fun text(id: Int) = ApplicationProvider.getApplicationContext<Context>().getString(id)

    private val tools = Tools(
        change = listOf(ToolCard("Collage", "Many in one", { opened += "collage" }) { Box {} }),
        more = listOf({ ToolRow(R.drawable.ic_bin, "Sweep", "Tidy", { opened += "sweep" }) }),
    )

    private fun show(tools: Tools, access: Boolean = true) =
        compose.setContent { TepalTheme { ToolsContent(tools, access, onSettings = {}) } }

    @Test
    fun `each tool opens, and a part without tools has no title`() {
        show(tools)
        compose.onNodeWithText("Collage").assertHasClickAction().performClick()
        compose.onNodeWithText("Sweep").performScrollTo().performClick()
        assertEquals(listOf("collage", "sweep"), opened)
        compose.onNodeWithText(text(R.string.tools_look_back)).assertDoesNotExist()
    }

    @Test
    fun `without access the tools give way to how to allow it`() {
        show(tools, access = false)
        compose.onNodeWithText("Collage").assertDoesNotExist()
        compose.onNodeWithText(text(R.string.photos_open_settings)).assertExists()
    }
}
