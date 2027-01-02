package com.dculus.tepal.feature.swipe

import android.content.ComponentName
import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.dculus.tepal.core.media.MediaItem
import com.dculus.tepal.core.media.item
import com.dculus.tepal.core.ui.TepalTheme
import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-rGB-w400dp-h900dp")
class SwipeScreensTest {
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

    private val may = PileKey.Month(YearMonth.of(2023, 11))
    private val items = (1L..3L).map { item(it) }
    private val decided = mutableListOf<Pair<Long, Boolean>>()
    private val binned = mutableListOf<List<Long>>()
    private val favourited = mutableListOf<Long>()
    private val opened = mutableListOf<String?>()
    private var notNow = 0
    private var rated = 0

    private val actions = SwipeActions(
        onDecide = { item, keep -> decided += item.id to keep },
        onFavourite = { favourited += it.id },
        onMoveToBin = { listed: List<MediaItem> -> binned += listed.map { it.id } },
        onNotNow = { notNow++ },
        onRate = { rated++ },
    )

    private fun show(page: SwipePage, pile: PileView, cleaned: Cleaned? = null) = compose.setContent {
        TepalTheme {
            SwipeContent(SwipeState.Content(page, emptyList(), pile, cleaned), asking = false, actions)
        }
    }

    private fun deck() = PileView(may, total = 3, cards = items, canUndo = false)

    @Test
    fun `the buttons decide the top card`() {
        show(SwipePage.Deck, deck())

        compose.onNodeWithContentDescription("Bin this one").performClick()
        compose.onNodeWithContentDescription("Keep this one").performClick()
        compose.onNodeWithContentDescription("Favourite and keep").performClick()

        assertEquals(listOf(1L to false, 1L to true), decided)
        assertEquals(listOf(1L), favourited)
    }

    @Test
    fun `a screen reader hears the item and can do everything from it`() {
        show(SwipePage.Deck, deck())

        val card = compose.onNodeWithContentDescription("1 of 3", substring = true).fetchSemanticsNode()
        val more = card.config[SemanticsActions.CustomActions]
        assertEquals(listOf("Keep this one", "Bin this one", "Favourite and keep"), more.map { it.label })
        compose.runOnUiThread { more[1].action() }

        assertEquals(listOf(1L to false), decided)
    }

    @Test
    fun `the list carries a heart for favourites, keeps on a tap and bins only by its button`() {
        val marked = listOf(items[0].copy(isFavourite = true), items[1])
        show(SwipePage.Review, PileView(may, total = 3, decided = 2, marked = marked))

        compose.onNodeWithContentDescription("Favourite. Keep the photo", substring = true).performClick()
        assertEquals(listOf(1L to true), decided)
        assertEquals(emptyList<List<Long>>(), binned)

        compose.onNodeWithText("Move 2 to the bin").performClick()
        assertEquals(listOf(listOf(1L, 2L)), binned)
    }

    @Test
    fun `the last page says what happened and asks for a rating only when told to`() {
        show(SwipePage.Done, PileView(may, total = 1, decided = 1), Cleaned(12, 5_000_000, true, askRating = true))

        compose.onNodeWithText("12 photos are in the bin. The space is free once the bin is emptied.").assertExists()
        compose.onNodeWithText("Rate on Google Play").performClick()
        compose.onNodeWithText("Not now").performClick()
        assertEquals(1 to 1, rated to notNow)
    }

    @Test
    fun `no question without being told to`() {
        show(SwipePage.Done, PileView(may), Cleaned(12, 5_000_000, true, askRating = false))
        compose.onNodeWithText("Would you rate Tepal?").assertDoesNotExist()
    }

    @Test
    fun `the large card offers a month, or says all done without a number`() {
        compose.setContent { TepalTheme { HeroCard(HeroState.Month(may, 412, items)) { opened += it } } }

        compose.onNodeWithText("412").assertExists()
        compose.onNodeWithText("Start").performClick()
        assertEquals(listOf<String?>("2023-11"), opened)
    }

    @Test
    fun `all done`() {
        compose.setContent { TepalTheme { HeroCard(HeroState.AllDone) {} } }
        compose.onNodeWithText("All done").assertExists()
        compose.onNodeWithText("Start").assertDoesNotExist()
    }

    @Test
    fun `no library, no card`() {
        compose.setContent { TepalTheme { HeroCard(HeroState.None) {} } }
        compose.onNodeWithText("Swipe to clean").assertDoesNotExist()
    }
}
