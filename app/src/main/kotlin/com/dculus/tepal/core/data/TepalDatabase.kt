package com.dculus.tepal.core.data

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(entities = [JournalTransfer::class, JournalEntry::class, EmptyAlbum::class], version = 1)
abstract class TepalDatabase : RoomDatabase() {
    abstract fun journal(): JournalDao

    abstract fun emptyAlbums(): EmptyAlbumDao
}
