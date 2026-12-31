package com.dculus.tepal.feature.select

import android.app.Application
import android.content.ComponentName
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Text
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import com.dculus.tepal.R
import com.dculus.tepal.core.media.MediaItem
import com.dculus.tepal.core.media.MediaState
import com.dculus.tepal.core.ui.TepalTheme
import com.dculus.tepal.core.ui.selection.ExtraAction
import com.dculus.tepal.core.ui.selection.FakeFileChanges
import com.dculus.tepal.core.ui.selection.FakeMedia
import com.dculus.tepal.core.ui.selection.items
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w390dp-h900dp")
class SelectionScaffoldTest {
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

    private val changes = FakeFileChanges(skipsConfirmation = true)
    private val media = FakeMedia(items(1L..3L))
    private val model by lazy { SelectionViewModel(media, changes, SavedStateHandle()) }

    private fun show(
        extraAction: ExtraAction? = null,
        onAddToAlbum: ((List<MediaItem>) -> Unit)? = null,
    ) = compose.setContent {
        TepalTheme {
            SelectionScaffold(
                model,
                aboveBar = { Text("copying") },
                bottomBar = { Text("tabs") },
                onAddToAlbum = onAddToAlbum,
                extraAction = extraAction,
            ) { Box {} }
        }
    }

    private fun text(id: Int) = compose.activity.getString(id)

    private fun button(id: Int) = compose.onNode(hasClickAction() and hasText(text(id)))

    @Test
    fun `the actions take the place of the tabs only once something is selected`() {
        show()
        compose.onNode(hasText("tabs")).assertExists()

        model.selection.start()
        compose.onNode(hasText("tabs")).assertDoesNotExist()
        button(R.string.select_delete).assertDoesNotExist()

        model.selection.toggle(1)
        button(R.string.select_share).assertExists()
        button(R.string.select_favourite).assertExists()
        button(R.string.select_delete).assertExists()
        compose.onNode(hasText("copying")).assertExists()
    }

    @Test
    fun `a page's own action takes the favourite's place, gets the items and ends selecting`() {
        val taken = mutableListOf<List<Long>>()
        show(extraAction = ExtraAction("Not Amma", { items -> taken += items.map { it.id } }))
        model.selection.toggle(2)

        button(R.string.select_favourite).assertDoesNotExist()
        compose.onNode(hasClickAction() and hasText("Not Amma")).performClick()

        assertEquals(listOf(listOf(2L)), taken)
        assertEquals(false, model.selection.active)
    }

    @Test
    fun `album is offered only when there is somewhere to add to`() {
        show()
        model.selection.toggle(1)

        button(R.string.select_album).assertDoesNotExist()
    }

    @Test
    fun `album hands over the selected items`() {
        val added = mutableListOf<List<Long>>()
        show { list -> added += list.map { it.id } }
        model.selection.add(listOf(2, 3))

        button(R.string.select_album).performClick()

        assertEquals(listOf(listOf(2L, 3L)), added)
    }

    @Test
    fun `our delete question shows the count and size, then moves to the bin`() {
        show()
        model.selection.add(listOf(1, 2))

        button(R.string.select_delete).performClick()
        compose.onNode(hasText("Move 2 items to the bin?")).assertExists()
        compose.onNode(hasText("200 B", substring = true)).assertExists()
        assertEquals(0, changes.asked.size)

        button(R.string.select_bin_confirm).performClick()
        assertEquals(listOf(1L, 2L), changes.asked.single().ids)
    }

    @Test
    fun `the favourite button follows what is in the library`() {
        show()
        model.selection.toggle(1)
        button(R.string.select_favourite).assertExists()

        media.library.value = MediaState.Ready(media.items.map { it.copy(isFavourite = true) })

        button(R.string.select_unfavourite).assertExists()
        button(R.string.select_favourite).assertDoesNotExist()
    }
}
