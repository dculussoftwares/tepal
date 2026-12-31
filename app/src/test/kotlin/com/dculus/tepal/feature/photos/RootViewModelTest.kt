package com.dculus.tepal.feature.photos

import androidx.test.core.app.ApplicationProvider
import com.dculus.tepal.core.media.MediaRepository
import com.dculus.tepal.core.media.PhotoAccess
import com.dculus.tepal.finish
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
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Real time: DataStore writes on its own threads. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class RootViewModelTest {
    private val store by lazy { WelcomeStore(ApplicationProvider.getApplicationContext()) }
    private val models = mutableListOf<RootViewModel>()

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() {
        models.finish()
        Dispatchers.resetMain()
    }

    private fun root(repository: MediaRepository) = RootViewModel(repository, store).also(models::add)

    private fun RootViewModel.awaitShows(expected: Boolean) = runBlocking {
        withTimeout(5_000) { showWelcome.first { it == expected } }
    }

    private fun awaitDone() = runBlocking { withTimeout(5_000) { store.isDone.first { it } } }

    @Test
    fun `welcome shows until it is answered, and is remembered`() {
        val viewModel = root(FakeRepository(PhotoAccess.None))
        viewModel.awaitShows(true)

        viewModel.onWelcomeAnswered()

        viewModel.awaitShows(false)
        awaitDone()
        root(FakeRepository(PhotoAccess.None)).awaitShows(false)
    }

    @Test
    fun `access that is already there skips the welcome, even if it is lost later`() {
        val repository = FakeRepository(PhotoAccess.All)
        val viewModel = root(repository)
        assertEquals(false, viewModel.showWelcome.value)
        awaitDone()

        repository.access.value = PhotoAccess.None

        viewModel.awaitShows(false)
    }
}
