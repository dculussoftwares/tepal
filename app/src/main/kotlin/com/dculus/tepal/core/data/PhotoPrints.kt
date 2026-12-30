package com.dculus.tepal.core.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Upsert

/** What a photo looks like, in a few numbers, so look-alikes can be found without opening every photo again. */
@Entity(tableName = "photo_print")
data class PhotoPrint(
    @PrimaryKey val id: Long,
    /** The file as it was when read: a changed file is read again. */
    val modifiedAtSeconds: Long,
    /** Brightness steps from left to right and from top to bottom. Both null when the photo could not be read. */
    val across: Long?,
    val down: Long?,
    /** Average colour as 0xRRGGBB. */
    val colour: Int,
)

@Dao
interface PhotoPrintDao {
    @Query("SELECT * FROM photo_print")
    suspend fun all(): List<PhotoPrint>

    @Upsert
    suspend fun save(prints: List<PhotoPrint>)

    @Query("DELETE FROM photo_print WHERE id IN (:ids)")
    suspend fun remove(ids: List<Long>)
}
