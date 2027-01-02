package com.dculus.tepal.feature.memories

import android.content.ComponentName
import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeRight
import androidx.test.core.app.ApplicationProvider
import com.dculus.tepal.R
import com.dculus.tepal.core.media.item
import com.dculus.tepal.core.memories.HiddenThing
import com.dculus.tepal.core.memories.Memories
import com.dculus.tepal.core.memories.Memory
import com.dculus.tepal.core.ui.TepalTheme
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

private fun memory(years: Int, place: String?, vararg ids: Long) =
    ids.map { item(it) }.let { Memory(years, it, it, it.first(), place) }

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w400dp-h900dp")
class MemoriesScreensTest {
    @get:Rule(order = 0)
    val activity = object : ExternalResource() {
        override fun before() {
            val app = RuntimeEnvironment.getApplication()
            shadowOf(app.packageManager).addActivityIfNotPresent(ComponentName(app, ComponentActivity::class.java))
        }
    }

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val done = mutableListOf<String>()

    private fun text(id: Int) = ApplicationProvider.getApplicationContext<Context>().getString(id)

    private val actions = StoryActions(
        onClose = { done += "close" },
        onNext = { done += "next" },
        onPrevious = { done += "previous" },
        onShare = { done += "share ${it.id}" },
        onView = { ids, id -> done += "view $ids $id" },
        onShowLess = { done += "less" },
        onHide = { done += "hide ${it.kind}" },
    )

    private fun story(choices: List<HiddenThing>? = null) {
        val state = StoryState.Showing(false, memory(3, "Munnar", 1, 2), 0, choices)
        compose.setContent { TepalTheme { StoryContent(state, autoAdvance = false, actions) } }
    }

    @Test
    fun `the row has a card for each year, and a title only for This week`() {
        val memories = Memories(list = listOf(memory(1, "Munnar", 1), memory(3, null, 2)))
        compose.setContent { TepalTheme { MemoriesRow(memories, { done += "open $it" }) } }

        compose.onNode(hasContentDescription("On this day, 1 year ago, Munnar")).performClick()

        compose.onNodeWithText(text(R.string.memories_week)).assertDoesNotExist()
        assertEquals(listOf("open 1"), done)
    }

    @Test
    fun `This week is said on the row`() {
        val memories = Memories(week = true, list = listOf(memory(1, null, 1)))
        compose.setContent { TepalTheme { MemoriesRow(memories, {}) } }

        compose.onNodeWithText(text(R.string.memories_week)).assertExists()
    }

    @Test
    fun `the story can be moved, shared, opened and closed by name`() {
        story()

        compose.onNodeWithContentDescription(text(R.string.memories_next)).performClick()
        compose.onNodeWithText(text(R.string.memories_share)).performClick()
        compose.onNodeWithText(text(R.string.memories_show_less)).performClick()
        compose.onNodeWithContentDescription(text(R.string.memories_open)).performClick()
        compose.onNodeWithContentDescription(text(R.string.memories_close)).performClick()

        compose.onNodeWithText("Munnar").assertExists()
        assertEquals(listOf("share 1", "less", "view [1, 2] 1", "close"), done.filter { it != "next" })
    }

    @Test
    fun `a tap on the left goes back, on the rest it goes on, and holding does neither`() {
        story()

        compose.onNodeWithContentDescription(text(R.string.memories_previous)).performTouchInput { click() }
        compose.onNodeWithContentDescription(text(R.string.memories_next)).performTouchInput { click() }
        compose.onNodeWithContentDescription(text(R.string.memories_next)).performTouchInput { longClick() }
        compose.onNodeWithContentDescription(text(R.string.memories_next)).performTouchInput { swipeRight() }

        assertEquals(listOf("previous", "next", "previous"), done)
    }

    @Test
    fun `the sheet offers what can be hidden`() {
        story(listOf(HiddenThing.day(LocalDate.parse("2024-01-02")), HiddenThing(HiddenThing.Kind.Person, "1", "Priya")))

        compose.onNodeWithText("Hide Priya").performScrollTo().performClick()

        compose.onAllNodes(hasContentDescription(text(R.string.memories_hide_place))).assertCountEquals(0)
        assertEquals(listOf("hide Person"), done)
    }

    @Test
    fun `hidden things can be shown again`() {
        val things = listOf(HiddenThing.day(LocalDate.parse("2024-01-02")))
        compose.setContent { TepalTheme { HiddenContent(things, {}, { done += "again ${it.key}" }) } }

        compose.onNode(hasContentDescription("Show January 2, 2024 again")).performClick()

        assertEquals(listOf("again 2024-01-02"), done)
    }
}
