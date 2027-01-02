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
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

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
    /** Group photos by face. Off until the person turns it on. */
    val faceGroups: Boolean = false,
    val facesOnlyWhileCharging: Boolean = true,
    val facesPaused: Boolean = false,
    /** Face data or the model may still be on the phone. True from turning face groups on until all of it is deleted. */
    val facesToClear: Boolean = false,
    /** The person closed the card about face groups on the Search page. */
    val facesCardClosed: Boolean = false,
    /** Photos has been shown before, so the person is no longer new to it. */
    val photosSeen: Boolean = false,
    /** The person opened face groups from the card on Photos. */
    val peopleCardOpened: Boolean = false,
    /** Face groups have been turned on at some time, even if off again now. */
    val faceGroupsChosen: Boolean = false,
    /** The Recap cards say "Made with Tepal". */
    val recapMadeWith: Boolean = true,
    /** Search photos by description. Off until the person turns it on. */
    val describe: Boolean = false,
    val describeOnlyWhileCharging: Boolean = true,
    /** As [facesToClear], for search by description. */
    val describeToClear: Boolean = false,
    /** The person closed the card about it on the Search page. */
    val describeCardClosed: Boolean = false,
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
    private val saving = Mutex()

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

    fun setFaceGroups(on: Boolean) = change({
        it.copy(faceGroups = on, faceGroupsChosen = true, facesToClear = on || it.facesToClear)
    }) {
        this[FACE_GROUPS] = on
        if (on) this[FACES_TO_CLEAR] = true
    }

    fun setFacesCleared() = change({ it.copy(facesToClear = false) }) { this[FACES_TO_CLEAR] = false }

    fun setFacesOnlyWhileCharging(only: Boolean) =
        change({ it.copy(facesOnlyWhileCharging = only) }) { this[FACES_CHARGING] = only }

    fun setFacesPaused(paused: Boolean) = change({ it.copy(facesPaused = paused) }) { this[FACES_PAUSED] = paused }

    fun closeFacesCard() = change({ it.copy(facesCardClosed = true) }) { this[FACES_CARD_CLOSED] = true }

    fun setPhotosSeen() = change({ it.copy(photosSeen = true) }) { this[PHOTOS_SEEN] = true }

    fun setPeopleCardOpened() = change({ it.copy(peopleCardOpened = true) }) { this[PEOPLE_CARD_OPENED] = true }

    fun setRecapMadeWith(shown: Boolean) =
        change({ it.copy(recapMadeWith = shown) }) { this[RECAP_MADE_WITH] = shown }

    fun setDescribe(on: Boolean) = change({ it.copy(describe = on, describeToClear = on || it.describeToClear) }) {
        this[DESCRIBE] = on
        if (on) this[DESCRIBE_TO_CLEAR] = true
    }

    fun setDescribeCleared() = change({ it.copy(describeToClear = false) }) { this[DESCRIBE_TO_CLEAR] = false }

    fun setDescribeOnlyWhileCharging(only: Boolean) =
        change({ it.copy(describeOnlyWhileCharging = only) }) { this[DESCRIBE_CHARGING] = only }

    fun closeDescribeCard() = change({ it.copy(describeCardClosed = true) }) { this[DESCRIBE_CARD_CLOSED] = true }

    private fun change(
        next: (Settings) -> Settings,
        write: androidx.datastore.preferences.core.MutablePreferences.() -> Unit,
    ) {
        // Shown at once; saving follows.
        current.update { next(it ?: Settings()) }
        // Joining the queue before this returns keeps two quick changes in order.
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            try {
                saving.withLock { store.edit { it.write() } }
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
            faceGroups = values[FACE_GROUPS.name] as? Boolean ?: false,
            facesOnlyWhileCharging = values[FACES_CHARGING.name] as? Boolean ?: true,
            facesPaused = values[FACES_PAUSED.name] as? Boolean ?: false,
            facesToClear = values[FACES_TO_CLEAR.name] as? Boolean ?: false,
            facesCardClosed = values[FACES_CARD_CLOSED.name] as? Boolean ?: false,
            photosSeen = values[PHOTOS_SEEN.name] as? Boolean ?: false,
            peopleCardOpened = values[PEOPLE_CARD_OPENED.name] as? Boolean ?: false,
            faceGroupsChosen = values[FACE_GROUPS.name] != null,
            recapMadeWith = values[RECAP_MADE_WITH.name] as? Boolean ?: true,
            describe = values[DESCRIBE.name] as? Boolean ?: false,
            describeOnlyWhileCharging = values[DESCRIBE_CHARGING.name] as? Boolean ?: true,
            describeToClear = values[DESCRIBE_TO_CLEAR.name] as? Boolean ?: false,
            describeCardClosed = values[DESCRIBE_CARD_CLOSED.name] as? Boolean ?: false,
        )
    }

    internal companion object {
        val THEME = stringPreferencesKey("theme")
        val WHATSAPP = booleanPreferencesKey("whatsapp_in_photos")
        val GRID_COLUMNS = intPreferencesKey("grid_columns")
        val FACE_GROUPS = booleanPreferencesKey("face_groups")
        val FACES_CHARGING = booleanPreferencesKey("faces_only_while_charging")
        val FACES_PAUSED = booleanPreferencesKey("faces_paused")
        val FACES_TO_CLEAR = booleanPreferencesKey("faces_to_clear")
        val FACES_CARD_CLOSED = booleanPreferencesKey("faces_card_closed")
        val PHOTOS_SEEN = booleanPreferencesKey("photos_seen")
        val PEOPLE_CARD_OPENED = booleanPreferencesKey("people_card_opened")
        val RECAP_MADE_WITH = booleanPreferencesKey("recap_made_with")
        val DESCRIBE = booleanPreferencesKey("describe")
        val DESCRIBE_CHARGING = booleanPreferencesKey("describe_only_while_charging")
        val DESCRIBE_TO_CLEAR = booleanPreferencesKey("describe_to_clear")
        val DESCRIBE_CARD_CLOSED = booleanPreferencesKey("describe_card_closed")
    }
}
