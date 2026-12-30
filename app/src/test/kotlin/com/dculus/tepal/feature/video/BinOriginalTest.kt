package com.dculus.tepal.feature.video

import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import com.dculus.tepal.core.media.CopyFormat
import com.dculus.tepal.core.media.MediaChanges
import com.dculus.tepal.core.media.MediaItem
import com.dculus.tepal.core.media.SaveResult
import com.dculus.tepal.core.media.item
import com.dculus.tepal.core.ui.selection.FakeFileChanges
import com.dculus.tepal.core.ui.selection.FakeMedia
import java.io.OutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

private val COPY = Uri.parse("content://media/external_primary/video/media/8")

/** The original may only go to the bin while the smaller copy is there and opens. */
@RunWith(RobolectricTestRunner::class)
class BinOriginalTest {
    @get:Rule val folder = TemporaryFolder()

    private val dispatcher = StandardTestDispatcher()
    private val files = FakeFileChanges()
    private val changes = object : MediaChanges by files {
        override suspend fun saveCopy(
            source: MediaItem,
            output: CopyFormat,
            write: suspend (OutputStream) -> Unit,
        ): SaveResult = SaveResult.Saved(COPY)
    }
    private val original = item(7).copy(isVideo = true, sizeBytes = 60_000_000)
    private var copyOpens = true

    @Before
    fun setMain() = Dispatchers.setMain(dispatcher)

    @After
    fun resetMain() = Dispatchers.resetMain()

    private fun TestScope.savedSmaller(): VideoViewModel {
        val saver = VideoSaver(
            folder.root,
            { uri ->
                when (uri) {
                    original.uri -> info()
                    COPY -> if (copyOpens) info() else throw VideoFailure(VideoError.Gone)
                    else -> info(width = 1280, height = 720)
                }
            },
            { _, output, _ -> output.writeBytes(ByteArray(100)) },
            changes,
            object : FreeSpace {
                override fun cache() = Long.MAX_VALUE
                override fun volume(name: String) = Long.MAX_VALUE
                override fun sameStorage(volume: String) = false
            },
            dispatcher,
        )
        val frames = VideoFrames { _, _, _ -> emptyFlow() }
        val model = VideoViewModel(SavedStateHandle(mapOf("id" to 7L)), FakeMedia(listOf(original)), saver, changes, frames)
        advanceUntilIdle()
        model.makeSmaller()
        advanceUntilIdle()
        assertNotNull(model.state.value.toString(), model.state.value.saved)
        assertEquals(0, files.asked.size)
        return model
    }

    @Test
    fun `saving never asks for the bin by itself, and the person may`() = TestScope(dispatcher).runTest {
        val model = savedSmaller()

        model.binOriginal()
        advanceUntilIdle()

        assertEquals(listOf(7L), files.asked.single().ids)
    }

    @Test
    fun `a copy that is gone keeps the original`() = TestScope(dispatcher).runTest {
        val model = savedSmaller()
        copyOpens = false

        model.binOriginal()
        advanceUntilIdle()

        assertEquals(0, files.asked.size)
        assertEquals(VideoError.CopyGone, model.state.value.error)
        assertEquals(null, model.state.value.saved)
    }

    @Test
    fun `it is checked after our own confirmation too`() = TestScope(dispatcher).runTest {
        files.skipsConfirmation = true
        val model = savedSmaller()
        model.binOriginal()
        copyOpens = false

        model.confirmBin()
        advanceUntilIdle()

        assertEquals(0, files.asked.size)
        assertEquals(VideoError.CopyGone, model.state.value.error)
    }
}
