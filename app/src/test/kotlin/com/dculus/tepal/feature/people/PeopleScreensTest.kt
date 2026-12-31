package com.dculus.tepal.feature.people

import android.app.Application
import android.content.ComponentName
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import com.dculus.tepal.R
import com.dculus.tepal.core.data.SettingsStore
import com.dculus.tepal.core.faces.FaceIndex
import com.dculus.tepal.core.faces.FacesState
import com.dculus.tepal.core.faces.FakeFaceRepository
import com.dculus.tepal.core.faces.SamePair
import com.dculus.tepal.core.faces.faceIndex
import com.dculus.tepal.core.faces.person
import com.dculus.tepal.core.media.MediaItem
import com.dculus.tepal.core.media.PhotoAccess
import com.dculus.tepal.core.ui.TepalTheme
import com.dculus.tepal.core.ui.selection.SelectionState
import com.dculus.tepal.feature.photos.FakeRepository
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w390dp-h900dp")
class PeopleScreensTest {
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

    @get:Rule(order = 2)
    val folder = TemporaryFolder()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)

    private val amma = person(1, "Amma", 1L..1204L)
    private val appa = person(2, "Appa", 1L..9L)
    private val unnamed = person(3, null, 2000L..2011L)
    private val faces = FakeFaceRepository(faceIndex(listOf(amma, appa, unnamed), listOf(SamePair(amma, unnamed))))
    private val media = FakeRepository()

    private val went = mutableListOf<String>()
    private val opened = mutableListOf<Pair<Long, List<Long>>>()
    private val selection = SelectionState()

    private val navigation = PeopleNavigation(
        back = { went += "back" },
        settings = { went += "settings" },
        person = { went += "person $it" },
        progress = { went += "progress" },
        check = { went += "check" },
    )

    @After
    fun stop() = scope.cancel()

    private fun settings() = SettingsStore({ File(folder.root, "settings.preferences_pb") }, scope)

    private val people by lazy { PeopleViewModel(faces, media, settings()) }

    private fun home() = compose.setContent { TepalTheme { PeopleHomePage(people, navigation) } }

    private fun page(personId: Long): PersonViewModel {
        val model = PersonViewModel(SavedStateHandle(mapOf(PERSON_ID to personId)), faces, Dispatchers.Unconfined)
        compose.setContent {
            TepalTheme {
                PersonPage(model, selection, soFar = false, onBack = { went += "back" }) { item: MediaItem, ids ->
                    opened += item.id to ids
                }
            }
        }
        return model
    }

    private fun text(id: Int, vararg args: Any) = compose.activity.getString(id, *args)

    private fun button(id: Int, vararg args: Any) = compose.onNode(hasClickAction() and hasText(text(id, *args)))

    private fun said(words: String) = compose.onNodeWithText(words, substring = true)

    private fun tile(description: String) = compose.onNodeWithContentDescription(description)

    @Test
    fun `when off it asks first, and turning on starts`() {
        faces.state.value = FacesState.Off
        home()

        said("Find photos by person").assertExists()
        said("about 58 MB").assertExists()
        assertTrue(faces.calls.isEmpty())

        button(R.string.people_turn_on).performScrollTo().performClick()

        assertEquals(listOf("turnOn"), faces.calls)
        compose.onNodeWithText(text(R.string.people_getting_of, 58)).assertExists()
    }

    @Test
    fun `not now goes back and turns nothing on`() {
        faces.state.value = FacesState.Off
        home()

        button(R.string.people_not_now).performScrollTo().performClick()

        assertEquals(listOf("back"), went)
        assertTrue(faces.calls.isEmpty())
    }

    @Test
    fun `the download says how far it is, and what it waits for`() {
        faces.state.value = FacesState.Getting(23_000_000, 58_000_000)
        home()

        said("23 MB").assertExists()
        said("of 58 MB").assertExists()
        button(R.string.people_confirm_download).assertDoesNotExist()

        faces.state.value = FacesState.Getting(0, 58_000_000, FacesState.Getting.Wait.Wifi)
        said(text(R.string.people_wait_wifi_body)).assertExists()

        faces.state.value = FacesState.Getting(0, 58_000_000, FacesState.Getting.Wait.Confirmation)
        button(R.string.people_confirm_download).performClick()
        assertEquals(listOf("confirmDownload"), faces.calls)
    }

    @Test
    fun `each failure says what happened, and can be tried again when that can help`() {
        var shown by mutableStateOf(FacesState.GetFailed.Reason.NoSpace)
        var tried = 0
        compose.setContent { TepalTheme { GetFailedScreen(shown, {}, {}) { tried++ } } }

        said("Not enough free space").assertExists()
        button(R.string.people_try_again).performClick()

        shown = FacesState.GetFailed.Reason.NoNetwork
        said("No internet connection").assertExists()

        shown = FacesState.GetFailed.Reason.Other
        said("The download didn’t work").assertExists()

        shown = FacesState.GetFailed.Reason.NotFromPlay
        said("didn’t come from Google Play, so face groups can’t be set up here").assertExists()
        button(R.string.people_try_again).assertDoesNotExist()
        assertEquals(1, tried)
    }

    @Test
    fun `the first look shows progress, keeps the page while faces appear, and can be paused`() {
        val found = faces.index.value
        faces.index.value = FaceIndex(ready = true)
        faces.state.value = FacesState.On(2_140, 6_120, FacesState.On.Activity.Running)
        home()

        said("2,140").assertExists()
        said("of 6,120").assertExists()
        said("Looking for faces").assertExists()
        assertTrue(faces.watching)

        faces.index.value = found
        said("Found so far").assertExists()

        button(R.string.people_pause).performClick()
        said("Paused").assertExists()
        button(R.string.people_continue).performClick()
        assertEquals(listOf("setPaused true", "setPaused false"), faces.calls)

        button(R.string.people_see).performScrollTo().performClick()
        said("2 named, 1 without a name").assertExists()
        // No longer watched, and the grid leads back to the progress.
        assertFalse(faces.watching)
        said(text(R.string.people_progress_link)).performClick()
        assertEquals(listOf("progress"), went)
    }

    @Test
    fun `everything checked opens on the people`() {
        home()

        said("2 named, 1 without a name").assertExists()
        tile("Amma, 1,204 photos").assertExists()
        tile("Person without a name, 12 photos").performClick()
        said("Same person?").assertExists()
        button(R.string.people_same_check).performClick()

        assertEquals(listOf("person 3", "check"), went)
    }

    @Test
    fun `no faces and partial access are said plainly`() {
        faces.index.value = FaceIndex(ready = true)
        media.access.value = PhotoAccess.Partial
        home()

        said("No faces found").assertExists()
        said("only some of your photos").assertExists()
    }

    @Test
    fun `a face found while looking can be named at once`() {
        faces.state.value = FacesState.On(5, 10, FacesState.On.Activity.Running)
        faces.index.value = FaceIndex(ready = true)
        home()
        faces.index.value = faceIndex(listOf(amma, unnamed))

        compose.onNode(hasScrollToNodeAction())
            .performScrollToNode(hasContentDescription("Person without a name, 12 photos"))
        tile("Person without a name, 12 photos").performClick()
        said("Who is this?").assertExists()
        said("In 12 photos so far").assertExists()
        compose.onNode(hasSetTextAction()).performTextReplacement(" Kavi ")
        button(R.string.people_save).performClick()

        assertEquals(listOf("rename 3 Kavi"), faces.calls)
        said("Who is this?").assertDoesNotExist()
    }

    @Test
    fun `a taken name offers to join instead of naming twice`() {
        page(3)

        button(R.string.people_add_name).performClick()
        compose.onNode(hasSetTextAction()).performTextReplacement("amma")
        button(R.string.people_save).performClick()

        said("There is already someone called Amma").assertExists()
        assertTrue(faces.calls.isEmpty())
        button(R.string.people_namesake_join).performClick()

        assertEquals(listOf("join 3 1"), faces.calls)
        said("Put together under Amma.").assertExists()
        said("1,216 photos").assertExists()
    }

    @Test
    fun `same person asks one pair at a time, and yes can be undone`() {
        compose.setContent { TepalTheme { SamePersonPage(people) { went += "back" } } }

        said("1 of 1").assertExists()
        said("Yes puts both groups under Amma.").assertExists()
        button(R.string.people_same_yes).performScrollTo().performClick()

        said("Nothing left to check").assertExists()
        said("Put together under Amma.").assertExists()
        button(R.string.people_undo).performClick()

        said("1 of 1").assertExists()
        button(R.string.people_same_skip).performScrollTo().performClick()
        said("Nothing left to check").assertExists()
        assertEquals(listOf("join 3 1", "undo"), faces.calls)
    }

    @Test
    fun `a photo tapped opens with the person and the chip`() {
        page(1)

        said("1,204 photos").assertExists()
        button(R.string.people_with, "Appa").performClick()
        compose.onAllNodesWithContentDescription("Photo,", substring = true)[0].performClick()

        assertEquals(listOf(1L to listOf(1L, 2L)), opened)
    }

    @Test
    fun `selected photos can be taken out and put back`() {
        val model = page(1)
        compose.onNodeWithContentDescription(text(R.string.select_photos)).performClick()
        said("Tap to select").assertExists()

        model.takeOut(setOf(1L))

        said("Taken out of Amma. The photo is still in Photos.").assertExists()
        said("1,203 photos").assertDoesNotExist()
        button(R.string.people_undo).performClick()
        assertEquals("undo", faces.calls.last())
    }

    @Test
    fun `hiding leaves the page`() {
        page(1)

        compose.onNodeWithContentDescription("More for Amma").performClick()
        said("Photos stay. Undo it in People settings").performScrollTo().performClick()

        compose.waitForIdle()
        assertEquals(listOf("setHidden 1 true"), faces.calls)
        assertEquals(listOf("back"), went)
    }

    @Test
    fun `a person who vanishes is left quietly`() {
        page(1)
        compose.waitForIdle()

        faces.index.value = faceIndex(listOf(appa))
        compose.waitForIdle()

        assertEquals(listOf("back"), went)
    }

    @Test
    fun `taking out every photo stays for the undo`() {
        val model = page(3)

        model.takeOut(unnamed.items.map { it.id }.toSet())
        compose.waitForIdle()

        said("No photos left here").assertExists()
        assertTrue(went.isEmpty())
        button(R.string.people_undo).performClick()
        tile(text(R.string.people_no_name_yet)).assertExists()
    }

    @Test
    fun `the main photo is picked by tapping it`() {
        page(1)

        compose.onNodeWithContentDescription("More for Amma").performClick()
        said("Choose main photo").performScrollTo().performClick()
        said("Tap a photo").assertExists()
        compose.onAllNodesWithContentDescription("Photo,", substring = true)[0].performClick()

        assertEquals(listOf("setMainPhoto 1 1"), faces.calls)
        assertTrue(opened.isEmpty())
    }

    @Test
    fun `joining from the menu asks first`() {
        page(1)

        compose.onNodeWithContentDescription("More for Amma").performClick()
        said("Join with someone").performScrollTo().performClick()
        compose.onNode(hasClickAction() and hasText("No name")).performClick()
        said("Join these two?").assertExists()
        assertTrue(faces.calls.isEmpty())
        button(R.string.people_join_confirm).performClick()

        assertEquals(listOf("join 3 1"), faces.calls)
    }

    private fun settingsPage(): PeopleSettingsViewModel {
        val model = PeopleSettingsViewModel(faces, settings())
        compose.setContent {
            TepalTheme {
                SettingsPage(
                    model,
                    onBack = { went += "back" },
                    onTurnOn = { went += "turnOn" },
                    onHidden = { went += "hidden" },
                    onProgress = { went += "progress" },
                    onTurnedOff = { went += "off" },
                )
            }
        }
        return model
    }

    @Test
    fun `turning off asks first, counting the names`() {
        faces.index.value = faceIndex(listOf(amma, unnamed), hidden = listOf(appa))
        settingsPage()

        said("1 person").assertExists()
        said("10 of 10").assertExists()
        said("18 MB").assertExists()
        said("Group photos by face").performClick()
        said("Delete all face data?").assertExists()
        said("every group and the 2 names you added. Your photos are not deleted.").assertExists()
        assertTrue(faces.calls.isEmpty())
        button(R.string.people_off_confirm).performClick()

        compose.waitForIdle()
        assertEquals(listOf("turnOff"), faces.calls)
        assertEquals(listOf("off"), went)
    }

    @Test
    fun `with no names there is no number to give`() {
        faces.index.value = faceIndex(listOf(unnamed))
        settingsPage()

        said("No one is hidden").assertExists()
        said("Group photos by face").performClick()
        said("deletes every group. Your photos are not deleted.").assertExists()
    }

    @Test
    fun `only while charging is passed on`() {
        settingsPage()

        said("Only check while charging").performClick()

        assertEquals(listOf("setOnlyWhileCharging false"), faces.calls)
    }

    @Test
    fun `a hidden person can be shown again`() {
        faces.index.value = faceIndex(listOf(amma), hidden = listOf(appa))
        val model = PeopleSettingsViewModel(faces, settings())
        compose.setContent { TepalTheme { HiddenPage(model) {} } }

        button(R.string.people_show_again).performClick()

        assertEquals(listOf("setHidden 2 false"), faces.calls)
        said("No one is hidden").assertExists()
    }
}
