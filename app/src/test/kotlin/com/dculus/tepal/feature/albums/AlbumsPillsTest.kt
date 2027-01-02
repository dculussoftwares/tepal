package com.dculus.tepal.feature.albums

import android.app.Application
import android.content.ComponentName
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.hasScrollToKeyAction
import androidx.test.core.app.ApplicationProvider
import com.dculus.tepal.R
import com.dculus.tepal.core.faces.FaceCrop
import com.dculus.tepal.core.media.AlbumOrigin
import com.dculus.tepal.core.media.item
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
import org.robolectric.annotation.GraphicsMode

/** The top of the Albums tab: the three tiles, the people and the covers. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w390dp-h844dp")
// Text must have its real width for the tiles to choose their layout.
@GraphicsMode(GraphicsMode.Mode.NATIVE)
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

    private val favourites = AlbumEntry(null, null, 3, item(1), 1, AlbumOrigin.Mine)

    private val face = FaceCrop(item(2), 0f, 0f, 1f, 1f)

    private fun show(places: Boolean = true, people: PeopleRow = PeopleRow.Find) = compose.setContent {
        TepalTheme {
            AlbumsContent(
                AlbumsUiState.Content(favourites, albums = emptyList()),
                onOpenAlbum = { done += if (it == null) "favourites" else "album" },
                onSeeAll = {},
                onOpenBin = { done += "bin" },
                onNewAlbum = {},
                onOpenSettings = {},
                onRetry = {},
                onOpenPlaces = { done += "places" }.takeIf { places },
                onOpenPeople = { done += "people" },
                people = people,
                onOpenPerson = { done += "person $it" },
            )
        }
    }

    private fun string(id: Int) = compose.activity.getString(id)

    private fun button(text: String) = compose.onNode(hasText(text) and hasClickAction())

    private fun tile(id: Int) = button(string(id))

    private fun bounds(id: Int) = tile(id).fetchSemanticsNode().boundsInRoot

    @Test
    fun `Favourites, Places and Bin stand side by side`() {
        show()

        assert(bounds(R.string.albums_favourites).right < bounds(R.string.albums_places).left)
        assert(bounds(R.string.albums_places).right < bounds(R.string.albums_bin).left)
        listOf(R.string.albums_favourites, R.string.albums_places, R.string.albums_bin).forEach {
            tile(it).assertHeightIsAtLeast(TepalSizes.MinTouchTarget).performClick()
        }
        assertEquals(listOf("favourites", "places", "bin"), done)
    }

    @Test
    fun `there is no Places tile until a place is known`() {
        show(places = false)

        compose.onNode(hasText(string(R.string.albums_places))).assertDoesNotExist()
        tile(R.string.albums_favourites).assertExists()
        tile(R.string.albums_bin).assertExists()
    }

    @Test
    fun `Favourites is shown once, and not again among My albums`() {
        show()

        compose.onAllNodes(
            hasText(string(R.string.albums_favourites)) or
                hasContentDescription(string(R.string.albums_favourites), substring = true),
        ).assertCountEquals(1)
        compose.onNode(hasText(string(R.string.albums_none_mine))).assertExists()
    }

    @Test
    fun `named people open their own page, and See all opens People`() {
        show(people = PeopleRow.Faces(listOf(NamedPerson(7, "Amma", face))))

        button("Amma").performClick()
        compose.onNode(hasContentDescription(string(R.string.albums_see_all_people))).performClick()

        assertEquals(listOf("person 7", "people"), done)
    }

    @Test
    fun `without face groups one card leads to People`() {
        show(people = PeopleRow.Find)

        button(string(R.string.albums_people_find)).performClick()

        assertEquals(listOf("people"), done)
        compose.onNode(hasContentDescription(string(R.string.albums_see_all_people))).assertDoesNotExist()
    }

    @Test
    fun `people without names get a card that asks for them`() {
        show(people = PeopleRow.Name)

        button(string(R.string.albums_people_name)).performClick()

        assertEquals(listOf("people"), done)
    }

    @Test
    fun `nothing can be tapped while it is not known what to show`() {
        show(people = PeopleRow.Unknown)

        compose.onNode(hasText(string(R.string.albums_people_find))).assertDoesNotExist()
    }

    @Test
    @Config(fontScale = 2f)
    fun `with text twice as large each tile has a line to itself`() {
        show()

        assert(bounds(R.string.albums_favourites).bottom <= bounds(R.string.albums_places).top)
        assert(bounds(R.string.albums_places).bottom <= bounds(R.string.albums_bin).top)
        compose.onNode(hasScrollToKeyAction()).performScrollToNode(hasText(string(R.string.albums_none_mine)))
        compose.onNode(hasText(string(R.string.albums_none_mine))).assertExists()
    }
}
