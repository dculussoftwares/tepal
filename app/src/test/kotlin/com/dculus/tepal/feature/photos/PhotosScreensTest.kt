package com.dculus.tepal.feature.photos

import android.app.Application
import android.content.ComponentName
import androidx.activity.ComponentActivity
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.dculus.tepal.R
import com.dculus.tepal.core.data.ThemeChoice
import com.dculus.tepal.core.media.MediaItem
import com.dculus.tepal.core.media.item
import com.dculus.tepal.core.ui.LOADING_DELAY_MILLIS
import com.dculus.tepal.core.ui.TepalSizes
import com.dculus.tepal.core.ui.TepalTheme
import com.dculus.tepal.core.ui.TepalThemeListSizes
import com.dculus.tepal.core.ui.selection.SelectionState
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.rules.ExternalResource
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w400dp-h900dp")
class PhotosScreensTest {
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

    private val pressed = mutableListOf<String>()
    private val opened = mutableListOf<MediaItem>()

    private fun actions(camera: Boolean = true) = PhotosActions(
        onOpen = { opened += it },
        onAskAccess = { pressed += "ask" },
        onTheme = { pressed += "theme $it" },
        onAllowAll = { pressed += "allowAll" },
        onOpenSettings = { pressed += "settings" },
        onRetry = { pressed += "retry" },
        onOpenCamera = if (camera) ({ pressed += "camera" }) else null,
    )

    private fun show(content: @Composable () -> Unit) = compose.setContent { TepalTheme { content() } }

    private fun screen(
        state: PhotosUiState,
        canAskAgain: Boolean = false,
        canChooseSome: Boolean = true,
        actions: PhotosActions = actions(),
    ) = show { PhotosContent(state, canAskAgain, canChooseSome, actions) }

    private fun text(id: Int) = compose.activity.getString(id)

    private fun button(id: Int) = compose.onNode(hasClickAction() and hasText(text(id)))

    private fun tap(id: Int) {
        button(id).performScrollTo().assertHeightIsAtLeast(TepalSizes.MinTouchTarget).performClick()
    }

    private val library = Timeline.of((1L..9L).map { item(it, video = it == 2L) }, ZoneOffset.UTC)

    @Test
    fun `welcome makes three promises and offers both choices`() {
        show { WelcomeContent(canChooseSome = true, onAsk = { pressed += "ask" }) }

        for (promise in listOf(R.string.welcome_uploaded, R.string.welcome_originals, R.string.welcome_undo)) {
            compose.onNode(hasText(text(promise), substring = true)).assertExists()
        }
        tap(R.string.welcome_allow)
        tap(R.string.photos_choose_some)
        assertEquals(listOf("ask", "ask"), pressed)
    }

    @Test
    fun `welcome hides choosing some where Android cannot do it`() {
        show { WelcomeContent(canChooseSome = false, onAsk = {}) }

        button(R.string.photos_choose_some).assertDoesNotExist()
    }

    @Test
    fun `refused for good sends the person to settings`() {
        screen(PhotosUiState.NoAccess, canAskAgain = false)

        compose.onNode(isHeading() and hasText(text(R.string.photos_no_access_title))).assertExists()
        button(R.string.welcome_allow).assertDoesNotExist()
        tap(R.string.photos_open_settings)
        tap(R.string.photos_choose_some)
        assertEquals(listOf("settings", "ask"), pressed)
    }

    @Test
    fun `refused once can still ask, and versions without a choice do not offer one`() {
        screen(PhotosUiState.NoAccess, canAskAgain = true, canChooseSome = false)

        button(R.string.photos_open_settings).assertDoesNotExist()
        button(R.string.photos_choose_some).assertDoesNotExist()
        tap(R.string.welcome_allow)
        assertEquals(listOf("ask"), pressed)
    }

    @Test
    fun `an empty library offers the camera`() {
        screen(PhotosUiState.Empty(partial = false))

        tap(R.string.photos_open_camera)
        button(R.string.photos_allow_all).assertDoesNotExist()
        assertEquals(listOf("camera"), pressed)
    }

    @Test
    fun `without a camera app there is no camera button`() {
        screen(PhotosUiState.Empty(partial = false), actions = actions(camera = false))

        button(R.string.photos_open_camera).assertDoesNotExist()
    }

    @Test
    fun `nothing shared yet still offers to share more`() {
        screen(PhotosUiState.Empty(partial = true))

        tap(R.string.photos_add_more)
        tap(R.string.photos_allow_all)
        assertEquals(listOf("ask", "allowAll"), pressed)
    }

    @Test
    fun `a failed read can be retried`() {
        screen(PhotosUiState.Failed)

        tap(R.string.photos_try_again)
        assertEquals(listOf("retry"), pressed)
    }

    @Test
    fun `shared photos show how many, with add more and allow all`() {
        screen(PhotosUiState.Content(library, partial = true))

        compose.onNode(hasText("9") and hasText("items shared with Tepal.", substring = true)).assertExists()
        tap(R.string.photos_add_more)
        tap(R.string.photos_allow_all)
        assertEquals(listOf("ask", "allowAll"), pressed)
    }

    @Test
    fun `the memories row is above the days, and is turned off while selecting`() {
        val selection = SelectionState()
        show {
            PhotosContent(
                PhotosUiState.Content(library, partial = false),
                false,
                true,
                actions(),
                selection = selection,
                memories = { enabled -> Text("memories $enabled") },
            )
        }
        compose.onNode(hasText("memories true")).assertExists()

        selection.start()

        compose.onNode(hasText("memories false")).assertExists()
    }

    @Test
    fun `full access shows no banner, and a tile opens its item`() {
        screen(PhotosUiState.Content(library, partial = false))

        button(R.string.photos_allow_all).assertDoesNotExist()
        compose.onAllNodesWithContentDescription("Photo,", substring = true)[0].performClick()
        compose.onNode(hasContentDescription("length 0:23", substring = true)).performClick()

        assertEquals(listOf(1L, 2L), opened.map { it.id })
    }

    @Test
    fun `the screen follows access as it changes`() {
        var state by mutableStateOf<PhotosUiState>(PhotosUiState.Content(library, partial = false))
        show { PhotosContent(state, false, true, actions()) }

        state = PhotosUiState.NoAccess
        compose.onNode(hasText(text(R.string.photos_no_access_title))).assertExists()
        button(R.string.photos_days).assertDoesNotExist()

        state = PhotosUiState.Content(library, partial = true)
        button(R.string.photos_add_more).assertExists()
    }

    @Test
    fun `tapping a year goes to its months, and a month to its days`() {
        // Enough of each that both days cannot be on screen at once.
        val items = (1L..60L).map { item(it, takenAt = 1_750_000_000_000 - it) } +
            (61L..120L).map { item(it, takenAt = 1_600_000_000_000 - it) }
        screen(PhotosUiState.Content(Timeline.of(items, ZoneOffset.UTC), partial = false))

        button(R.string.photos_years).performClick()
        compose.onNode(hasClickAction() and hasText("2020", substring = true)).performClick()
        compose.onNode(hasClickAction() and hasText("September 2020", substring = true)).performClick()

        compose.onNode(isHeading() and hasText("September 2020", substring = true)).assertExists()
        compose.onNode(isHeading() and hasText("June 2025", substring = true)).assertDoesNotExist()
    }

    private fun themeButton(look: Int) =
        compose.onNode(hasContentDescription(compose.activity.getString(R.string.theme_button, text(look))))

    private fun choice(id: Int) = compose.onNode(
        hasText(text(id)) and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton),
    )

    @Test
    fun `the theme button names the look each choice gives`() {
        var theme by mutableStateOf(ThemeChoice.System)
        show {
            PhotosContent(PhotosUiState.Content(library, partial = false), false, true, actions(), theme = theme)
        }

        themeButton(R.string.theme_day).assertExists()
        for ((chosen, look) in listOf(
            ThemeChoice.Night to R.string.theme_night,
            ThemeChoice.Tepal to R.string.theme_tepal,
            ThemeChoice.Day to R.string.theme_day,
        )) {
            theme = chosen
            themeButton(look).assertExists()
        }
    }

    @Test
    @Config(qualifiers = "+night")
    fun `with the phone dark, its setting shows as Tepal`() {
        screen(PhotosUiState.Content(library, partial = false))

        themeButton(R.string.theme_tepal).assertExists()
    }

    @Test
    fun `the theme button opens four choices, and picking one saves it and closes the list`() {
        screen(PhotosUiState.Content(library, partial = false))

        themeButton(R.string.theme_day).assertHeightIsAtLeast(TepalSizes.MinTouchTarget).performClick()

        choice(R.string.theme_system).assertIsSelected()
        for (id in listOf(R.string.theme_system, R.string.theme_day, R.string.theme_night, R.string.theme_tepal)) {
            choice(id).assertHeightIsAtLeast(TepalThemeListSizes.RowHeight)
        }
        choice(R.string.theme_night).performClick()

        assertEquals(listOf("theme Night"), pressed)
        choice(R.string.theme_night).assertDoesNotExist()
    }

    private val loadingText
        get() = compose.onNode(hasText(text(R.string.loading_photos)))

    private val spinners
        get() = compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.ProgressBarRangeInfo))

    @Test
    fun `loading shows nothing at first, then says it is loading`() {
        compose.mainClock.autoAdvance = false
        screen(PhotosUiState.Loading)

        compose.mainClock.advanceTimeBy(LOADING_DELAY_MILLIS - 100)
        loadingText.assertDoesNotExist()

        compose.mainClock.advanceTimeBy(1_000)
        // One item for TalkBack, read out politely, and the spinner is not another stop.
        loadingText.assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))
        spinners.assertCountEquals(0)
    }

    @Test
    fun `loading goes away when the photos arrive`() {
        compose.mainClock.autoAdvance = false
        var state: PhotosUiState by mutableStateOf(PhotosUiState.Loading)
        show { PhotosContent(state, false, true, actions()) }
        compose.mainClock.advanceTimeBy(1_000)
        loadingText.assertExists()

        state = PhotosUiState.Content(library, partial = false)
        compose.mainClock.advanceTimeBy(1_000)

        loadingText.assertDoesNotExist()
    }

    @Test
    fun `a quick load never shows the loading text`() {
        compose.mainClock.autoAdvance = false
        var state: PhotosUiState by mutableStateOf(PhotosUiState.Loading)
        show { PhotosContent(state, false, true, actions()) }
        compose.mainClock.advanceTimeBy(LOADING_DELAY_MILLIS - 100)

        state = PhotosUiState.Content(library, partial = false)
        compose.mainClock.advanceTimeBy(1_000)

        loadingText.assertDoesNotExist()
    }

    @Test
    fun `the card about people offers to see how, or to close it`() {
        var seen = 0
        var closed = 0
        show {
            PhotosContent(
                PhotosUiState.Content(library, partial = false),
                false,
                true,
                actions().copy(onSeePeople = { seen++ }, onClosePeopleCard = { closed++ }),
                peopleCard = true,
            )
        }
        tap(R.string.photos_people_see)
        tap(R.string.people_not_now)
        assertEquals(1, seen)
        assertEquals(1, closed)
    }
}
