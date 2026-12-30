package com.dculus.tepal.core.data

import android.content.Context
import androidx.room.Room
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
            .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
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
}
