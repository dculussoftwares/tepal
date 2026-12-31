package com.dculus.tepal.core.data

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SettingsStoreTest {
    @get:Rule val folder = TemporaryFolder()

    private val file by lazy { File(folder.root, "settings.preferences_pb") }

    /** One "run of the app": DataStore allows only one open store for a file, so each is closed before the next. */
    private fun <T> run(block: suspend (SettingsStore) -> T): T = runBlocking {
        val job = Job()
        val store = SettingsStore({ file }, CoroutineScope(job + Dispatchers.IO))
        try {
            withTimeout(5_000) { block(store) }
        } finally {
            job.children.forEach { it.join() }
            job.cancelAndJoin()
        }
    }

    private suspend fun SettingsStore.loaded() = settings.filterNotNull().first()

    private fun writeRaw(write: androidx.datastore.preferences.core.MutablePreferences.() -> Unit) = runBlocking {
        val job = Job()
        PreferenceDataStoreFactory.create(scope = CoroutineScope(job + Dispatchers.IO)) { file }.edit { it.write() }
        job.cancelAndJoin()
    }

    @Test
    fun `a new install follows the phone's theme and keeps WhatsApp out of Photos`() {
        val settings = run { it.loaded() }

        assertEquals(Settings(ThemeChoice.System, whatsAppInPhotos = false), settings)
    }

    @Test
    fun `nothing is shown before the file has been read, so no wrong theme flashes`() = runBlocking {
        // A scope that never runs stands for a read that has not finished.
        val store = SettingsStore({ file }, CoroutineScope(Job().apply { cancel() }))

        assertNull(store.settings.value)
    }

    @Test
    fun `face data counts as left over until it is said to be cleared`() {
        run {
            it.loaded()
            it.setFaceGroups(true)
            it.setFaceGroups(false)
        }
        assertEquals(true, run { it.loaded() }.facesToClear)
        run {
            it.loaded()
            it.setFacesCleared()
        }
        assertEquals(Settings(faceGroupsChosen = true), run { it.loaded() })
    }

    @Test
    fun `choices survive a restart`() {
        run {
            it.loaded()
            it.setTheme(ThemeChoice.Night)
            it.setWhatsAppInPhotos(true)
            it.setGridColumns(5)
            assertEquals(Settings(ThemeChoice.Night, true, 5), it.settings.value)
        }

        assertEquals(Settings(ThemeChoice.Night, true, 5), run { it.loaded() })
    }

    @Test
    fun `a damaged file gives the defaults, and new choices are saved over it`() {
        file.writeBytes(ByteArray(64) { 0x7F })

        run {
            assertEquals(Settings(), it.loaded())
            it.setTheme(ThemeChoice.Day)
        }

        assertEquals(ThemeChoice.Day, run { it.loaded() }.theme)
    }

    @Test
    fun `a file that cannot be read or written never crashes`() {
        // A folder where the file should be.
        file.mkdirs()

        run {
            assertEquals(Settings(), it.loaded())
            it.setTheme(ThemeChoice.Night)
            assertEquals(ThemeChoice.Night, it.settings.value?.theme)
        }
    }

    @Test
    fun `values of an unknown kind are ignored one by one`() {
        writeRaw {
            this[intPreferencesKey("theme")] = 2
            this[booleanPreferencesKey("whatsapp_in_photos")] = true
        }

        assertEquals(Settings(ThemeChoice.System, true), run { it.loaded() })
    }

    @Test
    fun `an unknown theme name falls back to the phone's`() {
        writeRaw { this[stringPreferencesKey("theme")] = "Sepia" }

        assertEquals(ThemeChoice.System, run { it.loaded() }.theme)
    }

    @Test
    fun `choices saved before there were three themes keep their look`() {
        writeRaw { this[stringPreferencesKey("theme")] = "Light" }
        assertEquals(ThemeChoice.Day, run { it.loaded() }.theme)

        writeRaw { this[stringPreferencesKey("theme")] = "Dark" }
        assertEquals(ThemeChoice.Tepal, run { it.loaded() }.theme)
    }

    @Test
    fun `every theme survives a restart`() {
        ThemeChoice.entries.forEach { theme ->
            run {
                it.loaded()
                it.setTheme(theme)
            }
            assertEquals(theme, run { it.loaded() }.theme)
        }
    }
}
