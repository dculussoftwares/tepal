package com.dculus.tepal.core.data

import android.content.Context
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {
    @Provides
    @Singleton
    fun database(@ApplicationContext context: Context): TepalDatabase =
        Room.databaseBuilder(context, TepalDatabase::class.java, "tepal.db")
            .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)
            .addCallback(OverwriteDeleted)
            .build()

    @Provides
    fun journal(database: TepalDatabase): JournalDao = database.journal()

    @Provides
    fun emptyAlbums(database: TepalDatabase): EmptyAlbumDao = database.emptyAlbums()

    @Provides
    fun photoDates(database: TepalDatabase): PhotoDateDao = database.photoDates()

    @Provides
    fun photoPrints(database: TepalDatabase): PhotoPrintDao = database.photoPrints()

    @Provides
    fun photoSpots(database: TepalDatabase): PhotoSpotDao = database.photoSpots()

    @Provides
    fun faces(database: TepalDatabase): FaceDao = database.faces()

    @Provides
    fun swipeChoices(database: TepalDatabase): SwipeChoiceDao = database.swipeChoices()

    @Provides
    fun photoMeanings(database: TepalDatabase): PhotoMeaningDao = database.photoMeanings()
}

/** Deleted rows are overwritten, not only marked as free: faces and places must really be gone. */
internal object OverwriteDeleted : RoomDatabase.Callback() {
    override fun onOpen(db: SupportSQLiteDatabase) {
        db.query("PRAGMA secure_delete = ON").use { it.moveToFirst() }
    }
}
