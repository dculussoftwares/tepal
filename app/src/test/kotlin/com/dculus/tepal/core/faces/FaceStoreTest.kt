package com.dculus.tepal.core.faces

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.dculus.tepal.core.data.Face
import com.dculus.tepal.core.data.FaceLink
import com.dculus.tepal.core.data.FacePerson
import com.dculus.tepal.core.data.FacePhoto
import com.dculus.tepal.core.data.NotInPhoto
import com.dculus.tepal.core.data.NotSame
import com.dculus.tepal.core.data.OverwriteDeleted
import com.dculus.tepal.core.data.TepalDatabase
import com.dculus.tepal.core.media.item
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class FaceStoreTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val database = Room.databaseBuilder(context, TepalDatabase::class.java, NAME).addCallback(OverwriteDeleted).build()
    private val dao = database.faces()
    private val store = FaceStore(database, io = Dispatchers.IO)
    private val people = Lookalikes()
    private val anna = people.someone()
    private val ben = people.someone()

    @After
    fun close() {
        database.close()
        context.deleteDatabase(NAME)
    }

    private fun photo(id: Long, vararg who: FloatArray, modified: Long = id) = ReadPhoto(
        item(id).copy(modifiedAtSeconds = modified),
        who.mapIndexed { at, one -> readFace(people.picture(one), left = 0.1f + 0.3f * at) },
    )

    /** Everything that is stored about people, without the prints. */
    private suspend fun all(): List<Any> = listOf(
        rows().map { listOf(it.id, it.photoId, it.personId, it.placed) },
        dao.people().sortedBy { it.id },
        dao.notInPhoto().toSet(),
        dao.notSame().toSet(),
        dao.linksNow().first().toSet(),
    )

    private suspend fun rows(): List<Face> = dao.faces(0, 10_000)

    private suspend fun photosOf(person: Long) = rows().filter { it.personId == person }.map { it.photoId }.toSet()

    private suspend fun personIn(photo: Long) = rows().single { it.photoId == photo }.personId

    /** Anna in photos 1 to 6 and Ben in 11 to 15. */
    private suspend fun twoPeople(): Pair<Long, Long> {
        store.save((1L..6L).map { photo(it, anna) } + (11L..15L).map { photo(it, ben) })
        return checkNotNull(personIn(1)) to checkNotNull(personIn(11))
    }

    @Test
    fun `new photos are grouped, and later ones join`() = runBlocking {
        val (a, b) = twoPeople()
        assertEquals((1L..6L).toSet(), photosOf(a))
        assertEquals((11L..15L).toSet(), photosOf(b))

        store.save(listOf(photo(7, anna, ben), photo(8)))

        assertEquals((1L..7L).toSet(), photosOf(a))
        assertEquals((11L..15L).toSet() + 7L, photosOf(b))
        assertEquals(13, dao.versions().first().size)
    }

    @Test
    fun `a photo that is read again keeps its people, also when the models are new`() = runBlocking {
        val (a, b) = twoPeople()
        store.rename(a, "Anna")
        // Ben's group is Anna's by her own word. No model would say so.
        assertNotNull(store.join(b, a))
        val stranger = Lookalikes(99)

        val next = FaceStore(database, io = Dispatchers.IO, model = FaceStore.MODEL + 1)
        val prints = stranger.someone()
        next.save((1L..6L).map { ReadPhoto(item(it).copy(modifiedAtSeconds = it), listOf(readFace(stranger.picture(prints)))) })
        next.save((11L..15L).map { ReadPhoto(item(it).copy(modifiedAtSeconds = it), listOf(readFace(stranger.picture(ben)))) })

        assertEquals((1L..6L).toSet() + (11L..15L), photosOf(a))
        assertEquals(listOf("Anna"), dao.people().map { it.name })
        assertEquals(11, rows().size)
    }

    @Test
    fun `in a changed photo a face is known by its looks, wherever it is now`() = runBlocking {
        val (a, b) = twoPeople()
        store.join(b, a)
        val print = Print(rows().single { it.photoId == 11L }.print)

        store.save(listOf(ReadPhoto(item(11).copy(modifiedAtSeconds = 999), listOf(readFace(print, left = 0.7f)))))

        assertEquals(a, personIn(11))
        assertEquals(999L, dao.photos(listOf(11)).single().modifiedAtSeconds)
    }

    @Test
    fun `a photo that now shows somebody else loses the old person`() = runBlocking {
        val (a, b) = twoPeople()

        store.save(listOf(photo(1, ben, modified = 999)))

        assertEquals((2L..6L).toSet(), photosOf(a))
        assertEquals((11L..15L).toSet() + 1L, photosOf(b))
    }

    @Test
    fun `joining moves everything, and undo brings back exactly what was`() = runBlocking {
        val (a, b) = twoPeople()
        val cleo = people.someone()
        store.save((21L..24L).map { photo(it, cleo) })
        val c = checkNotNull(personIn(21))
        store.rename(b, " Ben ")
        store.setMainPhoto(b, 12)
        store.notSame(b, c)
        store.notSame(a, b)
        dao.addNotInPhoto(listOf(NotInPhoto(b, 21), NotInPhoto(b, 1), NotInPhoto(a, 11), NotInPhoto(a, 22)))
        dao.saveLinks(listOf(FaceLink(a, c, 0.41f), FaceLink(b, c, 0.45f)))
        val before = all()

        val undo = checkNotNull(store.join(from = b, into = a))

        assertEquals((1L..6L).toSet() + (11L..15L), photosOf(a))
        assertEquals(FacePerson(a, "Ben", mainPhotoId = 12), dao.person(a))
        assertNull(dao.person(b))
        // What was said about photos the other one is in has been taken back by joining them.
        assertEquals(setOf(NotInPhoto(a, 21), NotInPhoto(a, 22)), dao.notInPhoto().toSet())
        assertEquals(listOf(NotSame(minOf(a, c), maxOf(a, c))), dao.notSame())
        assertEquals(listOf(FaceLink(a, c, 0.45f)), dao.linksNow().first())

        assertTrue(store.undo(undo))
        assertEquals(before, all())
    }

    @Test
    fun `the name of the one joined into stays`() = runBlocking {
        val (a, b) = twoPeople()
        store.rename(a, "Anna")
        store.rename(b, "Ben")

        val undo = checkNotNull(store.join(from = b, into = a))
        assertEquals("Anna", dao.person(a)?.name)
        // A name given after joining is newer than what undo brings back.
        store.rename(a, "Anni")
        store.save(listOf(photo(7, anna)))
        store.undo(undo)

        assertEquals("Anni", dao.person(a)?.name)
        assertEquals("Ben", dao.person(b)?.name)
        assertEquals((1L..7L).toSet(), photosOf(a))
    }

    @Test
    fun `a photo taken out stays out, and undo puts it back exactly`() = runBlocking {
        val (a, _) = twoPeople()
        store.rename(a, "Anna")
        store.setMainPhoto(a, 2)
        val before = all()

        val undo = checkNotNull(store.takeOut(a, setOf(2, 3)))
        store.placeWaiting()

        assertEquals(setOf(1L, 4L, 5L, 6L), photosOf(a))
        assertNull(dao.person(a)?.mainPhotoId)

        // Read again after a change, and even as a copy, they are not hers.
        val print = Print(rows().single { it.photoId == 2L }.print)
        store.save(listOf(ReadPhoto(item(2).copy(modifiedAtSeconds = 999), listOf(readFace(print)))))
        store.save(listOf(ReadPhoto(item(99), listOf(readFace(print)))))
        assertEquals(setOf(1L, 4L, 5L, 6L), photosOf(a))

        dao.removePhotos(listOf(99))
        dao.removeFacesIn(listOf(99))
        dao.forgetPhotos(listOf(99))
        assertTrue(store.undo(undo))
        assertEquals(before, all())
    }

    @Test
    fun `undo empties the group that the taken out faces had made`() = runBlocking {
        val (a, _) = twoPeople()
        val undo = checkNotNull(store.takeOut(a, (1L..6L).toSet()))
        store.placeWaiting()
        val other = checkNotNull(personIn(1))
        assertTrue(other != a)

        store.undo(undo)

        assertEquals((1L..6L).toSet(), photosOf(a))
        assertNull(dao.person(other))
    }

    /**
     * Two groups of one person, 1 to 7 and 11 to 14, that are offered as a pair. Photos 6 and 7 look like the second one,
     * and photo 21 does too but waits.
     */
    private suspend fun aPair(): Pair<Long, Long> {
        val older = people.like(anna, 0.6f)
        suspend fun add(photo: Long, who: FloatArray, person: Long?) {
            dao.savePhotos(listOf(FacePhoto(photo, photo, 1, "external_primary", FaceStore.MODEL)))
            dao.addFace(Face(0, photo, 0.1f, 0.1f, 0.3f, 0.3f, 0.9f, 20f, true, people.picture(who).bytes, person, placed = true))
        }
        dao.savePerson(FacePerson(1, mainPhotoId = 6))
        dao.savePerson(FacePerson(2))
        for (photo in 1L..5L) add(photo, anna, 1)
        for (photo in 6L..7L) add(photo, older, 1)
        for (photo in 11L..14L) add(photo, older, 2)
        add(21, older, null)
        dao.saveLinks(listOf(FaceLink(1, 2, 0.5f)))
        return 1L to 2L
    }

    @Test
    fun `undo also takes back what became of the faces since they were taken out`() = runBlocking {
        val (a, b) = aPair()
        val before = all()

        val undo = checkNotNull(store.takeOut(a, setOf(6, 7)))
        store.placeWaiting()

        // They went to the other group, and the photo that waited went along. Now the two cannot be one person.
        assertEquals((11L..14L).toSet() + setOf(6L, 7L, 21L), photosOf(b))
        assertEquals(emptyList<FaceLink>(), dao.linksNow().first())

        assertTrue(store.undo(undo))
        assertEquals(before, all())
    }

    @Test
    fun `undo leaves photos alone that came in the meantime`() = runBlocking {
        val (a, b) = aPair()
        val undo = checkNotNull(store.takeOut(a, setOf(6, 7)))
        // Reading goes on before the faces have a new place.
        store.save(listOf(photo(8, anna), photo(31, ben), photo(32, ben), photo(33, ben)))
        val c = checkNotNull(personIn(31))
        store.rename(b, "Older")

        assertTrue(store.undo(undo))

        assertEquals((1L..8L).toSet(), photosOf(a))
        assertEquals((11L..14L).toSet(), photosOf(b))
        assertEquals((31L..33L).toSet(), photosOf(c))
        assertEquals("Older", dao.person(b)?.name)
        assertEquals(emptyList<NotInPhoto>(), dao.notInPhoto())
        assertEquals(setOf(PersonPair.of(a, b)), dao.links().map { PersonPair.of(it.low, it.high) }.toSet())
    }

    @Test
    fun `undo of joining is exact too when faces were placed in between`() = runBlocking {
        val (a, b) = aPair()
        val before = all()

        val undo = checkNotNull(store.join(from = b, into = a))
        store.placeWaiting()
        assertEquals(emptyList<FaceLink>(), dao.linksNow().first())

        assertTrue(store.undo(undo))
        assertEquals(before, all())
    }

    @Test
    fun `undo parts two groups again that the taken out faces had joined`() = runBlocking {
        val (a, b) = twoPeople()
        dao.savePerson(FacePerson(90))
        val cleo = people.someone()
        store.save((21L..26L).map { photo(it, cleo) })
        val c = checkNotNull(personIn(21))
        // Two of her photos in a group of their own, and two more with Anna by mistake.
        for (photo in 21L..22L) dao.give(listOf(rows().single { it.photoId == photo }.id), 90, placed = true)
        for (photo in 23L..24L) dao.give(listOf(rows().single { it.photoId == photo }.id), a, placed = true)
        store.setMainPhoto(90, 21)
        store.notSame(90, b)
        dao.saveLinks(listOf(FaceLink(minOf(a, 90), maxOf(a, 90), 0.45f)))
        val before = all()

        val undo = checkNotNull(store.takeOut(a, setOf(23, 24)))
        store.placeWaiting()
        assertEquals(1, listOf(90L, c).count { dao.person(it) != null })

        assertTrue(store.undo(undo))
        assertEquals(before, all())
    }

    @Test
    fun `changes to people who are not there are refused`() = runBlocking {
        val (a, _) = twoPeople()

        assertNull(store.join(a, a))
        assertNull(store.join(a, 999))
        assertNull(store.takeOut(999, setOf(1)))
        assertFalse(store.notSame(a, 999))
        assertFalse(store.rename(999, "Nobody"))
        assertFalse(store.setHidden(999, true))
        assertFalse(store.setMainPhoto(a, 11))
        assertFalse(store.undo(object : FaceUndo {}))
    }

    @Test
    fun `a blank name takes the name away`() = runBlocking {
        val (a, _) = twoPeople()
        store.rename(a, "Anna")
        store.rename(a, "  ")

        assertNull(dao.person(a)?.name)
    }

    @Test
    fun `an id is never used again`() = runBlocking {
        val (_, b) = twoPeople()
        store.forget((1L..15L).toList())
        assertEquals(emptyList<FacePerson>(), dao.people())

        store.save((1L..3L).map { photo(it, anna) })

        assertTrue(checkNotNull(personIn(1)) > b)
    }

    @Test
    fun `forgetting a photo forgets all of it, and people who were only there`() = runBlocking {
        val (a, b) = twoPeople()
        store.rename(b, "Ben")
        store.notSame(a, b)
        dao.addNotInPhoto(listOf(NotInPhoto(a, 11)))

        store.forget((11L..15L).toList())

        assertEquals(listOf(a), dao.people().map { it.id })
        assertEquals((1L..6L).toSet(), rows().map { it.photoId }.toSet())
        assertEquals(6, dao.photos().size)
        assertEquals(emptyList<NotInPhoto>(), dao.notInPhoto())
        assertEquals(emptyList<NotSame>(), dao.notSame())
    }

    @Test
    fun `after wiping, neither the database file nor its log holds a name or a print`() = runBlocking {
        val (a, _) = twoPeople()
        store.rename(a, SECRET)
        val print = rows().first().print
        val files = listOf("", "-wal", "-shm", "-journal").map { File(context.getDatabasePath(NAME).path + it) }
        fun found(what: ByteArray) = files.filter { it.exists() }.any { it.readBytes().holds(what) }
        assertTrue(found(SECRET.toByteArray()))
        assertTrue(found(print))
        assertTrue(store.bytes() > 11 * PRINT_SIZE)

        assertTrue(store.wipe())

        assertFalse(found(SECRET.toByteArray()))
        assertFalse(found(print))
        assertEquals(0L, store.bytes())
        assertEquals(listOf(emptyList<Any>(), emptyList<Any>(), emptySet<Any>(), emptySet<Any>(), emptySet<Any>()), all())
    }

    private fun ByteArray.holds(part: ByteArray): Boolean =
        (0..size - part.size).any { start -> this[start] == part[0] && part.indices.all { this[start + it] == part[it] } }

    private companion object {
        const val NAME = "faces.db"
        const val SECRET = "Annapurna-Devi"
    }
}
