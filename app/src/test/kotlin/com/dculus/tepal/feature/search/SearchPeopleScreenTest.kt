package com.dculus.tepal.feature.search

import android.app.Application
import android.content.ComponentName
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.dculus.tepal.R
import com.dculus.tepal.core.faces.person
import com.dculus.tepal.core.media.item
import com.dculus.tepal.core.search.SearchResult
import com.dculus.tepal.core.search.Suggestions
import com.dculus.tepal.core.ui.TepalSizes
import com.dculus.tepal.core.ui.TepalTheme
import com.dculus.tepal.core.ui.selection.SelectionState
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
class SearchPeopleScreenTest {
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
    private val amma = person(5, "Amma", item(1), item(2))

    private fun show(answer: Answer, card: FacesCard? = null) = compose.setContent {
        TepalTheme {
            SearchContent(
                SearchUiState.Content(partial = false, answer),
                query = "",
                onQuery = { done += "query $it" },
                selection = SelectionState(),
                actions = SearchActions(
                    onOpenPerson = { done += "person $it" },
                    onOpenPeople = { done += "people" },
                    onCloseFacesCard = { done += "close" },
                ),
                facesCard = card,
            )
        }
    }

    private fun text(id: Int) = compose.activity.getString(id)

    private fun close() = compose.onNode(hasContentDescription(text(R.string.search_faces_close)))

    @Test
    fun `the offer leads to People and can be closed`() {
        show(Answer.Start(Suggestions()), FacesCard.Offer)

        compose.onNode(isHeading() and hasText(text(R.string.search_faces_title))).assertExists()
        compose.onNode(hasText(text(R.string.search_faces_see))).performClick()
        close().assertHeightIsAtLeast(TepalSizes.MinTouchTarget).assertWidthIsAtLeast(TepalSizes.MinTouchTarget)
        close().performClick()

        assertEquals(listOf("people", "close"), done)
    }

    @Test
    fun `the reminder to name people leads to People and can be closed`() {
        show(Answer.Start(Suggestions()), FacesCard.NamePeople)

        compose.onNode(hasText(text(R.string.search_faces_name)) and hasClickAction()).performClick()
        close().performClick()

        assertEquals(listOf("people", "close"), done)
    }

    @Test
    fun `a suggested face searches for the name`() {
        show(Answer.Start(Suggestions(people = listOf(amma))))

        compose.onNode(isHeading() and hasText(text(R.string.search_people))).assertExists()
        compose.onNode(hasText("Amma") and hasClickAction()).performClick()

        assertEquals(listOf("query Amma"), done)
    }

    @Test
    fun `a found person opens their page`() {
        show(Answer.Found("amma", SearchResult(amma.items, people = listOf(amma))))

        compose.onNode(isHeading() and hasText(text(R.string.search_people))).assertExists()
        compose.onNode(hasText("Amma") and hasText("2 photos") and hasClickAction()).performClick()

        assertEquals(listOf("person 5"), done)
    }
}
