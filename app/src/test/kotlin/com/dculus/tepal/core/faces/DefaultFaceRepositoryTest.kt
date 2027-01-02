package com.dculus.tepal.core.faces

import android.app.Activity
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import app.cash.turbine.test
import com.dculus.tepal.core.data.SettingsStore
import com.dculus.tepal.core.data.TepalDatabase
import com.dculus.tepal.core.faces.FacesState.On.Activity as Doing
import com.dculus.tepal.core.media.MediaItem
import com.dculus.tepal.core.media.MediaState
import com.dculus.tepal.core.media.PhotoAccess
import com.dculus.tepal.core.media.item
import com.dculus.tepal.core.ui.selection.FakeMedia
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DefaultFaceRepositoryTest {
    @get:Rule val folder = TemporaryFolder()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val database = Room.databaseBuilder(context, TepalDatabase::class.java, NAME).build()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val settings = SettingsStore({ File(folder.root, "settings.preferences_pb") }, scope)
    private val people = Lookalikes()
    private val anna = people.someone()

    /** Photo 1 to 5 show Anna, 6 shows nobody, 7 is a video. */
    private val media = FakeMedia((1L..7L).map { item(it, video = it == 7L).copy(sizeBytes = it) })
    private val visible = MutableStateFlow(true)
    private val models = FakeModels()
    private val work = FakeWork()
    private val storage = FakeStorage()
    private val power = MutableStateFlow(PowerState(charging = false, batteryLow = false))
    private val read = CopyOnWriteArrayList<Long>()
    private var onRead: (MediaItem) -> List<ReadFace>? = {
        if (it.id == 6L) emptyList() else listOf(readFace(people.picture(anna)))
    }

    private class FakeModels : FaceModels {
        override val state = MutableStateFlow<ModelState>(ModelState.Missing)
        var arrives = true
        var removes = true

        override fun get() {
            state.value = if (arrives) ModelState.Ready else ModelState.Getting(1, 10)
        }

        override fun confirm(activity: Activity) = Unit

        override fun open() = java.nio.ByteBuffer.allocate(0).let { ModelFiles(it, it) }

        override suspend fun bytes() = 1_000L

        override suspend fun remove() = removes.also { if (it) state.value = ModelState.Missing }
    }

    private class FakeWork : FaceWork {
        val calls = CopyOnWriteArrayList<String>()

        override fun ask(onlyWhileCharging: Boolean, anew: Boolean) {
            calls += "ask charging=$onlyWhileCharging anew=$anew"
        }

        override fun askForMore(onlyWhileCharging: Boolean) {
            calls += "more charging=$onlyWhileCharging"
        }

        override suspend fun cancel() {
            calls += "cancel"
        }
    }

    private class FakeStorage : FaceStorage {
        @Volatile var volumes = setOf("external_primary")

        @Volatile var there = emptySet<Long>()

        override fun mounted() = volumes

        override fun stillThere(ids: List<Long>) = ids.toSet() intersect there
    }

    private val repository by lazy {
        DefaultFaceRepository(
            settings = settings,
            media = media,
            visible = visible,
            dao = database.faces(),
            store = FaceStore(database, io = Dispatchers.IO),
            models = models,
            work = work,
            storage = storage,
            power = power,
            open = {
                object : FaceReader {
                    override fun read(item: MediaItem): List<ReadFace>? {
                        read += item.id
                        return onRead(item)
                    }

                    override fun close() = Unit
                }
            },
            cool = {},
            scope = scope,
            compute = Dispatchers.Default,
            scan = Dispatchers.IO,
            now = System::nanoTime,
            settleMillis = 20,
            againMillis = 10,
        )
    }

    @After
    fun close() {
        runBlocking { checkNotNull(scope.coroutineContext[Job]).cancelAndJoin() }
        database.close()
        context.deleteDatabase(NAME)
    }

    private fun check(block: suspend () -> Unit) = runBlocking { withTimeout(20_000) { block() } }

    private suspend fun until(what: suspend () -> Boolean) {
        while (!what()) delay(10)
    }

    private suspend fun doing(activity: Doing) =
        repository.state.first { it is FacesState.On && it.activity == activity } as FacesState.On

    /** Turns it on, lets it look at everything and gives the one person there is. */
    private suspend fun scanned(): Person {
        repository.turnOn()
        repository.checkInBackground(Long.MAX_VALUE)
        doing(Doing.Done)
        return repository.index.first { it.people.isNotEmpty() }.people.single()
    }

    private suspend fun photosKnown() = database.faces().photos().map { it.id }.toSet()

    /** Long enough for something that should not happen. */
    private suspend fun wait() = delay(300)

    @Test
    fun `off means nothing is read, asked for or stored`() = check {
        repository.setWatched(true)
        assertEquals(FacesState.Off, repository.state.first { it != FacesState.Unknown })
        assertEquals(FaceIndex(ready = true), repository.index.first { it.ready })
        wait()

        assertTrue(repository.checkInBackground(Long.MAX_VALUE))
        assertEquals(emptyList<Long>(), read)
        assertEquals(emptyList<String>(), work.calls)
        assertEquals(emptySet<Long>(), photosKnown())
        assertEquals(ModelState.Missing, models.state.value)
    }

    @Test
    fun `it goes from getting the model over waiting and running to done`() = check {
        models.arrives = false
        repository.state.test {
            skipItems(1)
            repository.turnOn()
            while (awaitItem() != FacesState.Getting(1, 10)) Unit
            models.state.value = ModelState.Failed(FacesState.GetFailed.Reason.NoNetwork)
            assertEquals(FacesState.GetFailed(FacesState.GetFailed.Reason.NoNetwork), awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
        models.arrives = true
        repository.turnOn()
        assertEquals(FacesState.On(0, 6, Doing.WaitingForCharger), doing(Doing.WaitingForCharger))

        repository.checkInBackground(Long.MAX_VALUE)

        assertEquals(FacesState.On(6, 6, Doing.Done), doing(Doing.Done))
        assertEquals(listOf(1L, 2L, 3L, 4L, 5L, 6L), read)
    }

    @Test
    fun `it runs by itself only while its page is watched and the app is on screen`() = check {
        visible.value = false
        repository.turnOn()
        repository.setWatched(true)
        doing(Doing.WaitingForCharger)
        wait()
        assertEquals(emptyList<Long>(), read)

        visible.value = true
        doing(Doing.Done)
        assertEquals(6, read.size)

        repository.setWatched(false)
        media.library.value = MediaState.Ready(listOf(item(20).copy(sizeBytes = 20)) + media.items)
        doing(Doing.WaitingForCharger)
        wait()
        assertEquals(6, read.size)
        repository.setWatched(true)
        doing(Doing.Done)
        assertEquals(20L, read.last())
    }

    @Test
    fun `on another page it runs while charging`() = check {
        repository.turnOn()
        doing(Doing.WaitingForCharger)
        wait()
        assertEquals(emptyList<Long>(), read)

        power.value = PowerState(charging = true, batteryLow = false)

        doing(Doing.Done)
        assertEquals(6, read.size)
    }

    @Test
    fun `on the battery it runs on another page only if that is allowed and the battery is not low`() = check {
        power.value = PowerState(charging = false, batteryLow = true)
        repository.turnOn()
        repository.setOnlyWhileCharging(false)
        doing(Doing.WaitingForBattery)
        wait()
        assertEquals(emptyList<Long>(), read)

        power.value = PowerState(charging = false, batteryLow = false)

        doing(Doing.Done)
        assertEquals(6, read.size)
    }

    @Test
    fun `charging does not start it while the app is away or it is paused`() = check {
        visible.value = false
        power.value = PowerState(charging = true, batteryLow = false)
        repository.turnOn()
        doing(Doing.WaitingForCharger)
        wait()
        repository.setPaused(true)
        visible.value = true
        doing(Doing.Paused)
        wait()

        assertEquals(emptyList<Long>(), read)
    }

    @Test
    fun `work in the background gives up while the app is checking, and is asked for again`() = check {
        onRead = {
            Thread.sleep(100)
            emptyList()
        }
        power.value = PowerState(charging = true, batteryLow = false)
        repository.turnOn()
        until { read.isNotEmpty() }

        assertTrue(repository.checkInBackground(Long.MAX_VALUE))
        assertTrue("${read.size}", read.size < 6)
        work.calls.clear()
        visible.value = false

        until { work.calls.contains("ask charging=true anew=false") }
    }

    @Test
    fun `pausing stops the work and going on asks for it again`() = check {
        repository.turnOn()
        doing(Doing.WaitingForCharger)
        until { work.calls.lastOrNull() == "ask charging=true anew=false" }

        repository.setPaused(true)
        doing(Doing.Paused)
        until { work.calls.last() == "cancel" }
        repository.setWatched(true)
        assertTrue(repository.checkInBackground(Long.MAX_VALUE))
        wait()
        assertEquals(emptyList<Long>(), read)

        repository.setPaused(false)
        doing(Doing.Done)
    }

    @Test
    fun `allowing the battery replaces the work asked for`() = check {
        // Low, so that it stays waiting. Otherwise it starts at once, and the state below may never be seen.
        power.value = PowerState(charging = false, batteryLow = true)
        repository.turnOn()
        until { work.calls.isNotEmpty() }
        repository.setOnlyWhileCharging(false)
        doing(Doing.WaitingForBattery)
        until { work.calls.last() == "ask charging=false anew=true" }
    }

    @Test
    fun `a turn that runs out of time asks for another`() = check {
        repository.turnOn()
        doing(Doing.WaitingForCharger)
        assertTrue(repository.checkInBackground(0))

        assertEquals("more charging=true", work.calls.last())
        assertEquals(1, read.size)
    }

    @Test
    fun `names and corrections survive a changed photo and a new scan`() = check {
        val person = scanned()
        assertEquals(5, person.items.size)
        assertTrue(repository.rename(person.id, "Anna"))
        checkNotNull(repository.takeOut(person.id, setOf(2)))
        assertTrue(repository.setMainPhoto(person.id, 4))

        media.library.value = MediaState.Ready(media.items.map { it.copy(modifiedAtSeconds = 5) })
        until { (repository.state.value as? FacesState.On)?.checked == 0 }
        repository.checkInBackground(Long.MAX_VALUE)
        doing(Doing.Done)

        val after = repository.index.first { index -> index.people.any { it.items.all { item -> item.modifiedAtSeconds == 5L } } }
        assertEquals("Anna", after.people.single().name)
        assertEquals(person.id, after.people.single().id)
        assertEquals(4L, after.people.single().face.item.id)
        assertEquals(listOf(1L, 3L, 4L, 5L), after.people.single().items.map { it.id })
    }

    @Test
    fun `with partial access a missing photo means nothing`() = check {
        val person = scanned()
        repository.rename(person.id, "Anna")
        media.access.value = PhotoAccess.Partial
        val all = media.items
        media.library.value = MediaState.Ready(all.take(1))
        assertEquals(1, repository.index.first { it.people.singleOrNull()?.items?.size == 1 }.people.size)
        wait()
        assertEquals((1L..6L).toSet(), photosKnown())

        media.library.value = MediaState.Ready(emptyList())
        media.access.value = PhotoAccess.None
        wait()
        assertEquals((1L..6L).toSet(), photosKnown())

        media.library.value = MediaState.Ready(all)
        assertEquals("Anna", repository.index.first { it.people.singleOrNull()?.items?.size == 5 }.people.single().name)
        assertEquals(6, read.size)
    }

    @Test
    fun `photos on a card that is out are kept, and so are those MediaStore still has`() = check {
        media.library.value = MediaState.Ready(media.items.map { if (it.id <= 2) it.copy(album = it.album.copy(volume = "card")) else it })
        storage.volumes = setOf("external_primary", "card")
        scanned()

        storage.volumes = setOf("external_primary")
        media.gone(1, 2)
        wait()
        assertEquals((1L..6L).toSet(), photosKnown())

        storage.there = setOf(3)
        media.gone(3)
        wait()
        assertEquals((1L..6L).toSet(), photosKnown())
    }

    @Test
    fun `a photo in the bin keeps its faces but is not shown, and one gone for good is forgotten`() = check {
        val person = scanned()
        media.toBin(listOf(1))
        repository.index.first { it.people.singleOrNull()?.items?.size == 4 }
        wait()
        assertEquals((1L..6L).toSet(), photosKnown())

        media.fromBin(listOf(1))
        repository.index.first { it.people.singleOrNull()?.items?.size == 5 }
        assertEquals(6, read.size)

        media.gone(1)
        until { photosKnown() == (2L..6L).toSet() }
        assertEquals(person.id, repository.index.value.people.single().id)
    }

    @Test
    fun `a moved photo hands on what was said about it before it is forgotten`() = check {
        val print = people.picture(anna)
        onRead = { if (it.id == 2L || it.id == 22L) listOf(readFace(print)) else listOf(readFace(people.picture(anna))) }
        val person = scanned()
        repository.takeOut(person.id, setOf(2))

        // The same bytes under a new id, and the old one gone.
        val moved = media.items.single { it.id == 2L }.copy(id = 22)
        media.library.value = MediaState.Ready(listOf(moved) + media.items.filter { it.id != 2L })
        wait()
        assertTrue(2L in photosKnown())

        repository.checkInBackground(Long.MAX_VALUE)
        until { 2L !in photosKnown() }

        assertFalse(repository.index.first { it.ready }.people.single().items.any { it.id == 22L })
    }

    @Test
    fun `turning off leaves nothing`() = check {
        val person = scanned()
        repository.rename(person.id, "Anna")
        assertTrue(repository.spaceUsed() > 1_000 + 5 * PRINT_SIZE)

        assertTrue(repository.turnOff())

        assertEquals(FacesState.Off, repository.state.first { it == FacesState.Off })
        assertEquals("cancel", work.calls.last())
        assertEquals(ModelState.Missing, models.state.value)
        assertEquals(emptySet<Long>(), photosKnown())
        assertEquals(emptyList<Any>(), database.faces().people())
        assertFalse(checkNotNull(settings.settings.value).facesToClear)
        repository.index.first { it == FaceIndex(ready = true) }
        repository.setWatched(true)
        wait()
        assertEquals(6, read.size)
    }

    @Test
    fun `turning off during a scan stops it first`() = check {
        onRead = {
            Thread.sleep(30)
            listOf(readFace(people.picture(anna)))
        }
        repository.turnOn()
        repository.setWatched(true)
        until { read.size == 2 }

        assertTrue(repository.turnOff())
        wait()

        assertEquals(emptySet<Long>(), photosKnown())
        assertTrue("${read.size}", read.size <= 3)
    }

    @Test
    fun `what could not be deleted is tried again at the next start`() = check {
        scanned()
        models.removes = false

        assertFalse(repository.turnOff())

        assertTrue(checkNotNull(settings.settings.value).facesToClear)
        assertEquals(FacesState.Off, repository.state.first { it == FacesState.Off })
    }

    @Test
    fun `a start after an unfinished turning off finishes it`() = check {
        settings.settings.first { it != null }
        settings.setFaceGroups(true)
        settings.setFaceGroups(false)
        models.state.value = ModelState.Ready

        repository.state.first { it == FacesState.Off }
        until { settings.settings.value?.facesToClear == false }

        assertEquals(ModelState.Missing, models.state.value)
        assertEquals(listOf("cancel"), work.calls)
    }

    private companion object {
        const val NAME = "face-repository.db"
    }
}
