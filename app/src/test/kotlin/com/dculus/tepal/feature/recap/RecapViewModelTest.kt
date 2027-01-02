package com.dculus.tepal.feature.recap

import android.graphics.Bitmap
import androidx.core.graphics.createBitmap
import androidx.lifecycle.SavedStateHandle
import com.dculus.tepal.core.data.SettingsStore
import com.dculus.tepal.core.faces.FaceCrop
import com.dculus.tepal.core.faces.FaceIndex
import com.dculus.tepal.core.faces.FakeFaceRepository
import com.dculus.tepal.core.faces.Person
import com.dculus.tepal.core.media.MediaItem
import com.dculus.tepal.core.media.MediaState
import com.dculus.tepal.core.media.PhotoAccess
import com.dculus.tepal.core.media.item
import com.dculus.tepal.core.places.Coordinates
import com.dculus.tepal.core.places.PlaceIndex
import com.dculus.tepal.core.places.PlaceName
import com.dculus.tepal.core.places.PlaceRepository
import com.dculus.tepal.core.ui.selection.FakeMedia
import java.io.File
import java.time.ZoneOffset
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RecapViewModelTest {
    @get:Rule
    val folder = TemporaryFolder()

    /** 2 January 2027. */
    private val now = 1_798_891_200_000L

    private val items: List<MediaItem> = List(40) { item(it + 1L, 1_780_000_000_000L + it * 3_600_000L) }

    private val places = object : PlaceRepository {
        override val index = MutableStateFlow(PlaceIndex())

        override suspend fun nameAt(at: Coordinates): PlaceName? = null
    }

    @Before
    fun main() = Dispatchers.setMain(Dispatchers.Unconfined)

    @After
    fun reset() = Dispatchers.resetMain()

    private val library = FakeMedia(items)
    private val faces = FakeFaceRepository()
    private val settings by lazy {
        SettingsStore({ File(folder.root, "test.preferences_pb") }, CoroutineScope(Dispatchers.Unconfined))
    }

    private fun model() = RecapViewModel(
        library,
        places,
        faces,
        settings,
        CardExport(folder.root, SavingChanges(), Dispatchers.Unconfined),
        { createBitmap(4, 4, Bitmap.Config.ARGB_8888) },
        SavedStateHandle(),
        Dispatchers.Unconfined,
        { now },
        { ZoneOffset.UTC },
    )

    private fun RecapViewModel.content(until: (RecapState.Content) -> Boolean = { true }) = runBlocking {
        withTimeout(10_000) { state.filterIsInstance<RecapState.Content>().first(until) }
    }

    @Test
    fun `offers the year before in January and says when access is partial`() {
        val content = model().content()
        assertEquals(Period(2026), content.recap.period)
        assertEquals(false, content.partial)
        library.access.value = PhotoAccess.Partial
        assertEquals(true, model().content().partial)
    }

    @Test
    fun `people are read only while face groups are on`() {
        faces.index.value = FaceIndex(listOf(Person(1, "Amma", FaceCrop(items[0], 0f, 0f, 1f, 1f), items)))
        val model = model()
        assertEquals(emptyList<TopPerson>(), model.content().recap.people)
        settings.setFaceGroups(true)
        assertEquals("Amma", model.content { it.recap.people.isNotEmpty() }.recap.people.single().name)
    }

    @Test
    fun `too few photos offer nothing`() = runBlocking {
        library.library.value = MediaState.Ready(items.take(29))
        val state = withTimeout(10_000) { model().state.first { it != RecapState.Loading } }
        assertEquals(RecapState.Empty, state)
    }

    @Test
    fun `Made with Tepal is remembered`() = runBlocking {
        val model = model()
        assertEquals(true, model.madeWith.first())
        model.setMadeWith(false)
        assertEquals(false, model.madeWith.first { !it })
    }
}
