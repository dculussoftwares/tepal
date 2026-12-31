package com.dculus.tepal.feature.photos

import app.cash.turbine.test
import com.dculus.tepal.core.data.ThemeChoice
import com.dculus.tepal.core.media.MediaState
import com.dculus.tepal.core.media.PhotoAccess
import com.dculus.tepal.core.media.item
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class PhotosViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private val repository = FakeRepository()

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `follows access and the library as they change while open`() = runTest(dispatcher) {
        PhotosViewModel(repository, dispatcher).state.test {
            assertEquals(PhotosUiState.Loading, awaitItem())

            repository.library.value = MediaState.Ready(listOf(item(1), item(2)))
            val all = awaitItem() as PhotosUiState.Content
            assertEquals(2, all.timeline.count)
            assertEquals(false, all.partial)

            repository.access.value = PhotoAccess.Partial
            assertTrue((awaitItem() as PhotosUiState.Content).partial)

            repository.access.value = PhotoAccess.None
            assertEquals(PhotosUiState.NoAccess, awaitItem())

            repository.library.value = MediaState.Loading
            repository.access.value = PhotoAccess.All
            assertEquals(PhotosUiState.Loading, awaitItem())

            repository.library.value = MediaState.Ready(emptyList())
            assertEquals(PhotosUiState.Empty(partial = false), awaitItem())

            repository.library.value = MediaState.Failed
            assertEquals(PhotosUiState.Failed, awaitItem())
        }
    }

    @Test
    fun `WhatsApp is left out or shown as the setting says, while the app is open`() = runTest(dispatcher) {
        val whatsApp = "Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Images/"
        val show = MutableStateFlow(false)
        repository.library.value = MediaState.Ready(listOf(item(1), item(2, path = whatsApp)))

        PhotosViewModel(repository, dispatcher, show).state.test {
            val without = awaitItem() as PhotosUiState.Content
            assertEquals(1, without.timeline.count)
            assertEquals("everything shared is still counted", 2, without.shared)

            show.value = true
            assertEquals(2, (awaitItem() as PhotosUiState.Content).timeline.count)

            show.value = false
            repository.library.value = MediaState.Ready(listOf(item(2, path = whatsApp)))
            assertEquals(PhotosUiState.Empty(partial = false, shared = 1), expectMostRecentItem())
        }
    }

    @Test
    fun `the theme follows the setting, and choosing one saves it`() = runTest(dispatcher) {
        val saved = MutableStateFlow(ThemeChoice.Night)
        val viewModel = PhotosViewModel(repository, dispatcher, theme = saved, saveTheme = { saved.value = it })

        viewModel.theme.test {
            assertEquals(ThemeChoice.Night, expectMostRecentItem())
            viewModel.setTheme(ThemeChoice.Day)
            assertEquals(ThemeChoice.Day, awaitItem())
        }
    }

}
