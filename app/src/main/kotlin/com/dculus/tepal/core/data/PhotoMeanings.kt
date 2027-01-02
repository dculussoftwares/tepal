package com.dculus.tepal.core.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Upsert

/**
 * What a model made of a photo, as numbers that can be compared with words. Kept on the phone only, and deleted when
 * search by description is turned off.
 */
@Entity(tableName = "photo_meaning")
class PhotoMeaning(
    @PrimaryKey val id: Long,
    /** The file as it was when read: a changed file is read again. */
    val modifiedAtSeconds: Long,
    /** Which model read it. Numbers of different models cannot be compared. */
    val model: Int,
    /** Null when the photo could not be read, so it is not tried again. */
    val meaning: ByteArray?,
)

@Dao
interface PhotoMeaningDao {
    @Query("SELECT * FROM photo_meaning WHERE model = :model")
    suspend fun all(model: Int): List<PhotoMeaning>

    @Upsert
    suspend fun save(meanings: List<PhotoMeaning>)

    @Query("DELETE FROM photo_meaning WHERE id IN (:ids)")
    suspend fun remove(ids: List<Long>)

    @Query("DELETE FROM photo_meaning")
    suspend fun clear()
}
