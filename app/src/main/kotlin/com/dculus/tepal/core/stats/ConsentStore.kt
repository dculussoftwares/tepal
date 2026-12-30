package com.dculus.tepal.core.stats

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit

internal data class ConsentRecord(
    val choices: ConsentChoices = ConsentChoices(),
    val answered: Boolean = false,
    /** Something was switched off and the Firebase installation is not yet deleted. */
    val forgetPending: Boolean = false,
)

/**
 * SharedPreferences rather than DataStore: the answer is needed before the app's first line can crash, and waiting
 * for a coroutine in `Application.onCreate` is worse. Anything unreadable counts as "no".
 */
internal class ConsentStore(private val context: Context) {
    private val preferences: SharedPreferences
        get() = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun read() = ConsentRecord(
        ConsentChoices(usageStatistics = flag(USAGE), crashReports = flag(CRASH)),
        answered = flag(ANSWERED),
        forgetPending = flag(FORGET),
    )

    /** Written before returning, so a killed app cannot come back with an older, more generous answer. */
    fun write(record: ConsentRecord) {
        preferences.edit(commit = true) {
            putBoolean(USAGE, record.choices.usageStatistics)
            putBoolean(CRASH, record.choices.crashReports)
            putBoolean(ANSWERED, record.answered)
            putBoolean(FORGET, record.forgetPending)
        }
    }

    private fun flag(key: String): Boolean = try {
        preferences.getBoolean(key, false)
    } catch (_: ClassCastException) {
        false
    }

    internal companion object {
        const val FILE = "stats_consent"
        const val USAGE = "usage_statistics"
        const val CRASH = "crash_reports"
        private const val ANSWERED = "answered"
        private const val FORGET = "forget_pending"
    }
}
