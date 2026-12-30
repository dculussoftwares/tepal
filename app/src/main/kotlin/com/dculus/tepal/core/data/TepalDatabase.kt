package com.dculus.tepal.core.data

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [
        JournalTransfer::class,
        JournalEntry::class,
        EmptyAlbum::class,
        PhotoDate::class,
        PhotoPrint::class,
        PhotoSpot::class,
    ],
    version = 3,
)
abstract class TepalDatabase : RoomDatabase() {
    abstract fun journal(): JournalDao

    abstract fun emptyAlbums(): EmptyAlbumDao

    abstract fun photoDates(): PhotoDateDao

    abstract fun photoPrints(): PhotoPrintDao

    abstract fun photoSpots(): PhotoSpotDao
}
