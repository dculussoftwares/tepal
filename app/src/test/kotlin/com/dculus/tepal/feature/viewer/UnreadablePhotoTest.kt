package com.dculus.tepal.feature.viewer

import android.app.Application
import android.content.ComponentName
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.dculus.tepal.R
import com.dculus.tepal.core.ui.TepalSizes
import com.dculus.tepal.core.ui.TepalTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class UnreadablePhotoTest {
    @get:Rule(order = 0)
    val activity = object : ExternalResource() {
        override fun before() {
            val app = ApplicationProvider.getApplicationContext<Application>()
            shadowOf(app.packageManager).addActivityIfNotPresent(ComponentName(app, ComponentActivity::class.java))
        }
    }

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<ComponentActivity>()

    private var asked = 0

    private fun show(needed: Boolean) =
        compose.setContent { TepalTheme { UnreadablePhoto(LocationAccess(needed) { asked++ }, onTap = {}) } }

    private fun text(id: Int) = compose.activity.getString(id)

    @Test
    fun `without the location permission it asks for it instead of calling the file damaged`() {
        show(needed = true)

        compose.onNode(hasText(text(R.string.viewer_needs_location))).assertExists()
        compose.onNode(hasText(text(R.string.viewer_cannot_open))).assertDoesNotExist()
        compose.onNode(hasText(text(R.string.viewer_allow_location)) and hasClickAction())
            .performScrollTo()
            .assertHeightIsAtLeast(TepalSizes.ButtonHeight)
            .performClick()

        assertEquals(1, asked)
    }

    @Test
    fun `with the permission a file that will not open may be damaged`() {
        show(needed = false)

        compose.onNode(hasText(text(R.string.viewer_cannot_open))).assertExists()
        compose.onNode(hasText(text(R.string.viewer_allow_location))).assertDoesNotExist()
    }
}
