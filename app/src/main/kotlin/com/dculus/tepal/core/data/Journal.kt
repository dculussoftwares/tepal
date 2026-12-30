package com.dculus.tepal.core.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update

enum class TransferKind { COPY, MOVE, SAVE }

/** Written before the step it names, so whatever the app was doing when it died can be told from the journal. */
enum class EntryState {
    /** Nothing done yet. */
    PLANNED,

    /** A pending file may exist, but its address is not recorded. */
    INSERTING,

    /** The pending file at [JournalEntry.destinationUri] is being written and checked. */
    COPYING,

    /** The bytes were verified; the file may or may not be published. */
    PUBLISHING,

    /** The copy is published. A move keeps this entry until the originals were dealt with. */
    DONE,

    /** Failed, and the unfinished file could not be removed yet. */
    CLEANUP,

    /** Failed, with nothing left on disk. */
    FAILED,
}

@Entity(tableName = "transfer")
data class JournalTransfer(
    @PrimaryKey val id: Long,
    val kind: TransferKind,
)

@Entity(
    tableName = "transfer_entry",
    foreignKeys = [
        ForeignKey(
            entity = JournalTransfer::class,
            parentColumns = ["id"],
            childColumns = ["transferId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("transferId")],
)
data class JournalEntry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val transferId: Long,
    val sourceUri: String,
    /** Where the new file goes. */
    val volume: String,
    val relativePath: String,
    val name: String,
    val state: EntryState = EntryState.PLANNED,
    val destinationUri: String? = null,
    val sourceSize: Long = 0,
    val sourceModified: Long = 0,
    val copySize: Long = 0,
    val copyModified: Long = 0,
    val sha256: String? = null,
    val sourceFavourite: Boolean = false,
    val favouriteLost: Boolean = false,
)

@Dao
interface JournalDao {
    @Insert
    suspend fun insertTransfer(transfer: JournalTransfer)

    @Insert
    suspend fun insertEntry(entry: JournalEntry): Long

    /** Records a whole transfer at once, and returns its entries with their ids. */
    @Transaction
    suspend fun plan(transfer: JournalTransfer, entries: List<JournalEntry>): List<JournalEntry> {
        insertTransfer(transfer)
        return entries.map { it.copy(id = insertEntry(it)) }
    }

    @Update
    suspend fun update(entry: JournalEntry)

    @Query("SELECT * FROM transfer ORDER BY id")
    suspend fun transfers(): List<JournalTransfer>

    @Query("SELECT * FROM transfer_entry WHERE transferId = :transferId ORDER BY id")
    suspend fun entries(transferId: Long): List<JournalEntry>

    @Query("DELETE FROM transfer_entry WHERE id = :id")
    suspend fun deleteEntry(id: Long)

    @Query("DELETE FROM transfer_entry WHERE transferId = :transferId AND state IN (:states)")
    suspend fun deleteEntries(transferId: Long, states: List<EntryState>)

    @Query("DELETE FROM transfer WHERE id = :id")
    suspend fun deleteTransfer(id: Long)
}
