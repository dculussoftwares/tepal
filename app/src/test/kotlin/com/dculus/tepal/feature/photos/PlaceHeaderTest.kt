package com.dculus.tepal.feature.photos

import android.app.Application
import android.content.ComponentName
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.test.core.app.ApplicationProvider
import com.dculus.tepal.core.media.item
import com.dculus.tepal.core.places.Place
import com.dculus.tepal.core.places.PlaceName
import com.dculus.tepal.core.ui.TepalTheme
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w400dp-h900dp")
class PlaceHeaderTest {
    // A bare activity to draw into; the app's manifest does not declare one.
    @get:Rule(order = 0)
    val activity = object : ExternalResource() {
        override fun before() {
            val app = ApplicationProvider.getApplicationContext<Application>()
            shadowOf(app.packageManager)
                .addActivityIfNotPresent(ComponentName(app, ComponentActivity::class.java))
        }
    }

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun `a day's place appears in its header without moving anything`() {
        val library = Timeline.of((1L..3L).map { item(it) }, ZoneOffset.UTC)
        val name = PlaceName.of(Place(1, "Munnar", "Kerala", "IN", "India"), setOf("IN"))
        var names by mutableStateOf(emptyMap<Long, PlaceName>())
        compose.setContent {
            TepalTheme {
                PhotosContent(
                    PhotosUiState.Content(library, partial = false),
                    canAskAgain = false,
                    canChooseSome = true,
                    actions = PhotosActions(),
                    placeNames = { names },
                )
            }
        }
        val header = isHeading() and hasText("November", substring = true)
        val before = compose.onNode(header).getUnclippedBoundsInRoot()

        names = mapOf(1L to name)
        compose.waitForIdle()

        val after = compose.onNode(isHeading() and hasText("Munnar, Kerala", substring = true))
        assertEquals(before, after.getUnclippedBoundsInRoot())
    }
}
