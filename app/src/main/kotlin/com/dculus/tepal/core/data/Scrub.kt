package com.dculus.tepal.core.data

import kotlinx.coroutines.delay

/**
 * Removes what SQLite still has of deleted rows in its files. Call it off the main thread. False if something is left.
 */
internal suspend fun TepalDatabase.scrub(): Boolean {
    val db = openHelper.writableDatabase
    // Gives the space back too. It needs some to do so, and the rows are overwritten without it.
    try {
        db.execSQL("VACUUM")
    } catch (_: Exception) {
        // Then the file keeps its size, with nothing in it.
    }
    // The log beside the database still holds the rows until it is emptied. Not possible while someone reads.
    return (1..TRIES).any { attempt ->
        if (attempt > 1) delay(BETWEEN_TRIES)
        db.query("PRAGMA wal_checkpoint(TRUNCATE)").use { !it.moveToFirst() || it.getInt(0) == 0 }
    }
}

private const val TRIES = 10
private const val BETWEEN_TRIES = 100L
