package com.dculus.tepal.core.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/** Where a photo says it was taken. Stays on the phone; place names are looked up from it, not stored. */
@Entity(tableName = "photo_spot")
data class PhotoSpot(
    @PrimaryKey val id: Long,
    /** The file as it was when read: a changed file is read again. */
    val modifiedAtSeconds: Long,
    /** Both null when the file holds no location, so it is not read again. */
    val latitude: Double?,
    val longitude: Double?,
)

@Dao
interface PhotoSpotDao {
    @Query("SELECT * FROM photo_spot")
    fun spots(): Flow<List<PhotoSpot>>

    @Query("SELECT * FROM photo_spot")
    suspend fun all(): List<PhotoSpot>

    @Upsert
    suspend fun save(spots: List<PhotoSpot>)

    @Query("DELETE FROM photo_spot WHERE id IN (:ids)")
    suspend fun remove(ids: List<Long>)
}
