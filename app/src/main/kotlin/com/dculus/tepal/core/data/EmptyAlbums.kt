package com.dculus.tepal.core.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/** A new album with nothing in it: MediaStore cannot see an empty folder. */
@Entity(tableName = "empty_album", primaryKeys = ["volume", "relativePath"])
data class EmptyAlbum(
    val volume: String,
    /** With a trailing slash, as MediaStore stores it. */
    val relativePath: String,
    val createdAtMillis: Long,
)

@Dao
interface EmptyAlbumDao {
    @Query("SELECT * FROM empty_album ORDER BY createdAtMillis DESC")
    fun albums(): Flow<List<EmptyAlbum>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun add(album: EmptyAlbum)

    @Query("DELETE FROM empty_album WHERE volume = :volume AND relativePath = :relativePath")
    suspend fun remove(volume: String, relativePath: String)
}
