package com.dculus.tepal.feature.photos

import android.app.Application
import android.content.ComponentName
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.geometry.Offset
import androidx.test.core.app.ApplicationProvider
import com.dculus.tepal.R
import com.dculus.tepal.core.media.MediaItem
import com.dculus.tepal.core.media.item
import com.dculus.tepal.core.ui.TepalTheme
import com.dculus.tepal.core.ui.selection.SelectionState
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

private const val DAY = 24 * 60 * 60 * 1000L
private const val NOON = 1_750_000_000_000L

/** A newest day of eight, so it has the mosaic, then a day of three. Ids run in the order shown. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w390dp-h900dp")
class PhotosSelectionTest {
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

    private val selection = SelectionState()
    private val opened = mutableListOf<MediaItem>()
    private val timeline = Timeline.of(
        (1L..8L).map { item(it, takenAt = NOON - it) } + (9L..11L).map { item(it, takenAt = NOON - DAY - it) },
        ZoneOffset.UTC,
    )

    private fun show() = compose.setContent {
        TepalTheme {
            PhotosContent(
                PhotosUiState.Content(timeline, partial = false),
                canAskAgain = false,
                canChooseSome = true,
                actions = PhotosActions(onOpen = { opened += it }),
                selection = selection,
            )
        }
    }

    private fun text(id: Int) = compose.activity.getString(id)

    private fun tiles() = compose.onAllNodesWithContentDescription("Photo,", substring = true)

    private fun centre(tile: Int): Offset = tiles()[tile].fetchSemanticsNode().boundsInRoot.center

    /** Long presses on one tile and drags to another, both by their place on screen. */
    private fun drag(places: List<Offset>) {
        compose.onRoot().performTouchInput {
            down(places.first())
            advanceEventTime(1_000)
            move()
            places.drop(1).forEach {
                advanceEventTime(100)
                moveTo(it)
            }
            up()
        }
        compose.waitForIdle()
    }

    @Test
    fun `the select button starts with nothing, then tapping toggles instead of opening`() {
        show()

        compose.onNode(hasContentDescription(text(R.string.select_photos))).performClick()
        compose.onNode(hasText(text(R.string.select_nothing))).assertExists()
        tiles()[0].assertIsOff().performClick()
        tiles()[0].assertIsOn()

        assertEquals(setOf(1L), selection.ids)
        assertTrue(opened.isEmpty())
    }

    @Test
    fun `the theme button is away while selecting`() {
        show()
        val theme = hasContentDescription("Theme:", substring = true)
        compose.onNode(theme).assertExists()

        compose.onNode(hasContentDescription(text(R.string.select_photos))).performClick()

        compose.onNode(theme).assertDoesNotExist()
    }

    @Test
    fun `a long press selects and does not also open or toggle back`() {
        show()

        drag(listOf(centre(4)))

        assertTrue(selection.active)
        assertEquals(setOf(5L), selection.ids)
        assertTrue(opened.isEmpty())
    }

    @Test
    fun `dragging from the mosaic over its parts selects what is between`() {
        show()

        // The large tile, then the lower of the two beside it.
        drag(listOf(centre(0), centre(1), centre(2)))
        assertEquals(setOf(1L, 2L, 3L), selection.ids)

        selection.stop()
        compose.waitForIdle()
        drag(listOf(centre(2), centre(1)))
        assertEquals(setOf(2L, 3L), selection.ids)
    }

    @Test
    fun `dragging across a day header takes both days`() {
        show()

        drag(listOf(centre(6), centre(9)))

        assertEquals((7L..10L).toSet(), selection.ids)
    }

    @Test
    fun `a short drag scrolls and selects nothing`() {
        show()
        val from = centre(3)

        compose.onRoot().performTouchInput { swipe(from, from - Offset(0f, 200f), durationMillis = 100) }
        compose.waitForIdle()

        assertFalse(selection.active)
    }

    @Test
    fun `a day can be selected and cleared from its header`() {
        show()
        selection.start()
        compose.waitForIdle()
        val dayButtons = compose.onAllNodes(hasClickAction() and hasContentDescription("Select all of", substring = true))

        dayButtons[0].performClick()
        assertEquals((1L..8L).toSet(), selection.ids)

        compose.onNode(hasClickAction() and hasContentDescription("Clear ", substring = true)).performClick()
        assertTrue(selection.ids.isEmpty())
        assertTrue(selection.active)
    }

    @Test
    fun `select all, clear and close`() {
        show()
        selection.start()

        compose.onNode(hasClickAction() and hasText(text(R.string.select_all))).performClick()
        compose.onNode(hasText("11 selected")).assertExists()
        compose.onNode(hasText(text(R.string.select_clear))).performClick()
        compose.onNode(hasText(text(R.string.select_nothing))).assertExists()
        compose.onNode(hasContentDescription(text(R.string.select_stop))).performClick()

        assertFalse(selection.active)
    }

    @Test
    fun `screen readers can select without long press or drag`() {
        show()

        val node = tiles()[5]
        node.assert(SemanticsMatcher.keyIsDefined(SemanticsActions.OnLongClick))
        val action = node.fetchSemanticsNode().config.getOrNull(SemanticsActions.CustomActions)!!.single()
        assertEquals(text(R.string.select_action), action.label)
        node.performSemanticsAction(SemanticsActions.OnLongClick)

        assertEquals(setOf(6L), selection.ids)
    }

    @Test
    fun `months and years give way to days while selecting, and come back`() {
        show()
        compose.onNode(hasClickAction() and hasText(text(R.string.photos_years))).performClick()
        compose.onNode(hasContentDescription(text(R.string.select_photos))).performClick()

        compose.onNode(hasText(text(R.string.select_hint))).assertExists()
        compose.onNode(hasText(text(R.string.photos_years))).assertDoesNotExist()
        tiles()[0].assertExists()

        compose.onNode(hasContentDescription(text(R.string.select_stop))).performClick()
        compose.onNode(hasText("2025", substring = true) and hasClickAction()).assertExists()
    }
}
