package com.dculus.tepal.core.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/**
 * What the person decided about an item in Swipe to clean, so a month can be continued later. It is only a note: the
 * file is not touched until the list at the end is confirmed.
 */
@Entity(tableName = "swipe_choice")
data class SwipeChoice(
    @PrimaryKey val id: Long,
    val keep: Boolean,
    /** When it was decided, which is also the order to undo in. */
    val atMillis: Long,
    /** The storage the item is on. While it is away, the note is kept. */
    val volume: String,
)

@Dao
interface SwipeChoiceDao {
    @Query("SELECT * FROM swipe_choice ORDER BY atMillis, id")
    fun choices(): Flow<List<SwipeChoice>>

    @Upsert
    suspend fun save(choices: List<SwipeChoice>)

    @Query("DELETE FROM swipe_choice WHERE id IN (:ids)")
    suspend fun remove(ids: List<Long>)
}
