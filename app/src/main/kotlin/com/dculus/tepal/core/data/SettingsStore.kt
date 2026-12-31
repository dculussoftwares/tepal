package com.dculus.tepal.core.data

import android.content.Context
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStoreFile
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Saved by name. [System] is Day, or Tepal when the phone is dark. */
enum class ThemeChoice { System, Day, Night, Tepal }

/** Before Night was added there were two looks, saved as "Light" and "Dark". Each keeps its look under its new name. */
private fun themeNamed(name: Any?): ThemeChoice = when (name) {
    "Light" -> ThemeChoice.Day
    "Dark" -> ThemeChoice.Tepal
    else -> ThemeChoice.entries.firstOrNull { it.name == name } ?: ThemeChoice.System
}

data class Settings(
    val theme: ThemeChoice = ThemeChoice.System,
    /** Off keeps WhatsApp's photos in their albums only. */
    val whatsAppInPhotos: Boolean = false,
    /** Null follows the screen's default column count until the user pinches a gallery grid. */
    val gridColumns: Int? = null,
)

/**
 * The person's choices. A file that is damaged or cannot be read gives the defaults, and one that cannot be written
 * keeps the choice until the app closes: settings are never a reason to crash.
 */
@Singleton
class SettingsStore(file: () -> File, private val scope: CoroutineScope) {
    @Inject constructor(@ApplicationContext context: Context) : this(
        { context.preferencesDataStoreFile("settings") },
        CoroutineScope(SupervisorJob() + Dispatchers.IO),
    )

    private val store = PreferenceDataStoreFactory.create(
        corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
        scope = scope,
        produceFile = file,
    )

    private val current = MutableStateFlow<Settings?>(null)

    /** Null until the file has been read. */
    val settings: StateFlow<Settings?> = current.asStateFlow()

    init {
        scope.launch {
            val saved = try {
                store.data.first().toSettings()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                Settings()
            }
            current.compareAndSet(null, saved)
        }
    }

    fun setTheme(theme: ThemeChoice) = change({ it.copy(theme = theme) }) { this[THEME] = theme.name }

    fun setWhatsAppInPhotos(shown: Boolean) =
        change({ it.copy(whatsAppInPhotos = shown) }) { this[WHATSAPP] = shown }

    fun setGridColumns(columns: Int) =
        change({ it.copy(gridColumns = columns) }) { this[GRID_COLUMNS] = columns }

    private fun change(
        next: (Settings) -> Settings,
        write: androidx.datastore.preferences.core.MutablePreferences.() -> Unit,
    ) {
        // Shown at once; saving follows.
        current.update { next(it ?: Settings()) }
        scope.launch {
            try {
                store.edit { it.write() }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // A full disk only means the choice is forgotten when the app closes.
            }
        }
    }

    private fun Preferences.toSettings(): Settings {
        // By name and type, so a value of an unexpected type is ignored rather than cast.
        val values = asMap().entries.associate { it.key.name to it.value }
        return Settings(
            theme = themeNamed(values[THEME.name]),
            whatsAppInPhotos = values[WHATSAPP.name] as? Boolean ?: false,
            gridColumns = (values[GRID_COLUMNS.name] as? Int)?.takeIf { it > 0 },
        )
    }

    internal companion object {
        val THEME = stringPreferencesKey("theme")
        val WHATSAPP = booleanPreferencesKey("whatsapp_in_photos")
        val GRID_COLUMNS = intPreferencesKey("grid_columns")
    }
}
