package com.dculus.tepal.core.stats

/** Records what would have reached Firebase. */
internal class FakeBackend : StatsBackend {
    val calls = mutableListOf<String>()
    val events = mutableListOf<StatsEvent>()
    var applied: ConsentChoices? = null
    var online = true
    var canStart = true

    /** Set to keep deletions unanswered, as while Firebase is still trying. */
    var holdDeletions = false
    val heldDeletions = mutableListOf<(Boolean) -> Unit>()

    /** What Crashlytics would have been handed. */
    val reported = mutableListOf<Throwable>()

    /** Anything that initialises or talks to the SDK. */
    val touchedSdk: Boolean
        get() = calls.any { it != CLEAR_UPLOADS && it != CLEAR_REPORTS } || events.isNotEmpty()

    override fun start(): Boolean {
        calls += START
        // Crashlytics installs its own handler while Firebase starts.
        if (canStart) Thread.setDefaultUncaughtExceptionHandler { _, error -> reported += error }
        return canStart
    }

    override fun apply(choices: ConsentChoices) {
        calls += "apply"
        applied = choices
    }

    override fun forgetAnalytics() {
        calls += FORGET_ANALYTICS
    }

    override fun deleteInstallation(onResult: (Boolean) -> Unit) {
        calls += DELETE_INSTALLATION
        if (holdDeletions) heldDeletions += onResult else onResult(online)
    }

    override fun clearQueuedUploads() {
        calls += CLEAR_UPLOADS
    }

    override fun clearStoredCrashReports() {
        calls += CLEAR_REPORTS
    }

    override fun log(event: StatsEvent) {
        events += event
    }

    companion object {
        const val START = "start"
        const val FORGET_ANALYTICS = "forgetAnalytics"
        const val DELETE_INSTALLATION = "deleteInstallation"
        const val CLEAR_UPLOADS = "clearQueuedUploads"
        const val CLEAR_REPORTS = "clearStoredCrashReports"
    }
}
