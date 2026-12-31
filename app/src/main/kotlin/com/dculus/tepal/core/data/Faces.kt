package com.dculus.tepal.core.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

// What the models found comes first. It can be read from the photos again.

/** A photo that has been looked at, with or without faces in it. */
@Entity(tableName = "face_photo")
data class FacePhoto(
    @PrimaryKey val id: Long,
    /** The file as it was when read: a changed file is read again. */
    val modifiedAtSeconds: Long,
    /** A new file of the same size may be this one, moved. */
    val sizeBytes: Long,
    /** The storage it is on. While that is away, nothing is known about the photo. */
    val volume: String,
    /** Which models read it. Prints of different models cannot be compared. */
    val model: Int,
)

@Entity(tableName = "face", indices = [Index("photoId"), Index("personId")])
class Face(
    @PrimaryKey(autoGenerate = true) val id: Long,
    val photoId: Long,
    /** Parts of the upright picture, 0 to 1, with some room around the face. */
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
    val score: Float,
    /** Higher makes a better picture of the person. */
    val quality: Float,
    /** Good enough to start a group and to speak for one. */
    val good: Boolean,
    val print: ByteArray,
    /** The models' guess or the person's own correction. Handed on to the new row when the photo is read again. */
    val personId: Long?,
    /** False until the grouping has seen it. */
    val placed: Boolean,
)

/** Two groups that look alike, but not enough to join them unasked. */
@Entity(tableName = "face_link", primaryKeys = ["low", "high"])
data class FaceLink(val low: Long, val high: Long, val likeness: Float)

// What the person said about them. This cannot be read from anywhere again.

@Entity(tableName = "person")
data class FacePerson(
    @PrimaryKey(autoGenerate = true) val id: Long,
    val name: String? = null,
    val hidden: Boolean = false,
    /** The photo chosen to show them. */
    val mainPhotoId: Long? = null,
)

/** This photo does not show this person. */
@Entity(tableName = "not_in_photo", primaryKeys = ["personId", "photoId"])
data class NotInPhoto(val personId: Long, val photoId: Long)

/** These two are not the same person. [low] is the smaller id. */
@Entity(tableName = "not_same", primaryKeys = ["low", "high"])
data class NotSame(val low: Long, val high: Long)

/** A [Face] without its print, for screens. */
data class FaceSpot(
    val photoId: Long,
    val personId: Long,
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
    val quality: Float,
    val good: Boolean,
)

/** Whose a face is, or null while nobody is sure. */
data class FaceOwner(val id: Long, val personId: Long?)

/** What tells whether a photo has to be looked at. */
data class FaceVersion(val id: Long, val modifiedAtSeconds: Long, val model: Int)

@Dao
interface FaceDao {
    @Query("SELECT id, modifiedAtSeconds, model FROM face_photo")
    fun versions(): Flow<List<FaceVersion>>

    @Query("SELECT * FROM face_photo")
    suspend fun photos(): List<FacePhoto>

    @Query("SELECT * FROM face_photo WHERE id IN (:ids)")
    suspend fun photos(ids: List<Long>): List<FacePhoto>

    @Upsert
    suspend fun savePhotos(photos: List<FacePhoto>)

    @Query("SELECT photoId, personId, `left`, top, `right`, bottom, quality, good FROM face WHERE personId IS NOT NULL")
    fun spots(): Flow<List<FaceSpot>>

    /** A part at a time: Android hands over at most 2 MB of rows at once without copying. */
    @Query("SELECT * FROM face WHERE id > :after ORDER BY id LIMIT :count")
    suspend fun faces(after: Long, count: Int): List<Face>

    @Query("SELECT * FROM face WHERE photoId IN (:photos)")
    suspend fun facesIn(photos: List<Long>): List<Face>

    @Query("SELECT * FROM face WHERE placed = 0")
    suspend fun unplaced(): List<Face>

    @Query("SELECT id FROM face WHERE personId = :person")
    suspend fun faceIds(person: Long): List<Long>

    @Query("SELECT id, personId FROM face WHERE id IN (:ids)")
    suspend fun owners(ids: List<Long>): List<FaceOwner>

    @Query("SELECT DISTINCT photoId FROM face WHERE personId = :person")
    suspend fun photosOf(person: Long): List<Long>

    @Insert
    suspend fun addFace(face: Face): Long

    @Update
    suspend fun changeFaces(faces: List<Face>)

    @Query("DELETE FROM face WHERE id IN (:ids)")
    suspend fun removeFaces(ids: List<Long>)

    @Query("UPDATE face SET personId = :person, placed = :placed WHERE id IN (:ids)")
    suspend fun give(ids: List<Long>, person: Long?, placed: Boolean)

    @Query("UPDATE face SET placed = 1 WHERE placed = 0")
    suspend fun allPlaced()

    @Query("UPDATE face SET personId = :into WHERE personId = :from")
    suspend fun giveAll(from: Long, into: Long)

    @Query("SELECT * FROM person")
    fun peopleNow(): Flow<List<FacePerson>>

    @Query("SELECT * FROM person")
    suspend fun people(): List<FacePerson>

    @Query("SELECT * FROM person WHERE id = :id")
    suspend fun person(id: Long): FacePerson?

    @Upsert
    suspend fun savePerson(person: FacePerson)

    @Query("DELETE FROM person WHERE id = :id")
    suspend fun removePerson(id: Long)

    /** The highest person id ever given, so that none is used twice. */
    @Query("SELECT COALESCE(MAX(seq), 0) FROM sqlite_sequence WHERE name = 'person'")
    suspend fun lastPersonId(): Long

    @Query("DELETE FROM person WHERE NOT EXISTS (SELECT 1 FROM face WHERE face.personId = person.id)")
    suspend fun removeEmptyPeople()

    @Query("SELECT * FROM not_in_photo")
    suspend fun notInPhoto(): List<NotInPhoto>

    @Query("SELECT * FROM not_in_photo WHERE personId = :person")
    suspend fun notInPhoto(person: Long): List<NotInPhoto>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun addNotInPhoto(rows: List<NotInPhoto>)

    @Delete
    suspend fun removeNotInPhoto(rows: List<NotInPhoto>)

    @Query("SELECT * FROM not_same")
    fun notSameNow(): Flow<List<NotSame>>

    @Query("SELECT * FROM not_same")
    suspend fun notSame(): List<NotSame>

    @Query("SELECT * FROM not_same WHERE low = :person OR high = :person")
    suspend fun notSame(person: Long): List<NotSame>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun addNotSame(rows: List<NotSame>)

    @Delete
    suspend fun removeNotSame(rows: List<NotSame>)

    @Query("SELECT * FROM face_link")
    fun linksNow(): Flow<List<FaceLink>>

    @Query("SELECT * FROM face_link")
    suspend fun links(): List<FaceLink>

    @Query("DELETE FROM face_link WHERE low = :low AND high = :high")
    suspend fun removeLink(low: Long, high: Long)

    @Query("SELECT * FROM face_link WHERE low = :person OR high = :person")
    suspend fun links(person: Long): List<FaceLink>

    @Upsert
    suspend fun saveLinks(links: List<FaceLink>)

    @Query("DELETE FROM face_link WHERE low = :person OR high = :person")
    suspend fun removeLinks(person: Long)

    @Query("DELETE FROM face WHERE photoId IN (:photos)")
    suspend fun removeFacesIn(photos: List<Long>)

    @Query("DELETE FROM face_photo WHERE id IN (:photos)")
    suspend fun removePhotos(photos: List<Long>)

    @Query("DELETE FROM not_in_photo WHERE photoId IN (:photos)")
    suspend fun forgetPhotos(photos: List<Long>)

    @Query("DELETE FROM not_in_photo WHERE personId NOT IN (SELECT id FROM person)")
    suspend fun tidyNotInPhoto()

    @Query("DELETE FROM not_same WHERE low NOT IN (SELECT id FROM person) OR high NOT IN (SELECT id FROM person)")
    suspend fun tidyNotSame()

    @Query("DELETE FROM face_link WHERE low NOT IN (SELECT id FROM person) OR high NOT IN (SELECT id FROM person)")
    suspend fun tidyLinks()

    @Query("DELETE FROM face")
    suspend fun removeAllFaces()

    @Query("DELETE FROM face_photo")
    suspend fun removeAllPhotos()

    @Query("DELETE FROM person")
    suspend fun removeAllPeople()

    @Query("DELETE FROM sqlite_sequence WHERE name IN ('face', 'person')")
    suspend fun forgetCounts()

    @Transaction
    suspend fun removeAll() {
        removeAllFaces()
        removeAllPhotos()
        removeAllPeople()
        tidyNotInPhoto()
        tidyNotSame()
        tidyLinks()
        forgetCounts()
    }

    /** Rows and prints, roughly. The rest of a row is about 60 bytes. */
    @Query("SELECT COALESCE(SUM(LENGTH(print) + 60), 0) + (SELECT COUNT(*) * 40 FROM face_photo) FROM face")
    suspend fun bytes(): Long
}
