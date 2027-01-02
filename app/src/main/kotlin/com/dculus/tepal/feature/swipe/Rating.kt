package com.dculus.tepal.feature.swipe

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.core.net.toUri
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.preferencesDataStoreFile
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

internal const val RATING_ITEMS = 10
internal const val RATING_WAIT_MILLIS = 3L * 24 * 60 * 60 * 1000

/**
 * Whether to ask for a rating after [cleaned] items went to the bin. Only once ever, and not in the first three days
 * after Swipe to clean was first used.
 */
internal fun shouldAskRating(cleaned: Int, firstUseMillis: Long?, asked: Boolean, nowMillis: Long): Boolean =
    !asked && cleaned >= RATING_ITEMS && firstUseMillis != null && nowMillis - firstUseMillis >= RATING_WAIT_MILLIS

/**
 * Remembers when Swipe to clean was first used and that the question was shown. Showing it is what ends it, so
 * "Not now", a tap on Rate and leaving the page all mean it is not asked again. A file that cannot be used means not
 * asking.
 */
@Singleton
class RatingStore internal constructor(file: () -> File, scope: CoroutineScope, private val now: () -> Long) {
    @Inject constructor(@ApplicationContext context: Context) : this(
        { context.preferencesDataStoreFile("rating") },
        CoroutineScope(SupervisorJob() + Dispatchers.IO),
        System::currentTimeMillis,
    )

    private val store = PreferenceDataStoreFactory.create(
        corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
        scope = scope,
        produceFile = file,
    )

    internal suspend fun used() {
        try {
            store.edit { if (it[FIRST_USE] == null) it[FIRST_USE] = now() }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Then the question waits for another day.
        }
    }

    /** True when the question should be shown now; it then counts as asked. */
    internal suspend fun takeQuestion(cleaned: Int): Boolean = try {
        var ask = false
        store.edit {
            ask = shouldAskRating(cleaned, it[FIRST_USE], it[ASKED] == true, now())
            if (ask) it[ASKED] = true
        }
        ask
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        false
    }

    private companion object {
        val FIRST_USE = longPreferencesKey("swipe_first_use")
        val ASKED = booleanPreferencesKey("rating_asked")
    }
}

private const val PLAY_ID = "com.dculus.tepal"

/** Opens Tepal's page in Google Play, or in a browser on a phone without it. A plain link: no Google library. */
internal fun Context.openPlayListing() {
    for (link in listOf("market://details?id=$PLAY_ID", "https://play.google.com/store/apps/details?id=$PLAY_ID")) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, link.toUri()))
            return
        } catch (_: ActivityNotFoundException) {
            // Try the next one; with neither there is nothing to open.
        }
    }
}
