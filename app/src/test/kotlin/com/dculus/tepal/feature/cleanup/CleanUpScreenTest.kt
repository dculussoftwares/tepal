package com.dculus.tepal.feature.cleanup

import android.content.ComponentName
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import com.dculus.tepal.R
import com.dculus.tepal.core.media.item
import com.dculus.tepal.core.ui.TepalTheme
import com.dculus.tepal.core.ui.selection.SelectionState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class CleanUpScreenTest {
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

    private val selection = SelectionState()
    private val viewed = mutableListOf<Pair<List<Long>, Long>>()
    private val items = (1L..3L).map { item(it) }

    private fun show(findings: Findings, partial: Boolean = false) = compose.setContent {
        TepalTheme {
            CleanUpContent(
                state = CleanUpState.Content(findings, items.associateBy { it.id }, 0, 0, partial),
                selection = selection,
                onBack = {},
                onView = { ids, id -> viewed += ids to id },
                onRetry = {},
            )
        }
    }

    private val copies = Findings(exact = listOf(items.map { it.toShot() }))

    /** The pictures, not the circles in their corners. */
    private fun tiles() = compose.onAllNodes(
        hasContentDescription("Photo,", substring = true) and !hasContentDescription("Select", substring = true),
    )

    private fun text(id: Int) = compose.activity.getString(id)

    @Test
    fun `nothing is selected to begin with, and a tap only shows the photo large`() {
        show(copies)
        assertEquals(emptySet<Long>(), selection.ids)

        compose.onNodeWithText(text(R.string.cleanup_best), useUnmergedTree = true).assertExists()
        tiles()[0].performClick()
        assertEquals(listOf(listOf(1L, 2L, 3L) to 1L), viewed)
        assertEquals(emptySet<Long>(), selection.ids)
    }

    @Test
    fun `select extra photos selects all but the one to keep`() {
        show(copies)
        compose.onNodeWithText(text(R.string.cleanup_all_but_best)).performClick()
        assertEquals(setOf(2L, 3L), selection.ids)
        compose.onNodeWithText("No copy", substring = true).assertDoesNotExist()
    }

    @Test
    fun `selecting every one says that no copy would remain`() {
        show(copies)
        compose.runOnIdle { selection.add(listOf(1L, 2L, 3L)) }
        compose.onNodeWithText("No copy of it would remain", substring = true).assertExists()
    }

    @Test
    fun `a long press selects`() {
        show(copies)
        tiles()[1].performTouchInput { longClick() }
        assertEquals(setOf(2L), selection.ids)
        assertTrue(viewed.isEmpty())
    }

    @Test
    fun `sections without copies have no button for many at once`() {
        show(Findings(screenshots = items.map { it.toShot() }))
        compose.onNodeWithText(text(R.string.cleanup_screenshots)).assertExists()
        compose.onNodeWithText(text(R.string.cleanup_all_but_best)).assertDoesNotExist()
    }

    @Test
    fun `nothing found says so, and partial access is mentioned`() {
        show(Findings(), partial = true)
        compose.onNodeWithText(text(R.string.cleanup_empty_title)).assertExists()
        compose.onNodeWithText(text(R.string.cleanup_partial)).assertExists()
    }
}
