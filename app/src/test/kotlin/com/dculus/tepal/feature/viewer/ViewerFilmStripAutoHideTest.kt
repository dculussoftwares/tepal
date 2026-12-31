package com.dculus.tepal.feature.viewer

import android.content.ComponentName
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.unit.height
import androidx.lifecycle.SavedStateHandle
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.annotation.DelicateCoilApi
import com.dculus.tepal.R
import com.dculus.tepal.core.media.MediaItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class, DelicateCoilApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w412dp-h915dp-xxhdpi")
class ViewerFilmStripAutoHideTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private val compose = createAndroidComposeRule<ComponentActivity>()

    private val host = object : ExternalResource() {
        override fun before() {
            val app = RuntimeEnvironment.getApplication()
            shadowOf(app.packageManager)
                .addActivityIfNotPresent(ComponentName(app, ComponentActivity::class.java))
        }
    }

    @get:Rule
    val rules: RuleChain = RuleChain.outerRule(host).around(compose)

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        // Photos load on the test's own thread: Coil's threads would go back to Main, even after a test has ended.
        SingletonImageLoader.setUnsafe(
            ImageLoader.Builder(RuntimeEnvironment.getApplication()).coroutineContext(dispatcher).diskCache(null).build(),
        )
    }

    @After
    fun tearDown() {
        SingletonImageLoader.reset()
        Dispatchers.resetMain()
    }

    private fun showViewer(items: List<MediaItem> = listOf(item(1), item(2))): ViewerViewModel {
        val repository = FakeRepository(*items.toTypedArray())
        val model = ViewerViewModel(
            repository = repository,
            changes = FakeChanges(),
            details = NoDetails,
            location = FakeLocationRemover(),
            source = ViewerSource.Library,
            startId = items.first().id,
            saved = SavedStateHandle(),
        )
        compose.setContent {
            ViewerScreen(model = model, onBack = {}, onEdit = {}, onAddToAlbum = {})
        }
        return model
    }

    private fun thumbnail(index: Int, count: Int = 2) =
        compose.activity.getString(R.string.viewer_thumbnail_position, index, count)

    private fun pagerHeight() =
        compose.onAllNodes(hasScrollToIndexAction()).onFirst().getUnclippedBoundsInRoot().height

    @Test
    fun `photo lane auto hides after 2 seconds and gives its height to the photo`() {
        compose.mainClock.autoAdvance = false
        showViewer()
        compose.mainClock.advanceTimeByFrame()
        compose.waitForIdle()

        val initialPhotoHeight = pagerHeight()
        compose.onNodeWithContentDescription(thumbnail(1)).assertExists()

        // Still visible just before 2 seconds.
        compose.mainClock.advanceTimeBy(1_900L)
        compose.mainClock.advanceTimeByFrame()
        compose.waitForIdle()
        compose.onNodeWithContentDescription(thumbnail(1)).assertExists()

        // After 2 seconds plus exit animation, it hides and the photo grows into the space.
        compose.mainClock.advanceTimeBy(200L)
        compose.mainClock.advanceTimeBy(1_000L)
        compose.mainClock.advanceTimeByFrame()
        compose.waitForIdle()
        compose.onNodeWithContentDescription(thumbnail(1)).assertDoesNotExist()

        val expandedPhotoHeight = pagerHeight()
        assertTrue(
            "Expected photo height to grow after filmstrip hides (before=$initialPhotoHeight, after=$expandedPhotoHeight)",
            expandedPhotoHeight > initialPhotoHeight,
        )
    }

    @Test
    fun `showing controls again brings back the photo lane for 2 seconds`() {
        compose.mainClock.autoAdvance = false
        val model = showViewer()
        compose.mainClock.advanceTimeBy(3_000L)
        compose.mainClock.advanceTimeByFrame()
        compose.waitForIdle()
        compose.onNodeWithContentDescription(thumbnail(1)).assertDoesNotExist()

        compose.runOnIdle { model.toggleControls() }
        compose.mainClock.advanceTimeByFrame()
        compose.waitForIdle()
        compose.onNodeWithContentDescription(thumbnail(1)).assertDoesNotExist()

        compose.runOnIdle { model.toggleControls() }
        compose.mainClock.advanceTimeByFrame()
        compose.waitForIdle()
        compose.onNodeWithContentDescription(thumbnail(1)).assertExists()

        compose.mainClock.advanceTimeBy(3_000L)
        compose.mainClock.advanceTimeByFrame()
        compose.waitForIdle()
        compose.onNodeWithContentDescription(thumbnail(1)).assertDoesNotExist()
    }

    @Test
    fun `tapping a thumbnail resets the 2 second auto hide timer`() {
        compose.mainClock.autoAdvance = false
        showViewer()
        compose.mainClock.advanceTimeByFrame()
        compose.waitForIdle()

        compose.mainClock.advanceTimeBy(1_500L)
        compose.mainClock.advanceTimeByFrame()
        compose.onNodeWithContentDescription(thumbnail(2)).performClick()
        compose.mainClock.advanceTimeByFrame()
        compose.waitForIdle()

        // 1.5s after tapping (3s total), it should still be visible.
        compose.mainClock.advanceTimeBy(1_500L)
        compose.mainClock.advanceTimeByFrame()
        compose.waitForIdle()
        compose.onNodeWithContentDescription(thumbnail(2)).assertExists()

        // 1.5s later (3s after tap), it should be hidden.
        compose.mainClock.advanceTimeBy(1_500L)
        compose.mainClock.advanceTimeByFrame()
        compose.waitForIdle()
        compose.onNodeWithContentDescription(thumbnail(2)).assertDoesNotExist()
    }

    @Test
    fun `fast swipe to next photo brings back the photo lane for 2 seconds`() {
        compose.mainClock.autoAdvance = false
        showViewer(listOf(item(1), item(2), item(3)))
        compose.mainClock.advanceTimeBy(3_000L)
        compose.mainClock.advanceTimeByFrame()
        compose.waitForIdle()
        compose.onNodeWithContentDescription(thumbnail(1, 3)).assertDoesNotExist()

        compose.onAllNodes(hasScrollToIndexAction()).onFirst().performTouchInput {
            swipeLeft(durationMillis = 80L)
        }
        compose.mainClock.advanceTimeBy(500L)
        compose.mainClock.advanceTimeByFrame()
        compose.waitForIdle()
        compose.onNodeWithContentDescription(thumbnail(2, 3)).assertExists()

        // Auto-hides again 2s later.
        compose.mainClock.advanceTimeBy(3_000L)
        compose.mainClock.advanceTimeByFrame()
        compose.waitForIdle()
        compose.onNodeWithContentDescription(thumbnail(2, 3)).assertDoesNotExist()
    }

    @Test
    fun `single slow swipe keeps the photo lane hidden`() {
        compose.mainClock.autoAdvance = false
        showViewer(listOf(item(1), item(2), item(3)))
        compose.mainClock.advanceTimeBy(3_000L)
        compose.mainClock.advanceTimeByFrame()
        compose.waitForIdle()
        compose.onNodeWithContentDescription(thumbnail(1, 3)).assertDoesNotExist()

        compose.onAllNodes(hasScrollToIndexAction()).onFirst().performTouchInput {
            swipeLeft(durationMillis = 1_500L)
        }
        compose.mainClock.advanceTimeBy(500L)
        compose.mainClock.advanceTimeByFrame()
        compose.waitForIdle()
        compose.onNodeWithContentDescription(thumbnail(2, 3)).assertDoesNotExist()
    }

    @Test
    fun `two quick swipes bring back the photo lane`() {
        compose.mainClock.autoAdvance = false
        showViewer(listOf(item(1), item(2), item(3)))
        compose.mainClock.advanceTimeBy(3_000L)
        compose.mainClock.advanceTimeByFrame()
        compose.waitForIdle()
        compose.onNodeWithContentDescription(thumbnail(1, 3)).assertDoesNotExist()

        compose.onAllNodes(hasScrollToIndexAction()).onFirst().performTouchInput {
            swipeLeft(durationMillis = 1_000L)
        }
        compose.mainClock.advanceTimeBy(400L)
        compose.mainClock.advanceTimeByFrame()
        compose.waitForIdle()

        compose.onAllNodes(hasScrollToIndexAction()).onFirst().performTouchInput {
            swipeLeft(durationMillis = 1_000L)
        }
        compose.mainClock.advanceTimeBy(500L)
        compose.mainClock.advanceTimeByFrame()
        compose.waitForIdle()
        compose.onNodeWithContentDescription(thumbnail(3, 3)).assertExists()
    }
}
