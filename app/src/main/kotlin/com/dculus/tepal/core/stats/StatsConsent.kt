package com.dculus.tepal.core.stats

import kotlinx.coroutines.flow.StateFlow

const val PRIVACY_POLICY_URL = "https://dculussoftwares.github.io/tepal/privacy/"

/** The two separate choices. Both are off until the person turns them on. */
data class ConsentChoices(val usageStatistics: Boolean = false, val crashReports: Boolean = false) {
    val any: Boolean get() = usageStatistics || crashReports
}

/** For the consent screen and Settings. Setters take effect at once. Call them from the main thread. */
interface StatsConsent {
    val choices: StateFlow<ConsentChoices>

    /** False until the person has been asked and has answered. */
    val answered: StateFlow<Boolean>

    fun save(choices: ConsentChoices)

    fun setUsageStatistics(on: Boolean) = save(choices.value.copy(usageStatistics = on))

    fun setCrashReports(on: Boolean) = save(choices.value.copy(crashReports = on))
}
