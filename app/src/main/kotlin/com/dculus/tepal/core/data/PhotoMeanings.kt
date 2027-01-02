package com.dculus.tepal.core.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/**
 * What a model made of a photo, as numbers that can be compared with words. Kept on the phone only, and deleted when
 * search by description is turned off.
 */
@Entity(tableName = "photo_meaning")
class PhotoMeaning(
    @PrimaryKey val id: Long,
    /** The file as it was when read: a changed file is read again. */
    val modifiedAtSeconds: Long,
    /** The storage it is on. Without that storage, a photo that cannot be found is not gone. */
    val volume: String,
    /** Which model read it. Numbers of different models cannot be compared. */
    val model: Int,
    /** Null when the photo could not be read, so it is not tried again. */
    val meaning: ByteArray?,
)

/** A row without its many numbers. */
class MeaningVersion(
    val id: Long,
    val modifiedAtSeconds: Long,
    val volume: String,
    val model: Int,
    /** False for a photo that could not be read. */
    val known: Boolean,
)

@Dao
interface PhotoMeaningDao {
    @Query("SELECT id, modifiedAtSeconds, volume, model, meaning IS NOT NULL AS known FROM photo_meaning")
    fun versions(): Flow<List<MeaningVersion>>

    @Query("SELECT * FROM photo_meaning WHERE id IN (:ids) AND model = :model")
    suspend fun some(ids: List<Long>, model: Int): List<PhotoMeaning>

    @Query("SELECT IFNULL(SUM(LENGTH(meaning)), 0) FROM photo_meaning")
    suspend fun bytes(): Long

    @Upsert
    suspend fun save(meanings: List<PhotoMeaning>)

    @Query("DELETE FROM photo_meaning WHERE id IN (:ids)")
    suspend fun remove(ids: List<Long>)

    @Query("DELETE FROM photo_meaning")
    suspend fun clear()
}
