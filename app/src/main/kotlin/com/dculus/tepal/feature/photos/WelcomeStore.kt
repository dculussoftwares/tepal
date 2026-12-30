package com.dculus.tepal.feature.photos

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.preferencesDataStoreFile
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map

/** Remembers that the welcome screen is over. */
@Singleton
class WelcomeStore @Inject constructor(@ApplicationContext context: Context) {
    private val store = PreferenceDataStoreFactory.create { context.preferencesDataStoreFile("welcome") }
    private val done = booleanPreferencesKey("done")

    /** A file that cannot be read only means welcoming the person again. */
    val isDone: Flow<Boolean> = store.data
        .catch { if (it is IOException) emit(emptyPreferences()) else throw it }
        .map { it[done] == true }

    suspend fun markDone() {
        try {
            store.edit { it[done] = true }
        } catch (_: IOException) {
            // A full disk must not crash the app; the welcome shows once more.
        }
    }
}
