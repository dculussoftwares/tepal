package com.dculus.tepal.core.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/** What Tepal itself found inside a photo for which MediaStore has no date taken. */
@Entity(tableName = "photo_date")
data class PhotoDate(
    @PrimaryKey val id: Long,
    /** The file as it was when read: a changed file is read again. */
    val modifiedAtSeconds: Long,
    /** Null when the file holds no usable date, so it is not read again. */
    val takenAtMillis: Long?,
)

@Dao
interface PhotoDateDao {
    @Query("SELECT * FROM photo_date")
    fun dates(): Flow<List<PhotoDate>>

    @Query("SELECT * FROM photo_date")
    suspend fun all(): List<PhotoDate>

    @Upsert
    suspend fun save(dates: List<PhotoDate>)
}
