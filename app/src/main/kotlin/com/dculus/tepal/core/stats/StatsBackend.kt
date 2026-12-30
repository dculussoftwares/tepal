package com.dculus.tepal.core.stats

/** What [ConsentController] needs from Firebase, so tests can see every call. */
internal interface StatsBackend {
    /** Initialises Firebase. False when this build cannot. */
    fun start(): Boolean

    /** Turns on what was chosen. For crash reports it also turns off, and deletes what was not sent. */
    fun apply(choices: ConsentChoices)

    /** Turns usage statistics off and resets the analytics ID. */
    fun forgetAnalytics()

    /** Asks Google to delete this installation. [onResult] gets false when that has to be tried again. */
    fun deleteInstallation(onResult: (Boolean) -> Unit)

    /** Removes what an earlier run queued to send. Must work without Firebase being initialised. */
    fun clearQueuedUploads()

    /** Removes crash reports stored on the phone. Only safe before [start]. */
    fun clearStoredCrashReports()

    fun log(event: StatsEvent)
}
