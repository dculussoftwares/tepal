package com.dculus.tepal.feature.phototext

import androidx.lifecycle.SavedStateHandle
import com.dculus.tepal.core.media.MediaState
import com.dculus.tepal.core.models.PackState
import com.dculus.tepal.core.models.PackState.Failed.Reason
import com.dculus.tepal.core.text.PhotoText
import com.dculus.tepal.core.text.TextResult
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class PhotoTextViewModelTest {
    private val library = FakeLibrary(photo(1), photo(2, isVideo = true))

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun model(text: FakeText = FakeText(), id: Long = 1) =
        PhotoTextViewModel(SavedStateHandle(mapOf("id" to id)), library, text)

    private fun PhotoTextViewModel.awaitStep(wanted: (PhotoTextStep) -> Boolean) = runBlocking {
        withTimeout(5_000) { ui.first { wanted(it.step) }.step }
    }

    private fun PhotoTextViewModel.awaitProblem(kind: PhotoTextProblem) = awaitStep { it == PhotoTextStep.Problem(kind) }

    @Test
    fun `nothing is downloaded before the person says yes, then the text is read once`() {
        val text = FakeText(FakeModels(PackState.Missing))
        val model = model(text)
        model.awaitStep { it == PhotoTextStep.Ask }
        assertEquals(0, text.models.gets)

        model.download()
        model.awaitStep { it is PhotoTextStep.Getting }
        assertEquals(0, text.reads)
        text.models.state.value = PackState.Ready
        model.awaitStep { it == PhotoTextStep.Reading }
        // A later word from the pack must not start it again.
        text.models.state.value = PackState.Missing
        text.models.state.value = PackState.Ready
        text.result.complete(TextResult.Read(bill))
        model.awaitStep { it is PhotoTextStep.Found }
        assertEquals(1, text.reads)
    }

    @Test
    fun `a failed download says why and can be tried again`() {
        val text = FakeText(FakeModels(PackState.Failed(Reason.NoNetwork)))
        val model = model(text)
        model.awaitStep { it == PhotoTextStep.GetFailed(Reason.NoNetwork) }
        model.retry()
        assertEquals(1, text.models.gets)
        model.awaitStep { it is PhotoTextStep.Getting }
    }

    @Test
    fun `files that went away are fetched again and then read`() {
        val text = FakeText()
        val model = model(text)
        text.result.complete(TextResult.NoModel)
        model.awaitStep { it == PhotoTextStep.GetFailed(Reason.Other) }
        text.result = CompletableDeferred(TextResult.Read(bill))
        model.retry()
        text.models.state.value = PackState.Ready
        model.awaitStep { it is PhotoTextStep.Found }
    }

    @Test
    fun `each way a photo can't be read has its own words`() {
        model(id = 9).awaitProblem(PhotoTextProblem.Gone)
        model(id = 2).awaitProblem(PhotoTextProblem.Video)
        model(FakeText().apply { result.complete(TextResult.Unreadable) }).awaitProblem(PhotoTextProblem.Unreadable)
        model(FakeText().apply { result.complete(TextResult.Read(PhotoText(emptyList()))) }).awaitStep { it == PhotoTextStep.NoText }

        val memory = FakeText().apply { result.complete(TextResult.NoMemory) }
        val model = model(memory)
        model.awaitProblem(PhotoTextProblem.NoMemory)
        memory.result = CompletableDeferred(TextResult.Read(bill))
        model.retry()
        model.awaitStep { it is PhotoTextStep.Found }
    }

    @Test
    fun `a library that failed is read again on request`() {
        library.library.value = MediaState.Failed
        val model = model()
        model.awaitProblem(PhotoTextProblem.LibraryFailed)
        library.library.value = MediaState.Ready(listOf(photo(1)))
        model.retry()
        assertEquals(1, library.refreshes)
        model.awaitStep { it == PhotoTextStep.Reading }
    }

    @Test
    fun `lines are picked and dropped, and copied in reading order`() {
        val model = model(FakeText().apply { result.complete(TextResult.Read(bill)) })
        val found = model.awaitStep { it is PhotoTextStep.Found } as PhotoTextStep.Found
        assertNull(model.ui.value.chosen)
        model.choose(3)
        model.toggle(0)
        model.toggle(2)
        assertEquals("Tea House\nTotal ₹240.00", found.text.only(model.ui.value.chosen!!))
        model.toggle(3)
        assertEquals("Tea House\nTotal", found.text.only(model.ui.value.chosen!!))
        model.stopChoosing()
        assertNull(model.ui.value.chosen)
    }

    @Test
    fun `there is nothing to pick before there is text`() {
        val model = model()
        model.choose(0)
        assertNull(model.ui.value.chosen)
    }

    @Test
    fun `the whole text has one row on each line`() {
        assertEquals("Tea House\nPh: 98400 12345\nTotal ₹240.00", FoundText(bill).whole)
        assertEquals(listOf(Find(FindKind.Total, "₹240.00"), Find(FindKind.Phone, "98400 12345")), FoundText(bill).finds)
    }
}
