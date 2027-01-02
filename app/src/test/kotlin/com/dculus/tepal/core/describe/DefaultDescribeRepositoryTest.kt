package com.dculus.tepal.core.describe

import android.app.Activity
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.dculus.tepal.core.data.SettingsStore
import com.dculus.tepal.core.data.TepalDatabase
import com.dculus.tepal.core.data.scrub
import com.dculus.tepal.core.describe.DescribeState.On.Activity as Doing
import com.dculus.tepal.core.faces.FaceStorage
import com.dculus.tepal.core.faces.PowerState
import com.dculus.tepal.core.media.MediaItem
import com.dculus.tepal.core.media.MediaState
import com.dculus.tepal.core.media.PhotoAccess
import com.dculus.tepal.core.media.item
import com.dculus.tepal.core.models.ModelPack
import com.dculus.tepal.core.models.PackState
import com.dculus.tepal.core.models.ScanTurn
import com.dculus.tepal.core.ui.selection.FakeMedia
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DefaultDescribeRepositoryTest {
    @get:Rule val folder = TemporaryFolder()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val database = Room.databaseBuilder(context, TepalDatabase::class.java, NAME).build()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val settings = SettingsStore({ File(folder.root, "settings.preferences_pb") }, scope)

    /** Photo 1 to 4 are ever less like the wish, 5 is a video. */
    private val media = FakeMedia((1L..5L).map { item(it, video = it == 5L) })
    private val visible = MutableStateFlow(true)
    private val pack = FakePack()
    private val work = FakeWork()
    private val storage = FakeStorage()
    private val power = MutableStateFlow(PowerState(charging = false, batteryLow = false))
    private val turn = ScanTurn()
    private val read = CopyOnWriteArrayList<Long>()
    private val wordsOpen = AtomicInteger()
    private val wordsRead = CopyOnWriteArrayList<String>()

    private class FakePack : ModelPack {
        override val state = MutableStateFlow<PackState>(PackState.Missing)
        var arrives = true
        var removes = true

        override fun check() = Unit

        override fun get() {
            state.value = if (arrives) PackState.Ready else PackState.Getting(1, 10)
        }

        override fun confirm(activity: Activity) = Unit

        override fun open(file: String) = null

        override suspend fun bytes() = 1_000L

        override suspend fun remove() = removes.also { if (it) state.value = PackState.Missing }
    }

    private class FakeWork : DescribeWork {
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
        DefaultDescribeRepository(
            settings = settings,
            media = media,
            visible = visible,
            dao = database.photoMeanings(),
            scrub = { database.scrub() },
            pack = pack,
            work = work,
            storage = storage,
            power = power,
            openPhotos = {
                object : PhotoReader {
                    override fun read(item: MediaItem): Seen {
                        read += item.id
                        return Seen.Meaning(packed(meaning(0.36f - item.id * 0.02f)))
                    }

                    override fun close() = Unit
                }
            },
            openWords = {
                wordsOpen.incrementAndGet()
                object : WordReader {
                    override fun read(words: String): Wanted {
                        wordsRead += words
                        return if (words == "nothing") Wanted(FloatArray(MEANING_SIZE).also { it[9] = 1f }, 0.3f) else aWish()
                    }

                    override fun close() {
                        wordsOpen.decrementAndGet()
                    }
                }
            },
            cool = {},
            scope = scope,
            compute = Dispatchers.Default,
            scan = Dispatchers.IO,
            now = { System.nanoTime() / 1_000_000 },
            turn = turn,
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
        repository.state.first { it is DescribeState.On && it.activity == activity } as DescribeState.On

    private suspend fun checked() {
        repository.turnOn()
        doing(Doing.WaitingForCharger)
        repository.checkInBackground(Long.MAX_VALUE)
        doing(Doing.Done)
    }

    private suspend fun known() = database.photoMeanings().versions().first().map { it.id }.toSet()

    /** Long enough for something that should not happen. */
    private suspend fun wait() = delay(300)

    @Test
    fun `off means nothing is read, asked for, opened or stored`() = check {
        power.value = PowerState(charging = true, batteryLow = false)
        assertEquals(DescribeState.Off, repository.state.first { it != DescribeState.Unknown })
        assertNull(repository.find("cat").first())
        assertEquals(emptyList<String>(), repository.finding(listOf("cat")).first())
        wait()

        assertTrue(repository.checkInBackground(Long.MAX_VALUE))
        assertEquals(emptyList<Long>(), read)
        assertEquals(emptyList<String>(), work.calls)
        assertEquals(emptySet<Long>(), known())
        assertEquals(PackState.Missing, pack.state.value)
        assertEquals(0, wordsOpen.get())
    }

    @Test
    fun `it goes from getting the model over waiting to done, and leaves out videos`() = check {
        pack.arrives = false
        repository.turnOn()
        repository.state.first { it == DescribeState.Getting(PackState.Getting(1, 10)) }
        pack.state.value = PackState.Failed(PackState.Failed.Reason.NoNetwork)
        repository.state.first { it == DescribeState.Getting(PackState.Failed(PackState.Failed.Reason.NoNetwork)) }

        pack.arrives = true
        checked()

        assertEquals(DescribeState.On(4, 4, Doing.Done), repository.state.value)
        assertEquals(listOf(1L, 2L, 3L, 4L), read)
    }

    @Test
    fun `while the app is open it follows the same battery rules`() = check {
        repository.turnOn()
        doing(Doing.WaitingForCharger)
        wait()
        assertEquals(emptyList<Long>(), read)

        power.value = PowerState(charging = false, batteryLow = true)
        repository.setOnlyWhileCharging(false)
        doing(Doing.WaitingForBattery)
        until { work.calls.last() == "ask charging=false anew=true" }
        wait()
        assertEquals(emptyList<Long>(), read)

        visible.value = false
        power.value = PowerState(charging = true, batteryLow = false)
        wait()
        assertEquals(emptyList<Long>(), read)

        visible.value = true
        doing(Doing.Done)
        assertEquals(4, read.size)
    }

    @Test
    fun `it says that faces go first`() = check {
        val faces = CompletableDeferred<Unit>()
        scope.launch { turn.first { faces.await() } }
        power.value = PowerState(charging = true, batteryLow = false)
        repository.turnOn()
        doing(Doing.WaitingForFaces)
        wait()
        assertEquals(emptyList<Long>(), read)

        faces.complete(Unit)
        doing(Doing.Done)
    }

    @Test
    fun `it finds by words, and keeps them only while somebody searches`() = check {
        checked()
        val found = checkNotNull(repository.find("cat").first { it?.best?.size == 2 })
        assertEquals(listOf(1L, 2L), found.best.map { it.id })
        assertEquals(listOf(3L, 4L), found.maybe.map { it.id })
        assertTrue(checkNotNull(repository.find("nothing").first { it != null }).isEmpty)
        assertEquals(listOf("cat"), repository.finding(listOf("nothing", "cat")).first { it.isNotEmpty() })

        // The model that reads words is closed soon after the last search.
        until { wordsOpen.get() == 0 }
    }

    @Test
    fun `results follow the library, and the words are read only once`() = check {
        checked()
        val seen = CopyOnWriteArrayList<List<Long>>()
        val search = scope.launch { repository.find("cat").collect { found -> seen += found?.best.orEmpty().map { it.id } } }
        until { seen.lastOrNull() == listOf(1L, 2L) }
        media.toBin(listOf(1))
        until { seen.last() == listOf(2L, 3L) || seen.last() == listOf(2L) }
        search.cancelAndJoin()

        assertEquals(listOf("cat"), wordsRead)
    }

    @Test
    fun `a photo gone for good is forgotten, one in the bin, on a card that is out or still in MediaStore is not`() = check {
        media.library.value = MediaState.Ready(media.items.map { if (it.id == 1L) it.copy(album = it.album.copy(volume = "card")) else it })
        checked()
        val all = (1L..4L).toSet()

        media.toBin(listOf(2))
        media.gone(1)
        wait()
        assertEquals(all, known())

        storage.there = setOf(3)
        media.gone(3)
        wait()
        assertEquals(all, known())

        media.gone(4)
        until { known() == setOf(1L, 2L, 3L) }
    }

    @Test
    fun `with partial access a missing photo means nothing`() = check {
        checked()
        media.access.value = PhotoAccess.Partial
        media.gone(1, 2)
        wait()
        assertEquals((1L..4L).toSet(), known())
    }

    @Test
    fun `turning off leaves nothing, also in the files`() = check {
        checked()
        assertTrue(repository.turnOff())

        assertEquals(DescribeState.Off, repository.state.first { it == DescribeState.Off })
        assertEquals(emptySet<Long>(), known())
        assertEquals(PackState.Missing, pack.state.value)
        assertEquals("cancel", work.calls.last())
        assertFalse(checkNotNull(settings.settings.value).describeToClear)
        assertNull(repository.find("cat").first())
    }

    @Test
    fun `what could not be removed is tried again at the next start`() = check {
        pack.removes = false
        checked()
        assertFalse(repository.turnOff())
        assertTrue(checkNotNull(settings.settings.value).describeToClear)

        pack.removes = true
        settings.settings.first { it != null }
        DefaultDescribeRepository(
            settings, media, visible, database.photoMeanings(), { true }, pack, work, storage, power, { null }, { null }, {},
            scope, Dispatchers.Default, Dispatchers.IO, { 0 }, turn,
        )
        until { settings.settings.value?.describeToClear == false }
    }

    private companion object {
        const val NAME = "describe-test"
    }
}
