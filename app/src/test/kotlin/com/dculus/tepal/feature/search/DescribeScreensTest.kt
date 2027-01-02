package com.dculus.tepal.feature.search

import android.app.Application
import android.content.ComponentName
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.dculus.tepal.R
import com.dculus.tepal.core.data.SettingsStore
import com.dculus.tepal.core.describe.DescribeState
import com.dculus.tepal.core.describe.DescribeState.On.Activity
import com.dculus.tepal.core.describe.Described
import com.dculus.tepal.core.describe.FakeDescribeRepository
import com.dculus.tepal.core.media.item
import com.dculus.tepal.core.models.PackState
import com.dculus.tepal.core.models.PackState.Failed.Reason
import com.dculus.tepal.core.models.PackState.Getting.Wait
import com.dculus.tepal.core.search.SearchResult
import com.dculus.tepal.core.search.Suggestions
import com.dculus.tepal.core.ui.TepalSizes
import com.dculus.tepal.core.ui.TepalTheme
import com.dculus.tepal.core.ui.selection.FakeMedia
import com.dculus.tepal.core.ui.selection.SelectionState
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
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
class DescribeScreensTest {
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
    private val half = DescribeState.On(1_200, 20_000, Activity.Running)

    private fun draw(content: @Composable () -> Unit) = compose.setContent { TepalTheme(content = content) }

    private fun search(answer: Answer, look: DescribeLook, card: FacesCard? = null) = draw {
        SearchContent(
            SearchUiState.Content(partial = false, answer),
            query = "",
            onQuery = { done += "query $it" },
            selection = SelectionState(),
            actions = SearchActions(
                onOpen = { item, words -> done += "open ${item.id} $words" },
                onOpenDescribed = { item, ids -> done += "described ${item.id} $ids" },
                onDescribe = { done += "describe" },
                onCloseDescribeCard = { done += "close" },
            ),
            facesCard = card,
            describe = look,
        )
    }

    private fun page(state: DescribeState, failed: Boolean = false) = draw {
        DescribeContent(
            DescribeUi(state, spaceUsed = 90_000_000, deleteFailed = failed),
            DescribeActions(
                onBack = { done += "back" },
                onTurnOn = { done += "on" },
                onTurnOff = { done += "off" },
                onConfirmDownload = { done += "confirm" },
                onOnlyWhileCharging = { done += "charging $it" },
            ),
        )
    }

    private fun text(id: Int) = compose.activity.getString(id)

    private fun press(id: Int) = compose.onNode(hasText(text(id)) and hasClickAction()).performScrollTo().performClick()

    private fun says(words: String) = compose.onNode(hasText(words)).assertExists()

    @Test
    fun `the card opens the page, can be closed, and is the only card`() {
        search(Answer.Start(Suggestions()), DescribeLook(DescribeState.Off, card = true), FacesCard.Offer)
        compose.onNode(hasText(text(R.string.search_faces_title))).assertDoesNotExist()
        press(R.string.describe_card_see)
        compose.onNode(hasContentDescription(text(R.string.describe_card_close)))
            .assertHeightIsAtLeast(TepalSizes.MinTouchTarget).assertWidthIsAtLeast(TepalSizes.MinTouchTarget).performClick()

        assertEquals(listOf("describe", "close"), done)
    }

    @Test
    fun `examples are searched for, and the progress leads to the page`() {
        search(Answer.Start(Suggestions()), DescribeLook(half, examples = listOf("Food")))
        compose.onNode(hasText("Food") and hasClickAction()).performClick()
        compose.onNode(hasText("1,200 of 20,000 photos checked") and hasClickAction()).performClick()

        assertEquals(listOf("query Food", "describe"), done)
    }

    @Test
    fun `best and less sure results are apart, and open as what was found`() {
        val found = Described(best = listOf(item(7)), maybe = listOf(item(8), item(9)))
        search(Answer.Found("cat", SearchResult(emptyList()), found), DescribeLook(half))

        compose.onNode(isHeading() and hasText(text(R.string.describe_best))).assertExists()
        compose.onNode(isHeading() and hasText(text(R.string.describe_maybe))).assertExists()
        says("1 photo")
        says(text(R.string.describe_maybe_hint))
        says("Found by description in the 1,200 of 20,000 photos checked so far.")
        // No "0 items" above them.
        compose.onNode(hasText("0 items")).assertDoesNotExist()
        compose.onAllNodes(hasContentDescription("Photo", substring = true) and hasClickAction())[0].performClick()

        assertEquals(listOf("described 7 [7, 8, 9]"), done)
    }

    @Test
    fun `sure results open as a search`() {
        val found = Described(maybe = listOf(item(8)))
        search(Answer.Found("cat", SearchResult(listOf(item(3))), found), DescribeLook(half))
        says("1 item")
        compose.onAllNodes(hasContentDescription("Photo", substring = true) and hasClickAction())[0].performClick()

        assertEquals(listOf("open 3 cat"), done)
    }

    @Test
    fun `it asks first, and says what it needs`() {
        page(DescribeState.Off)
        says(text(R.string.describe_intro_body))
        compose.onNode(hasText(text(R.string.describe_intro_download))).assertExists()
        press(R.string.describe_turn_on)
        press(R.string.describe_not_now)

        assertEquals(listOf("on", "back"), done)
    }

    @Test
    fun `Google Play's question can be answered`() {
        page(DescribeState.Getting(PackState.Getting(9_000_000, 72_000_000, Wait.Confirmation)))
        says("9 MB")
        press(R.string.describe_confirm_download)

        assertEquals(listOf("confirm"), done)
    }

    @Test
    fun `a failed download can be tried again`() {
        page(DescribeState.Getting(PackState.Failed(Reason.NoNetwork)))
        says(text(R.string.describe_failed_network_title))
        press(R.string.describe_try_again)

        assertEquals(listOf("on"), done)
    }

    @Test
    fun `a copy that is not from Google Play cannot try again`() {
        page(DescribeState.Getting(PackState.Failed(Reason.NotFromPlay)))
        says(text(R.string.describe_failed_play_title))
        compose.onNode(hasText(text(R.string.describe_try_again))).assertDoesNotExist()
    }

    @Test
    fun `turning off asks once`() {
        page(half)
        says("1,200")
        compose.onNode(isToggleable()).assertIsOn().performScrollTo().performClick()
        press(R.string.describe_off)
        assertEquals(listOf("charging false"), done)
        compose.onNode(hasText(text(R.string.describe_off_confirm)) and hasClickAction()).performClick()

        assertEquals(listOf("charging false", "off"), done)
    }

    @Test
    fun `it says when not everything could be deleted`() {
        page(DescribeState.Off, failed = true)
        says(text(R.string.describe_off_failed))
    }

    @Test
    fun `after turning off it goes back, and does not ask again at once`() {
        val describe = FakeDescribeRepository(half)
        val settings = SettingsStore({ File.createTempFile("describe", ".preferences_pb").apply { delete() } }, CoroutineScope(Dispatchers.Unconfined))
        val model = DescribeViewModel(describe, settings, FakeMedia())
        draw { DescribePage(model) { done += "back" } }
        press(R.string.describe_off)
        compose.onNode(hasText(text(R.string.describe_off_confirm)) and hasClickAction()).performClick()
        compose.waitUntil(5_000) { done.isNotEmpty() }

        assertEquals(listOf("back"), done)
        assertEquals(listOf("turnOff"), describe.calls)
        compose.onNode(hasText(text(R.string.describe_turn_on))).assertDoesNotExist()
    }
}
