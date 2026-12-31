package com.dculus.tepal.feature.albums

import android.app.Application
import android.content.ComponentName
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.performClick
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
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h800dp")
class AlbumsPillsTest {
    // A bare activity to draw into; the app's manifest does not declare one.
    @get:Rule(order = 0)
    val activity = object : ExternalResource() {
        override fun before() {
            val app = ApplicationProvider.getApplicationContext<Application>()
            shadowOf(app.packageManager).addActivityIfNotPresent(ComponentName(app, ComponentActivity::class.java))
        }
    }

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val done = mutableListOf<String>()

    private fun show(places: Boolean) = compose.setContent {
        TepalTheme {
            AlbumsContent(
                AlbumsUiState.Content(favourites = null, albums = emptyList()),
                onOpenAlbum = {},
                onSeeAll = {},
                onOpenBin = { done += "bin" },
                onNewAlbum = {},
                onOpenSettings = {},
                onRetry = {},
                onOpenPlaces = { done += "places" }.takeIf { places },
                onOpenPeople = { done += "people" },
            )
        }
    }

    private fun pill(id: Int) = compose.onNode(hasText(compose.activity.getString(id)) and hasClickAction())

    private fun left(id: Int) = pill(id).fetchSemanticsNode().boundsInRoot.left

    @Test
    fun `People is first, before Places and Bin`() {
        show(places = true)

        assert(left(R.string.albums_people) < left(R.string.albums_places))
        assert(left(R.string.albums_places) < left(R.string.albums_bin))
        listOf(R.string.albums_people, R.string.albums_places, R.string.albums_bin).forEach {
            pill(it).assertHeightIsAtLeast(TepalSizes.MinTouchTarget).performClick()
        }
        assertEquals(listOf("people", "places", "bin"), done)
    }

    @Test
    fun `People is there when no place is known`() {
        show(places = false)

        pill(R.string.albums_people).performClick()

        assertEquals(listOf("people"), done)
    }
}
