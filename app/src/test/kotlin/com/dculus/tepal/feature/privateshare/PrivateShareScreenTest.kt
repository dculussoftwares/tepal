package com.dculus.tepal.feature.privateshare

import android.content.ComponentName
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.dculus.tepal.core.media.item
import com.dculus.tepal.core.ui.TepalTheme
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@Suppress("DEPRECATION")
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w400dp-h860dp")
class PrivateShareScreenTest {
    @get:Rule(order = 0)
    val activity = object : ExternalResource() {
        override fun before() {
            val app = app()
            shadowOf(app.packageManager).addActivityIfNotPresent(ComponentName(app, ComponentActivity::class.java))
        }
    }

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<ComponentActivity>()

    private fun show(ui: ShareUi) = compose.setContent {
        TepalTheme { PrivateShareContent(ui, {}, {}, { _, _ -> }, { null }, {}, {}, {}) }
    }

    private val ready = ShareUi(loading = false, photos = listOf(item(1), item(2)))

    @Test
    fun `the switches are as designed and the photos can be shared`() {
        show(ready)

        compose.onNodeWithText("Remove the place").assertIsOn()
        compose.onNodeWithText("Remove camera details").assertIsOn()
        compose.onNodeWithText("Change the file names").assertIsOn()
        compose.onNodeWithText("Blur faces").assertIsOff()
        compose.onNodeWithText("Share 2 photos").assertIsEnabled()
    }

    @Test
    fun `with blurring on, sharing waits for the finder`() {
        show(ready.copy(options = ShareOptions(blurFaces = true)))

        compose.onNodeWithText("Looking for faces, 1 of 2").assertExists()
        compose.onNodeWithText("Check the photo", substring = true).assertExists()
        compose.onNodeWithText("Share 2 photos").assertIsNotEnabled()
    }
}
