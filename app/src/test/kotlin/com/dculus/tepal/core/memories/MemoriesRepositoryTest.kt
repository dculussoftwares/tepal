package com.dculus.tepal.core.memories

import com.dculus.tepal.core.faces.FakeFaceRepository
import com.dculus.tepal.core.faces.faceIndex
import com.dculus.tepal.core.faces.person
import com.dculus.tepal.core.media.AlbumKey
import com.dculus.tepal.core.media.MediaState
import com.dculus.tepal.core.media.PhotoAccess
import com.dculus.tepal.core.places.Coordinates
import com.dculus.tepal.core.places.PlaceGroup
import com.dculus.tepal.core.places.PlaceIndex
import com.dculus.tepal.core.places.PlaceName
import com.dculus.tepal.core.places.PlaceRepository
import com.dculus.tepal.feature.photos.FakeRepository
import java.io.File
import java.time.LocalDate
import java.time.ZoneOffset
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

internal class FakePlaces(index: PlaceIndex = PlaceIndex(ready = true)) : PlaceRepository {
    override val index = MutableStateFlow(index)

    override suspend fun nameAt(at: Coordinates): PlaceName? = null
}

@RunWith(RobolectricTestRunner::class)
class MemoriesRepositoryTest {
    @get:Rule val folder = TemporaryFolder()

    private val job = Job()
    private val scope = CoroutineScope(job + Dispatchers.Default)

    private val camera = taken(1, "2026-01-02")
    private val whatsApp = taken(2, "2026-01-02", 60, path = "Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Images/")
    private val older = taken(3, "2024-01-02", path = "Pictures/Trip/")

    private val media = FakeRepository().apply { library.value = MediaState.Ready(listOf(camera, whatsApp, older)) }
    private val places = FakePlaces()
    private val faces = FakeFaceRepository()
    private val showWhatsApp = MutableStateFlow(false)
    private val store by lazy { HiddenStore({ File(folder.root, "memories.preferences_pb") }, scope) }
    private val repository by lazy {
        MemoriesRepository(media, store, showWhatsApp, places, faces, scope, Dispatchers.Default) {
            Today(LocalDate.parse("2027-01-02"), ZoneOffset.UTC)
        }
    }

    @After
    fun stop() {
        scope.cancel()
    }

    private fun run(block: suspend () -> Unit) = runBlocking { withTimeout(10_000) { block() } }

    /** Waits until the memories hold exactly these ids, the newest year first. */
    private suspend fun shows(vararg ids: Long) {
        repository.state.filterNotNull().first { memories -> memories.list.flatMap { it.items }.map { it.id } == ids.toList() }
    }

    @Test
    fun `WhatsApp photos follow the setting`() = run {
        shows(1, 3)

        showWhatsApp.value = true

        shows(1, 2, 3)
    }

    @Test
    fun `a hidden day is gone at once, and comes back with Show again`() = run {
        shows(1, 3)
        val day = HiddenThing.day(LocalDate.parse("2026-01-02"))

        assertTrue(store.hide(day))
        shows(3)
        assertEquals(listOf(day), store.things.first())

        store.showAgain(day)
        shows(1, 3)
    }

    @Test
    fun `a hidden album is gone`() = run {
        store.hide(HiddenThing.album(AlbumKey("external_primary", "Pictures/Trip/"), "Trip"))

        shows(1)
    }

    @Test
    fun `a hidden place stays hidden without location access`() = run {
        val munnar = town("Munnar")
        places.index.value = PlaceIndex(mapOf(3L to munnar), listOf(PlaceGroup(munnar, listOf(older))), ready = true)
        store.hide(HiddenThing.place(munnar, setOf(3)))
        shows(1)

        // Taken back: no names at all.
        places.index.value = PlaceIndex(ready = true)

        shows(1)
    }

    @Test
    fun `a photo that is named later at a hidden place is hidden too`() = run {
        val munnar = town("Munnar")
        store.hide(HiddenThing.place(munnar, emptySet()))
        places.index.value = PlaceIndex(mapOf(1L to munnar), ready = true)

        shows(3)
    }

    @Test
    fun `a hidden person is hidden by the snapshot, and by name when groups are made again`() = run {
        store.hide(HiddenThing.person(7, "Priya", setOf(1)))
        shows(3)

        faces.index.value = faceIndex(listOf(person(99, "Priya", listOf(older))))

        repository.state.filterNotNull().first { it.list.isEmpty() }
    }

    @Test
    fun `nothing is said before the library is read`() = run {
        media.library.value = MediaState.Loading
        val job = scope.run { repository.state }

        assertEquals(null, job.value)
    }

    @Test
    fun `no access gives no memories`() = run {
        media.access.value = PhotoAccess.None

        assertEquals(Memories(), repository.now())
    }
}
