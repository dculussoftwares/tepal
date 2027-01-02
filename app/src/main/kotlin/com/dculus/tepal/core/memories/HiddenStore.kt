package com.dculus.tepal.core.memories

import android.content.Context
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStoreFile
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** What was hidden from memories. Only on this phone, and in no backup. */
@Singleton
class HiddenStore(file: () -> File, scope: CoroutineScope) {
    @Inject constructor(@ApplicationContext context: Context) : this(
        { context.preferencesDataStoreFile("memories") },
        CoroutineScope(SupervisorJob() + Dispatchers.IO),
    )

    private val store = PreferenceDataStoreFactory.create(
        corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
        scope = scope,
        produceFile = file,
    )

    /** Null when the file cannot be read: then no memory is shown, as a hidden one might be among them. */
    val things: Flow<List<HiddenThing>?> = store.data
        .map<Preferences, List<HiddenThing>?> { it.things() }
        .catch { emit(null) }
        .distinctUntilChanged()

    /** False when it could not be saved. */
    suspend fun hide(thing: HiddenThing): Boolean = change {
        it[key(thing)] = buildSet {
            add(LABEL + thing.label)
            thing.ids.forEach { id -> add(id.toString()) }
        }
    }

    suspend fun showAgain(thing: HiddenThing): Boolean = change { it.remove(key(thing)) }

    private suspend fun change(write: (androidx.datastore.preferences.core.MutablePreferences) -> Unit): Boolean = try {
        store.edit { write(it) }
        true
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        false
    }

    private fun key(thing: HiddenThing) = stringSetPreferencesKey("${thing.kind.name}$SEPARATOR${thing.key}")

    private fun Preferences.things(): List<HiddenThing> = asMap().entries.mapNotNull { (key, value) ->
        val kind = HiddenThing.Kind.entries.firstOrNull { it.name == key.name.substringBefore(SEPARATOR) }
            ?: return@mapNotNull null
        val words = (value as? Set<*>)?.filterIsInstance<String>() ?: return@mapNotNull null
        HiddenThing(
            kind,
            key.name.substringAfter(SEPARATOR),
            words.firstOrNull { it.startsWith(LABEL) }?.removePrefix(LABEL).orEmpty(),
            words.mapNotNullTo(HashSet()) { it.toLongOrNull() },
        )
    }.sortedWith(compareBy({ it.kind }, { it.label }, { it.key }))

    private companion object {
        const val SEPARATOR = ':'
        const val LABEL = "="
    }
}
