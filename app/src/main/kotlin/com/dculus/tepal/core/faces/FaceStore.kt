package com.dculus.tepal.core.faces

import androidx.room.withTransaction
import com.dculus.tepal.core.data.Face
import com.dculus.tepal.core.data.FaceDao
import com.dculus.tepal.core.data.FaceLink
import com.dculus.tepal.core.data.FacePerson
import com.dculus.tepal.core.data.FacePhoto
import com.dculus.tepal.core.data.NotInPhoto
import com.dculus.tepal.core.data.NotSame
import com.dculus.tepal.core.data.TepalDatabase
import com.dculus.tepal.core.media.MediaItem
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** What was read from one photo. */
internal class ReadPhoto(val item: MediaItem, val faces: List<ReadFace>)

/**
 * All writing about faces. One change at a time, each in one transaction, so that whatever goes wrong leaves things as
 * they were before it.
 */
internal class FaceStore(
    private val database: TepalDatabase,
    private val dao: FaceDao = database.faces(),
    private val io: CoroutineDispatcher,
    private val model: Int = MODEL,
) {
    private val lock = Mutex()

    /** Kept between two batches of a run. Thrown away when anything else changes a group. */
    private var grouping: Grouping? = null
    private var lastPerson = 0L

    /** The last faces that were taken out. Where they go next is a part of that change, and undone with it. */
    private var lastOut: Change? = null

    /** Keeps what was read from [photos] and finds a group for every new face. */
    suspend fun save(photos: List<ReadPhoto>) = write {
        // By themselves, so that undoing the change they come from leaves the new photos alone.
        placeAll()
        for (photo in photos) replace(photo)
        placeAll()
    }

    /** Finds a group for faces that lost theirs. */
    suspend fun placeWaiting() = write { placeAll() }

    /** Frees the memory a run needs. */
    suspend fun rest() = lock.withLock { grouping = null }

    /** Puts the faces of a photo that was read again in the place of the old ones, with what is known about them. */
    private suspend fun replace(photo: ReadPhoto) {
        val item = photo.item
        val before = dao.photos(listOf(item.id)).firstOrNull()
        val old = if (before == null) emptyList() else dao.facesIn(listOf(item.id))
        val heirs = heirs(old, photo.faces, samePicture = before?.modifiedAtSeconds == item.modifiedAtSeconds, samePrints = before?.model == model)
        if (old.isNotEmpty()) grouping = null
        dao.savePhotos(listOf(FacePhoto(item.id, item.modifiedAtSeconds, item.sizeBytes, item.album.volume, model)))
        dao.removeFaces(old.map { it.id } - heirs.values.mapTo(HashSet()) { it.id })
        val kept = ArrayList<Face>()
        for (face in photo.faces) {
            val row = heirs[face].let { old -> face.row(item.id, old?.id ?: 0, old?.personId, placed = old?.personId != null) }
            if (row.id == 0L) dao.addFace(row) else kept += row
        }
        dao.changeFaces(kept)
    }

    /**
     * Which new face is which old one. In an unchanged picture a face is where it was; in a changed one it may be
     * anywhere, but looks the same.
     */
    private fun heirs(old: List<Face>, new: List<ReadFace>, samePicture: Boolean, samePrints: Boolean): Map<ReadFace, Face> {
        val pairs = ArrayList<Triple<ReadFace, Face, Float>>()
        for (face in new) for (row in old) {
            val near = face.edges.overlap(Edges(row.left, row.top, row.right, row.bottom))
            val alike = if (samePrints) face.print likeness Print(row.print) else 0f
            val fits = if (samePicture) near >= SAME_PLACE else alike >= SAME_LOOK || (!samePrints && near >= SAME_PLACE)
            if (fits) pairs += Triple(face, row, near + alike)
        }
        val found = HashMap<ReadFace, Face>()
        val taken = HashSet<Long>()
        for ((face, row, _) in pairs.sortedByDescending { it.third }) {
            if (face !in found && row.id !in taken) {
                found[face] = row
                taken += row.id
            }
        }
        return found
    }

    private fun ReadFace.row(photo: Long, id: Long, person: Long?, placed: Boolean) =
        Face(id, photo, edges.left, edges.top, edges.right, edges.bottom, score, quality, good, print.bytes, person, placed)

    private suspend fun placeAll() {
        val waiting = dao.unplaced().filter { it.personId == null }
        if (waiting.isEmpty()) return
        val out = lastOut?.takeIf { change -> waiting.any { it.id in change.faces } }
        val before = if (out == null) null else said()
        val grouping = grouping ?: load().also { grouping = it }
        val placed = grouping.place(waiting.map { it.forGrouping() })
        val moved = HashMap<Long, Long?>()
        if (out != null) for (face in placed.faces.keys) moved[face] = null
        for (id in placed.created) dao.savePerson(FacePerson(id))
        placed.faces.entries.groupBy({ it.value }, { it.key }).forEach { (person, faces) ->
            for (part in faces.chunked(AT_ONCE)) dao.give(part, person, placed = true)
        }
        val went = placed.joined.toMap()
        for (from in went.keys) {
            // Several groups may have become one step by step, some of them never saved: only the last one counts.
            val into = generateSequence(from) { went[it] }.last()
            val row = dao.person(from) ?: continue
            if (out != null) for (face in dao.faceIds(from)) moved[face] = from
            merge(row, checkNotNull(dao.person(into)))
        }
        dao.addNotInPhoto(placed.barred.map { NotInPhoto(it.person, it.photo) })
        placed.touched.forEach { dao.removeLinks(it) }
        dao.saveLinks(placed.links.map { (pair, likeness) -> FaceLink(pair.low, pair.high, likeness) })
        dao.allPlaced()
        if (out != null && before != null) out.placed += Change(before, said(), moved, owners(moved.keys))
    }

    private suspend fun load(): Grouping {
        val faces = ArrayList<GroupFace>()
        // Prints of older models mean nothing to this one.
        val current = dao.photos().filter { it.model == model }.mapTo(HashSet()) { it.id }
        var after = 0L
        while (true) {
            val part = dao.faces(after, AT_ONCE)
            for (row in part) if (row.placed && row.photoId in current) faces += row.forGrouping()
            after = part.lastOrNull()?.id ?: break
        }
        lastPerson = maxOf(lastPerson, dao.lastPersonId())
        return Grouping(
            people = dao.people().map { GroupPerson(it.id, it.name != null, it.hidden) },
            faces = faces,
            barred = dao.notInPhoto().mapTo(HashSet()) { Barred(it.personId, it.photoId) },
            different = dao.notSame().mapTo(HashSet()) { PersonPair.of(it.low, it.high) },
            newId = { ++lastPerson },
        )
    }

    private fun Face.forGrouping() = GroupFace(id, photoId, Print(print), good, personId)

    /** [from] becomes part of [into], with everything the person said about either. */
    private suspend fun merge(from: FacePerson, into: FacePerson) {
        val fromPhotos = dao.photosOf(from.id).toSet()
        val intoPhotos = dao.photosOf(into.id).toSet()
        // "Not in this photo" gives way where the other one, now the same person, is in it.
        dao.removeNotInPhoto(dao.notInPhoto(into.id).filter { it.photoId in fromPhotos })
        val moved = dao.notInPhoto(from.id)
        dao.removeNotInPhoto(moved)
        dao.addNotInPhoto(moved.filter { it.photoId !in intoPhotos }.map { it.copy(personId = into.id) })

        val pairs = dao.notSame(from.id)
        dao.removeNotSame(pairs)
        dao.addNotSame(pairs.map { if (it.low == from.id) it.high else it.low }.filter { it != into.id }.map { notSameRow(it, into.id) })

        val links = dao.links(from.id)
        dao.removeLinks(from.id)
        val known = dao.links(into.id).associateBy { PersonPair.of(it.low, it.high) }
        dao.saveLinks(
            links.map { (if (it.low == from.id) it.high else it.low) to it.likeness }.filter { it.first != into.id }.map { (other, likeness) ->
                val pair = PersonPair.of(other, into.id)
                FaceLink(pair.low, pair.high, maxOf(likeness, known[pair]?.likeness ?: 0f))
            },
        )
        dao.giveAll(from.id, into.id)
        dao.savePerson(into.copy(name = into.name ?: from.name, mainPhotoId = into.mainPhotoId ?: from.mainPhotoId))
        dao.removePerson(from.id)
    }

    private fun notSameRow(a: Long, b: Long) = PersonPair.of(a, b).let { NotSame(it.low, it.high) }

    /** Everything that is known about people, except which faces are theirs. */
    private class Said(
        val people: Map<Long, FacePerson>,
        val notIn: Set<NotInPhoto>,
        val notSame: Set<NotSame>,
        val links: Map<PersonPair, FaceLink>,
    )

    private suspend fun said() = Said(
        dao.people().associateBy { it.id },
        dao.notInPhoto().toSet(),
        dao.notSame().toSet(),
        dao.links().associateBy { PersonPair.of(it.low, it.high) },
    )

    private suspend fun owners(faces: Collection<Long>): Map<Long, Long?> =
        faces.chunked(AT_ONCE).flatMap { dao.owners(it) }.associate { it.id to it.personId }

    /** One change, as what was there before and after it. What happened since then stays when it is undone. */
    private class Change(
        val before: Said,
        val after: Said,
        /** Whose the faces were that it moved. */
        val faces: Map<Long, Long?>,
        /** Whose they became. Null when they go back wherever they are by now. */
        val became: Map<Long, Long?>? = null,
    ) : FaceUndo {
        /** What finding a new place for these faces changed. */
        val placed = ArrayList<Change>()
    }

    suspend fun join(from: Long, into: Long): FaceUndo? = edit {
        if (from == into) return@edit null
        val first = dao.person(from) ?: return@edit null
        val second = dao.person(into) ?: return@edit null
        val before = said()
        val faces = dao.faceIds(from).associateWith { from }
        merge(first, second)
        Change(before, said(), faces)
    }

    suspend fun takeOut(person: Long, photos: Set<Long>): FaceUndo? = edit {
        if (dao.person(person) == null) return@edit null
        // Those of an earlier change belong to that one.
        placeAll()
        val row = dao.person(person) ?: return@edit null
        val before = said()
        val faces = photos.chunked(AT_ONCE).flatMap { dao.facesIn(it) }.filter { it.personId == person }.map { it.id }
        dao.addNotInPhoto(photos.map { NotInPhoto(person, it) })
        for (part in faces.chunked(AT_ONCE)) dao.give(part, null, placed = false)
        if (row.mainPhotoId in photos) dao.savePerson(row.copy(mainPhotoId = null))
        grouping = null
        Change(before, said(), faces.associateWith { person }).also { lastOut = it }
    }

    suspend fun undo(change: FaceUndo): Boolean = edit {
        if (change !is Change) return@edit null
        for (placed in change.placed.asReversed()) revert(placed)
        revert(change)
        dao.tidyNotInPhoto()
        dao.tidyNotSame()
        dao.tidyLinks()
    } != null

    private suspend fun revert(change: Change) {
        val before = change.before
        val after = change.after
        val now = said()
        for ((id, old) in before.people) {
            val made = after.people[id]
            val row = now.people[id]
            when {
                made == null -> if (row == null) dao.savePerson(old)
                // A name given since then stays.
                row != null -> dao.savePerson(
                    row.copy(
                        name = if (row.name == made.name) old.name else row.name,
                        mainPhotoId = if (row.mainPhotoId == made.mainPhotoId) old.mainPhotoId else row.mainPhotoId,
                    ),
                )
            }
        }
        dao.removeNotInPhoto((after.notIn - before.notIn).toList())
        dao.addNotInPhoto((before.notIn - after.notIn).toList())
        dao.removeNotSame((after.notSame - before.notSame).toList())
        dao.addNotSame((before.notSame - after.notSame).toList())

        val owners = owners(change.faces.keys)
        val back = change.faces.filterKeys { it in owners && (change.became == null || owners[it] == change.became[it]) }
        for ((person, faces) in back.entries.groupBy({ it.value }, { it.key })) {
            // Somebody who has lost all their photos since then may be gone.
            if (person != null && dao.person(person) == null) dao.savePerson(before.people[person] ?: FacePerson(person))
            for (part in faces.chunked(AT_ONCE)) dao.give(part, person, placed = true)
        }
        // A group that was only made of these faces.
        for (id in back.keys.mapNotNullTo(HashSet()) { owners[it] }) {
            if (id !in before.people && dao.person(id)?.name == null && dao.faceIds(id).isEmpty()) dao.removePerson(id)
        }

        // Said to be two people since then: no reason to ask again.
        val apart = (dao.notSame() - before.notSame).mapTo(HashSet()) { PersonPair.of(it.low, it.high) }
        for (pair in before.links.keys + after.links.keys) {
            val old = before.links[pair]
            val row = now.links[pair]
            when {
                old == null -> if (row != null && row == after.links[pair]) dao.removeLink(pair.low, pair.high)
                pair !in apart && (row == null || row == after.links[pair]) -> dao.saveLinks(listOf(old))
            }
        }
    }

    suspend fun notSame(first: Long, second: Long): Boolean = edit {
        if (first == second || dao.person(first) == null || dao.person(second) == null) return@edit null
        dao.addNotSame(listOf(notSameRow(first, second)))
    } != null

    suspend fun rename(person: Long, name: String): Boolean = edit {
        val row = dao.person(person) ?: return@edit null
        dao.savePerson(row.copy(name = name.trim().ifEmpty { null }))
    } != null

    suspend fun setHidden(person: Long, hidden: Boolean): Boolean = edit {
        val row = dao.person(person) ?: return@edit null
        dao.savePerson(row.copy(hidden = hidden))
    } != null

    suspend fun setMainPhoto(person: Long, photo: Long): Boolean = edit {
        val row = dao.person(person) ?: return@edit null
        if (dao.facesIn(listOf(photo)).none { it.personId == person }) return@edit null
        dao.savePerson(row.copy(mainPhotoId = photo))
    } != null

    suspend fun photos(): List<FacePhoto> = withContext(io) { dao.photos() }

    /** Forgets photos that are gone for good, and people who were only in those. */
    suspend fun forget(photos: List<Long>) = write {
        grouping = null
        for (part in photos.chunked(AT_ONCE)) {
            dao.removeFacesIn(part)
            dao.removePhotos(part)
            dao.forgetPhotos(part)
        }
        dao.removeEmptyPeople()
        dao.tidyNotInPhoto()
        dao.tidyNotSame()
        dao.tidyLinks()
    }

    suspend fun bytes(): Long = withContext(io) { dao.bytes() }

    /** Deletes every row, and then what SQLite still has of them in its files. False if something is left. */
    suspend fun wipe(): Boolean = lock.withLock {
        withContext(io) {
            grouping = null
            try {
                database.withTransaction { dao.removeAll() }
                val db = database.openHelper.writableDatabase
                // Gives the space back too. It needs some to do so, and the rows are overwritten without it.
                try {
                    db.execSQL("VACUUM")
                } catch (_: Exception) {
                    // Then the file keeps its size, with nothing in it.
                }
                // The log beside the database still holds the rows until it is emptied. Not possible while someone reads.
                (1..TRIES).any { attempt ->
                    if (attempt > 1) delay(BETWEEN_TRIES)
                    db.query("PRAGMA wal_checkpoint(TRUNCATE)").use { !it.moveToFirst() || it.getInt(0) == 0 }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                false
            }
        }
    }

    /** A person's own change. Null when it was refused or could not be saved. */
    private suspend fun <T : Any> edit(change: suspend () -> T?): T? = try {
        write {
            grouping = null
            change()
        }
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        // A full disk or a failing database.
        null
    }

    private suspend fun <T> write(change: suspend () -> T): T = lock.withLock {
        withContext(io) {
            try {
                database.withTransaction { change() }
            } catch (e: Throwable) {
                // It may already hold what was not saved.
                grouping = null
                throw e
            }
        }
    }

    companion object {
        /** Raise this with every new model file: all photos are then read again, and people keep their names. */
        const val MODEL = 1

        /** SQLite takes at most 999 values in one statement on older phones. */
        private const val AT_ONCE = 500

        private const val TRIES = 10
        private const val BETWEEN_TRIES = 100L

        private const val SAME_PLACE = 0.4f
        private const val SAME_LOOK = 0.5f
    }
}
