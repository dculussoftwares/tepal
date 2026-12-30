package com.dculus.tepal.feature.editor

import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import com.dculus.tepal.core.media.Album
import com.dculus.tepal.core.media.MediaItem
import com.dculus.tepal.core.media.MediaRepository
import com.dculus.tepal.core.media.MediaState
import com.dculus.tepal.core.media.PhotoAccess
import com.dculus.tepal.feature.editor.edit.AdjustTool
import com.dculus.tepal.feature.editor.edit.CropHandle
import com.dculus.tepal.feature.editor.edit.CropRect
import com.dculus.tepal.feature.editor.edit.CropShape
import com.dculus.tepal.feature.editor.edit.EditCodec
import com.dculus.tepal.feature.editor.edit.Filter
import com.dculus.tepal.feature.editor.edit.TextColour
import com.dculus.tepal.feature.editor.edit.TextItem
import com.dculus.tepal.feature.editor.edit.EditParams
import com.dculus.tepal.feature.editor.edit.EditorImages
import com.dculus.tepal.feature.editor.edit.LoadResult
import com.dculus.tepal.feature.editor.edit.LoadedPhoto
import com.dculus.tepal.feature.editor.edit.Orientation
import com.dculus.tepal.feature.editor.edit.OutputSize
import com.dculus.tepal.feature.editor.edit.SaveError
import com.dculus.tepal.feature.editor.edit.SaveOutcome
import com.dculus.tepal.feature.editor.edit.SavePlan
import com.dculus.tepal.feature.editor.edit.SourceImage
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

class FakeRepository(vararg items: MediaItem) : MediaRepository {
    override val access = MutableStateFlow(PhotoAccess.All)
    override val library = MutableStateFlow<MediaState>(MediaState.Ready(items.toList()))
    override val bin = MutableStateFlow<MediaState>(MediaState.Ready(emptyList()))
    override val albums: Flow<List<Album>> = emptyFlow()
    var refreshes = 0
    override fun onAccessMayHaveChanged() = Unit
    override fun refresh() {
        refreshes++
    }
}

class FakeImages : EditorImages {
    var result: LoadResult = LoadResult.Loaded(
        LoadedPhoto(
            SourceImage(400, 300, Orientation.Normal, "image/jpeg", true),
            Bitmap.createBitmap(40, 30, Bitmap.Config.ARGB_8888),
        ),
    )
    var plan = SavePlan(OutputSize(400, 300, false), false)
    var outcome = CompletableDeferred<SaveOutcome>()
    val saves = mutableListOf<EditParams>()
    var cancelled = false

    override suspend fun load(item: MediaItem, maxPreviewPixels: Long) = result

    override fun plan(photo: LoadedPhoto, params: EditParams) = plan

    override suspend fun save(
        item: MediaItem,
        params: EditParams,
        plan: SavePlan,
        onProgress: (Float) -> Unit,
    ): SaveOutcome {
        assertEquals("saved as planned", this.plan, plan)
        saves += params
        onProgress(0.5f)
        return try {
            outcome.await()
        } catch (e: kotlin.coroutines.cancellation.CancellationException) {
            cancelled = true
            throw e
        }
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class ViewModelTest {
    private val images = FakeImages()
    private val repository = FakeRepository(item(1), item(2, "video/mp4", isVideo = true))
    private val handle = SavedStateHandle(mapOf("id" to 1L))

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun model(saved: SavedStateHandle = handle, library: MediaRepository = repository) =
        EditorViewModel(saved, library, images).apply { load(1_000_000) }

    private val EditorViewModel.now get() = state.value

    @Test
    fun `videos, vanished items and unreadable or unsupported files say why`() {
        assertEquals(EditorProblem.Video, model(SavedStateHandle(mapOf("id" to 2L))).now.problem)
        assertEquals(EditorProblem.Gone, model(SavedStateHandle(mapOf("id" to 3L))).now.problem)
        assertEquals(EditorProblem.LibraryFailed, model(library = FakeRepository().apply { library.value = MediaState.Failed }).now.problem)
        images.result = LoadResult.Unsupported
        assertEquals(EditorProblem.Unsupported, model().now.problem)
        images.result = LoadResult.Unreadable
        assertEquals(EditorProblem.Unreadable, model().now.problem)
    }

    @Test
    fun `a failed library can be tried again`() {
        repository.library.value = MediaState.Failed
        val model = model()
        assertEquals(EditorProblem.LibraryFailed, model.now.problem)

        repository.library.value = MediaState.Ready(listOf(item(1)))
        model.retry(1_000_000)

        assertNull(model.now.problem)
        assertTrue(model.now.photo != null)
        assertEquals(1, repository.refreshes)
    }

    @Test
    fun `there is nothing to lose until the picture changes, and nothing after undoing it`() {
        val model = model()
        assertFalse(model.now.hasChanges)
        model.selectTool(AdjustTool.Warmth)
        model.pickShape(CropShape.Free)
        assertFalse(model.now.hasChanges)

        model.rotate()
        assertTrue(model.now.hasChanges)

        model.undo()
        assertFalse(model.now.hasChanges)
    }

    @Test
    fun `a whole slider movement or crop drag is one step of undo`() {
        val model = model()
        (1..20).forEach { model.setAdjustment(AdjustTool.Brightness, it) }
        model.endChange()
        (1..5).forEach { model.dragCrop(CropRect.Full, CropHandle.Right, -0.05f * it, 0f) }
        model.endChange()

        model.undo()
        assertEquals(CropRect.Full, model.now.params.crop)
        assertEquals(20, model.now.params.adjustments.brightness)
        model.undo()
        assertEquals(EditParams(), model.now.params)
        assertFalse(model.now.canUndo)
    }

    @Test
    fun `a slider put back where it started is not a step`() {
        val model = model()
        model.setAdjustment(AdjustTool.Contrast, 9)
        model.setAdjustment(AdjustTool.Contrast, 0)
        model.endChange()

        assertFalse(model.now.canUndo)
    }

    @Test
    fun `reset puts the crop back and keeps the colours`() {
        val model = model()
        model.setAdjustment(AdjustTool.Colour, 12)
        model.endChange()
        model.rotate()
        model.pickShape(CropShape.Square)

        model.resetCrop()

        assertEquals(0, model.now.params.turns)
        assertEquals(CropRect.Full, model.now.params.crop)
        assertEquals(12, model.now.params.adjustments.colour)
    }

    @Test
    fun `choices, undo history, tab and open question come back after the app is killed`() {
        val first = model()
        first.rotate()
        first.pickShape(CropShape.Square)
        first.selectTab(EditorTab.Adjust)
        first.selectTool(AdjustTool.Colour)
        first.setAdjustment(AdjustTool.Colour, -30)
        first.endChange()
        first.askToLeave(true)

        // Only what was written into the handle survives.
        val restored = model(SavedStateHandle(handle.keys().associateWith { handle.get<Any>(it) }))

        assertEquals(first.now.params, restored.now.params)
        assertEquals(EditorTab.Adjust, restored.now.tab)
        assertEquals(AdjustTool.Colour, restored.now.tool)
        assertTrue(restored.now.askToLeave)
        restored.undo()
        restored.undo()
        restored.undo()
        assertEquals(EditParams(), restored.now.params)
    }

    private fun EditorViewModel.add(words: String) {
        write(NEW_TEXT)
        finishWriting(words)
    }

    @Test
    fun `every filter and text step can be undone, and each counts as a change`() {
        val model = model()
        val steps = mutableListOf(model.now.params)
        fun step(action: () -> Unit) {
            action()
            steps += model.now.params
        }

        step { model.pickFilter(Filter.Sepia) }
        step {
            (90 downTo 60).forEach(model::setStrength)
            model.endChange()
        }
        step { model.add("Hello") }
        step { model.changeText { copy(colour = TextColour.Yellow) } }
        step { model.changeText { scaled(2f) } }
        step { model.moveText(0.1f, 0f) }
        step {
            repeat(5) { model.dragText(0.01f, 0.01f, 1.02f, 3f) }
            model.endChange()
        }
        step {
            model.write(model.now.selectedId)
            model.finishWriting("Goodbye")
        }
        step { model.deleteText() }
        assertEquals("every step changed something", steps.size, steps.zipWithNext().count { it.first != it.second } + 1)

        steps.dropLast(1).asReversed().forEach {
            model.undo()
            assertEquals(it, model.now.params)
        }
        assertFalse(model.now.canUndo)
        assertFalse(model.now.hasChanges)
    }

    @Test
    fun `text on its own is worth saving and warns before leaving, and blank words add nothing`() {
        val model = model()
        model.add("   ")
        assertFalse(model.now.hasChanges)
        assertFalse(model.now.canUndo)

        model.add("Hi")

        assertTrue(model.now.hasChanges)
    }

    @Test
    fun `filters, text, the chosen item and a half typed one come back after the app is killed`() {
        val first = model()
        first.selectTab(EditorTab.Text)
        first.pickFilter(Filter.Noir)
        first.add("வணக்கம் 👋")
        first.add("مرحبا")
        first.rotate()
        first.selectText(1)
        first.write(1)

        val restored = model(SavedStateHandle(handle.keys().associateWith { handle.get<Any>(it) }))

        assertEquals(first.now.params, restored.now.params)
        assertEquals(1, restored.now.selectedId)
        assertEquals(1, restored.now.writing)
        assertEquals(EditorTab.Text, restored.now.tab)
        repeat(4) { restored.undo() }
        assertEquals(EditParams(), restored.now.params)
    }

    @Test
    fun `history stays capped and small enough to save however much text there is`() {
        val model = model()
        repeat(TextItem.MAX_ITEMS + 3) { model.add("$it" + "த".repeat(200)) }
        assertEquals(TextItem.MAX_ITEMS, model.now.params.texts.size)
        repeat(200) { model.moveText(if (it % 2 == 0) 0.01f else -0.01f, 0f) }

        val saved = handle.get<ByteArray>("edits")!!

        assertTrue("${saved.size} bytes", saved.size < 40_000)
        assertEquals(41, EditCodec.decode(saved).size)
    }

    @Test
    fun `saving once at a time, with progress, then reports the copy`() {
        val model = model()
        model.rotate()

        model.save()
        model.save()
        assertEquals(0.5f, model.now.saving)
        model.rotate()
        assertEquals("no edits while saving", 3, model.now.params.turns)

        val uri = Uri.parse("content://copy/1")
        images.outcome.complete(SaveOutcome.Saved(uri))

        assertEquals(1, images.saves.size)
        assertEquals(uri, model.now.saved)
        assertNull(model.now.saving)
        assertFalse("nothing to lose after saving", model.now.hasChanges)
    }

    @Test
    fun `nothing is saved when nothing changed`() {
        model().save()

        assertEquals(0, images.saves.size)
    }

    @Test
    fun `a smaller copy or a lost location is confirmed first`() {
        images.plan = SavePlan(OutputSize(10, 10, true), false)
        val model = model()
        model.rotate()

        model.save()
        assertEquals(0, images.saves.size)
        model.dismissNotice()
        assertEquals(0, images.saves.size)

        model.save()
        model.confirmSave()
        assertEquals(1, images.saves.size)
    }

    @Test
    fun `a cancelled save stops and keeps the edits`() {
        val model = model()
        model.rotate()
        model.save()

        model.cancelSave()

        assertTrue(images.cancelled)
        assertNull(model.now.saving)
        assertNull(model.now.saved)
        assertTrue(model.now.hasChanges)
    }

    @Test
    fun `a failed save says why and can be tried again`() {
        val model = model()
        model.rotate()
        images.outcome.complete(SaveOutcome.Failed(SaveError.NoSpace))

        model.save()

        assertEquals(SaveError.NoSpace, model.now.saveError)
        assertTrue(model.now.hasChanges)
        model.dismissError()
        model.save()
        assertEquals(2, images.saves.size)
    }
}
