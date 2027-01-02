package com.dculus.tepal.feature.privateshare

import android.graphics.Bitmap
import androidx.lifecycle.SavedStateHandle
import com.dculus.tepal.core.faces.FaceBox
import com.dculus.tepal.core.faces.FaceFinder
import com.dculus.tepal.core.media.MediaState
import com.dculus.tepal.core.media.item
import com.dculus.tepal.core.places.Coordinates
import com.dculus.tepal.core.places.PlaceIndex
import com.dculus.tepal.core.places.PlaceName
import com.dculus.tepal.core.places.PlaceRepository
import com.dculus.tepal.feature.photos.FakeRepository
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class PrivateShareViewModelTest {
    private val repository = FakeRepository()
    private val pictures = FakePictures()
    private val cache = app().cacheDir
    private var finderFails = false
    private val places = object : PlaceRepository {
        override val index = MutableStateFlow(PlaceIndex())

        override suspend fun nameAt(at: Coordinates): PlaceName? = null
    }

    private val finder = object : FaceFinder {
        override fun find(picture: Bitmap) = listOf(FaceBox(0.1f, 0.1f, 0.3f, 0.3f))

        override fun close() = Unit
    }

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun model(saved: SavedStateHandle = SavedStateHandle(), ids: List<Long> = listOf(1, 2)): PrivateShareViewModel {
        val tools = ShareTools(pictures, { if (finderFails) throw IOException("no model") else finder }, cache)
        return PrivateShareViewModel(repository, places, tools, saved, Dispatchers.Unconfined).apply { start(ids) }
    }

    private fun library(vararg ids: Long) {
        repository.library.value = MediaState.Ready(ids.map { item(it) })
    }

    private fun copies() = File(cache, "share").walk().filter { it.isFile }.toList()

    @Test
    fun `videos, kinds that cannot be cleaned and vanished photos are counted and left out`() {
        pictures.facts[2] = PhotoFacts.Unusable
        repository.library.value = MediaState.Ready(listOf(item(1), item(2), item(3).copy(isVideo = true)))

        val ui = model(ids = listOf(1, 2, 3, 4)).ui.value

        assertEquals(listOf(1L), ui.photos.map { it.id })
        assertEquals(listOf(1, 1, 1), listOf(ui.videos, ui.unusable, ui.gone))
        assertTrue(ui.canShare)
    }

    @Test
    fun `the switches start as designed`() {
        library(1, 2)

        assertEquals(ShareOptions(true, true, true, false), model().ui.value.options)
    }

    @Test
    fun `faces are only looked for once blurring is turned on`() {
        library(1, 2)
        val model = model()
        assertEquals(0, model.ui.value.looked)

        model.setOptions(ShareOptions(blurFaces = true))

        assertEquals(2, model.ui.value.looked)
        assertEquals(2, model.ui.value.found)
        assertTrue(model.ui.value.canShare)
    }

    @Test
    fun `without the finder, blurred sharing is not possible`() {
        finderFails = true
        library(1, 2)
        val model = model()

        model.setOptions(ShareOptions(blurFaces = true))

        assertTrue(model.ui.value.finderFailed)
        assertFalse(model.ui.value.canShare)
        model.share()
        assertEquals(Stage.Choosing, model.ui.value.stage)
    }

    @Test
    fun `sharing makes the copies and keeps them for the other app`() {
        library(1, 2)
        val model = model()

        model.share()

        val stage = model.ui.value.stage as Stage.Ready
        assertEquals(listOf("photo-1.jpg", "photo-2.jpg"), stage.files.map { it.name })
        model.opened(stage.files.size)
        assertEquals(Stage.Choosing, model.ui.value.stage)
        assertEquals(2, copies().size)
    }

    @Test
    fun `cancelling leaves no copy behind`() {
        library(1, 2)
        pictures.hold = CompletableDeferred()
        val model = model()
        model.share()
        assertTrue(model.ui.value.stage is Stage.Working)

        model.cancel()

        assertEquals(Stage.Choosing, model.ui.value.stage)
        assertEquals(emptyList<File>(), copies())
    }

    @Test
    fun `what the person added to the blur is still there after the app was closed`() {
        library(1, 2)
        val saved = SavedStateHandle()
        val marks = Marks(clear = setOf(0), spots = listOf(Spot(0.5f, 0.5f)))
        model(saved).apply {
            setOptions(ShareOptions(blurFaces = true))
            setMarks(1, marks)
        }

        val again = model(saved)

        assertTrue(again.ui.value.options.blurFaces)
        assertEquals(marks, again.ui.value.marks[1])
    }
}
