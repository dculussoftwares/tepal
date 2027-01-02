package com.dculus.tepal.feature.clearer

import android.app.Application
import android.content.ComponentName
import android.graphics.Rect
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.Density
import androidx.core.graphics.createBitmap
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import com.dculus.tepal.R
import com.dculus.tepal.core.clearer.Clearer
import com.dculus.tepal.core.clearer.ClearerError
import com.dculus.tepal.core.clearer.ClearerPhoto
import com.dculus.tepal.core.clearer.ClearerPreview
import com.dculus.tepal.core.clearer.ClearerProgress
import com.dculus.tepal.core.clearer.ClearerResult
import com.dculus.tepal.core.clearer.OpenedPhoto
import com.dculus.tepal.core.media.MediaItem
import com.dculus.tepal.core.ui.TepalTheme
import com.dculus.tepal.feature.editor.FakeRepository
import com.dculus.tepal.feature.editor.item
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class ClearerScreenTest {
    /** A bare activity to host the screen, without adding a test manifest to the app. */
    @get:Rule(order = 0)
    val hostActivity = object : ExternalResource() {
        override fun before() {
            val app = ApplicationProvider.getApplicationContext<Application>()
            shadowOf(app.packageManager).addActivityIfNotPresent(ComponentName(app, ComponentActivity::class.java))
        }
    }

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<ComponentActivity>()

    private class FakeClearer : Clearer {
        var opened: OpenedPhoto = photo(640, 800)
        var preview = CompletableDeferred<ClearerPreview?>()
        var result = CompletableDeferred<ClearerResult>()
        val looks = mutableListOf<Pair<Float, Float>>()
        var progress: (ClearerProgress) -> Unit = {}
        var saves = 0
        var cancelled = 0

        override suspend fun open(item: MediaItem, screenPixels: Long) = opened

        override suspend fun preview(photo: ClearerPhoto, x: Float, y: Float, aspect: Float): ClearerPreview? {
            looks += x to y
            return preview.await()
        }

        override suspend fun saveCopy(item: MediaItem, photo: ClearerPhoto, onProgress: (ClearerProgress) -> Unit): ClearerResult {
            saves++
            progress = onProgress
            try {
                return result.await()
            } finally {
                if (!result.isCompleted) cancelled++
            }
        }
    }

    private val clearer = FakeClearer()
    private var closed = 0
    private val saved = mutableListOf<Uri>()

    private fun look(millis: Long = 20_000) =
        ClearerPreview(Rect(200, 300, 408, 560), createBitmap(208, 260), createBitmap(416, 520), millis)

    private fun show(fontScale: Float = 1f, id: Long = 1) {
        val model = ClearerViewModel(SavedStateHandle(mapOf("id" to id)), FakeRepository(item(1)), clearer)
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
                TepalTheme { ClearerScreen(model, onClose = { closed++ }, onSaved = { saved += it }) }
            }
        }
        compose.waitForIdle()
    }

    private fun text(id: Int, vararg values: Any) = compose.activity.getString(id, *values)
    private fun words(id: Int, vararg values: Any) = compose.onNodeWithText(text(id, *values))
    private fun described(id: Int) = compose.onNodeWithContentDescription(text(id))
    private fun minutes(id: Int, count: Int) =
        compose.onNodeWithText(compose.activity.resources.getQuantityString(id, count, count))

    private fun split() =
        described(R.string.clearer_compare).fetchSemanticsNode().config[SemanticsProperties.ProgressBarRangeInfo].current

    @Test
    fun `a save is offered once the preview and its time are there`() {
        show()
        words(R.string.clearer_size, 640, 800, 1280, 1600).assertExists()
        words(R.string.clearer_save).assertIsNotEnabled()
        described(R.string.clearer_looking).assertExists()
        assertEquals(listOf(0.5f to 0.5f), clearer.looks)

        clearer.preview.complete(look(millis = 61_000))
        compose.waitForIdle()
        minutes(R.plurals.clearer_time, 2).assertExists()
        described(R.string.clearer_looking).assertDoesNotExist()
        words(R.string.clearer_save).assertIsEnabled()
    }

    @Test
    fun `saving shows how far it is, then tells and closes once`() {
        clearer.preview.complete(look())
        show()
        words(R.string.clearer_time_short).assertExists()
        words(R.string.clearer_save).performScrollTo().performClick()
        words(R.string.clearer_saving).assertExists()

        compose.runOnUiThread { clearer.progress(ClearerProgress(0.4f, 130_000, false)) }
        minutes(R.plurals.clearer_left, 3).assertExists()
        compose.runOnUiThread { clearer.progress(ClearerProgress(0.4f, 130_000, true)) }
        words(R.string.clearer_resting).assertExists()

        val uri = Uri.parse("content://media/external/images/media/101")
        clearer.result.complete(ClearerResult.Saved(uri))
        compose.waitForIdle()
        assertEquals(listOf(uri) to 1, saved to closed)
        assertEquals(1, clearer.saves)
    }

    @Test
    fun `back and the button cancel a save and stay on the page`() {
        clearer.preview.complete(look())
        show()
        words(R.string.clearer_save).performScrollTo().performClick()
        words(R.string.clearer_cancel).performScrollTo().performClick()
        compose.waitForIdle()
        words(R.string.clearer_save).performScrollTo().performClick()
        compose.waitForIdle()
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
        assertEquals(2, clearer.cancelled)
        assertEquals(0, closed)
        words(R.string.clearer_save).assertIsEnabled()
    }

    @Test
    fun `a failure is explained and can be tried again`() {
        clearer.preview.complete(look())
        show()
        clearer.result.complete(ClearerResult.Failed(ClearerError.NoSpace))
        words(R.string.clearer_save).performScrollTo().performClick()
        words(R.string.clearer_error_space).assertExists()
        words(R.string.clearer_ok).performClick()
        compose.waitForIdle()
        words(R.string.clearer_save).assertIsEnabled()
        assertEquals(0, saved.size + closed)
    }

    @Test
    fun `the line can be dragged and moved by a screen reader`() {
        clearer.preview.complete(look())
        show()
        assertEquals(0.5f, split())
        described(R.string.clearer_compare).performTouchInput {
            swipe(Offset(width * 0.5f, centerY), Offset(width * 0.9f, centerY))
        }
        assertTrue("${split()}", split() in 0.75f..0.95f)
        described(R.string.clearer_compare).performSemanticsAction(SemanticsActions.SetProgress) { it(0.2f) }
        assertEquals(0.2f, split())
    }

    @Test
    fun `another place can be looked at by a tap or an action`() {
        clearer.preview.complete(look())
        show()
        described(R.string.clearer_overview).performScrollTo().performTouchInput {
            down(Offset(width * 0.5f, height * 0.1f))
            up()
        }
        compose.waitForIdle()
        assertEquals(0.5f to 0.1f, clearer.looks.last().let { (x, y) -> x to Math.round(y * 50) / 50f })
        val actions = described(R.string.clearer_overview).fetchSemanticsNode().config[SemanticsActions.CustomActions]
        compose.runOnUiThread { actions.single { it.label == text(R.string.clearer_look_bottom) }.action() }
        compose.waitForIdle()
        assertEquals(0.5f to 1f, clearer.looks.last())
    }

    @Test
    fun `a large photo is told so and nothing is offered`() {
        clearer.opened = photo(4000, 3000)
        show()
        words(R.string.clearer_large_title).assertExists()
        words(R.string.clearer_save).assertDoesNotExist()
        assertEquals(0, clearer.looks.size)
        words(R.string.clearer_go_back).performScrollTo().performClick()
        assertEquals(1, closed)
    }

    @Test
    fun `a failed preview can be asked for again`() {
        clearer.preview.complete(null)
        show()
        words(R.string.clearer_look_failed).assertExists()
        clearer.preview = CompletableDeferred(look())
        words(R.string.clearer_retry).performScrollTo().performClick()
        compose.waitForIdle()
        words(R.string.clearer_save).assertIsEnabled()
    }

    @Test
    fun `what cannot be made clearer is explained`() {
        clearer.opened = OpenedPhoto.Refused(OpenedPhoto.Why.Kind)
        show()
        words(R.string.clearer_problem_kind).assertIsDisplayed()
        words(R.string.clearer_go_back).performClick()
        assertEquals(1, closed)
    }

    @Test
    fun `a photo that left the library is told so`() {
        show(id = 99)
        words(R.string.clearer_problem_gone).assertExists()
    }

    @Test
    fun `everything can be reached with very large text`() {
        clearer.opened = photo(640, 800, losesPlace = true)
        clearer.preview.complete(look())
        show(fontScale = 2f)
        words(R.string.clearer_no_place).performScrollTo().assertIsDisplayed()
        words(R.string.clearer_save).performScrollTo().assertIsDisplayed()
        words(R.string.clearer_original).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `minutes are rounded up`() {
        assertEquals(listOf(1, 2, 2, 3), listOf(60_000L, 60_001, 120_000, 120_001).map(::minutes))
    }

    private companion object {
        fun photo(width: Int, height: Int, losesPlace: Boolean = false) =
            OpenedPhoto.Ready(ClearerPhoto(createBitmap(64, 80), width, height, losesPlace))
    }
}
