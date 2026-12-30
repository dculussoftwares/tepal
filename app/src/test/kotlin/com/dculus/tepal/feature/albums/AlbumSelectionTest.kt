package com.dculus.tepal.feature.albums

import android.content.ComponentName
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import com.dculus.tepal.R
import com.dculus.tepal.core.media.MediaItem
import com.dculus.tepal.core.ui.TepalTheme
import com.dculus.tepal.core.ui.selection.SelectionState
import com.dculus.tepal.core.ui.selection.items
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

/** Selecting on an album page. */
@RunWith(RobolectricTestRunner::class)
class AlbumSelectionTest {
    @get:Rule(order = 0)
    val activity = object : ExternalResource() {
        override fun before() {
            val app = RuntimeEnvironment.getApplication()
            shadowOf(app.packageManager)
                .addActivityIfNotPresent(ComponentName(app, ComponentActivity::class.java))
        }
    }

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val selection = SelectionState()
    private val opened = mutableListOf<MediaItem>()
    private var photos by mutableStateOf(items(1L..3L))

    private fun show() = compose.setContent {
        TepalTheme {
            AlbumContent(
                state = AlbumUiState.Content("Trip", photos, null, null),
                selection = selection,
                isFavourites = true,
                canAdd = false,
                onBack = {},
                onOpen = { opened += it },
                onAddPhotos = {},
            )
        }
    }

    private fun tiles() = compose.onAllNodesWithContentDescription("Photo,", substring = true)

    @Test
    fun `a long press selects, and tapping then toggles instead of opening`() {
        show()
        tiles()[0].performTouchInput { longClick() }
        assertEquals(setOf(photos[0].id), selection.ids)

        tiles()[1].performClick()
        assertEquals(setOf(photos[0].id, photos[1].id), selection.ids)
        assertTrue(opened.isEmpty())
    }

    @Test
    fun `the button in the header starts with nothing selected`() {
        show()
        compose.onNodeWithContentDescription(compose.activity.getString(R.string.select_photos)).performClick()

        assertTrue(selection.active)
        assertTrue(selection.ids.isEmpty())
    }

    @Test
    fun `a photo that leaves the album does not stay selected`() {
        show()
        selection.add(photos.map { it.id })
        compose.waitForIdle()

        photos = photos.drop(1)
        compose.waitForIdle()

        assertEquals(photos.map { it.id }.toSet(), selection.ids)
    }

    @Test
    fun `an album that lost everything stops selecting`() {
        show()
        selection.add(photos.map { it.id })
        photos = emptyList()
        compose.waitForIdle()

        assertFalse(selection.active)
    }
}
