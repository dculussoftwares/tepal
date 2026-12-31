package com.dculus.tepal.core.stats

import android.content.Context
import android.content.pm.ApplicationInfo
import android.os.Build
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** The only door to Firebase and OpenPanel: nothing is sent unless this says so. Used on the main thread. */
@Singleton
class ConsentController internal constructor(
    private val store: ConsentStore,
    private val backend: StatsBackend,
    /** False in debug builds, which never send anything. */
    private val canSend: Boolean,
) : StatsConsent {
    @Inject
    constructor(@ApplicationContext context: Context) : this(
        ConsentStore(context),
        statsBackend(context),
        canSend = context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE == 0,
    )

    private var record = store.read()
    private val mutableChoices = MutableStateFlow(record.choices)
    private val mutableAnswered = MutableStateFlow(record.answered)
    override val choices: StateFlow<ConsentChoices> = mutableChoices.asStateFlow()
    override val answered: StateFlow<Boolean> = mutableAnswered.asStateFlow()

    private var running = false
    private var forgetRequest = 0

    /** Once, from `Application.onCreate`. */
    fun start() {
        Stats.sink = ::log
        if (!canSend) return
        if (record.choices.any || record.forgetPending) {
            run(clearCrashReports = !record.choices.crashReports)
        } else {
            // A job scheduled before the answer was lost or withdrawn must not wake Firebase's uploader.
            backend.clearQueuedUploads()
            backend.clearStoredCrashReports()
        }
    }

    override fun save(choices: ConsentChoices) {
        val old = record.choices
        val turnedOff = old.usageStatistics && !choices.usageStatistics || old.crashReports && !choices.crashReports
        // Stored first: from here on nothing more is logged or reported, whatever happens below.
        keep(ConsentRecord(choices, answered = true, forgetPending = record.forgetPending || turnedOff && canSend))
        if (!canSend) return
        if (old.crashReports && !choices.crashReports) backend.clearQueuedUploads()
        if (running || choices.any || record.forgetPending) {
            run(clearCrashReports = !old.crashReports || !choices.crashReports)
        }
    }

    private fun run(clearCrashReports: Boolean) {
        if (!running) {
            if (clearCrashReports) {
                backend.clearQueuedUploads()
                backend.clearStoredCrashReports()
            }
            val system = Thread.getDefaultUncaughtExceptionHandler()
            if (!backend.start()) return
            running = true
            guardCrashes(system)
        }
        backend.apply(record.choices)
        if (record.forgetPending) forget()
    }

    private fun guardCrashes(system: Thread.UncaughtExceptionHandler?) {
        val reporter = Thread.getDefaultUncaughtExceptionHandler() ?: return
        Thread.setDefaultUncaughtExceptionHandler(CrashHandler(reporter, system) { record.choices.crashReports })
    }

    private fun forget() {
        if (!record.choices.usageStatistics) backend.forgetAnalytics()
        val request = ++forgetRequest
        backend.deleteInstallation { deleted ->
            // A later switch-off asks again, and only its own answer counts.
            if (deleted && request == forgetRequest) keep(record.copy(forgetPending = false))
        }
    }

    private fun keep(next: ConsentRecord) {
        record = next
        store.write(next)
        mutableChoices.value = next.choices
        mutableAnswered.value = next.answered
    }

    private fun log(event: StatsEvent) {
        if (running && record.choices.usageStatistics) backend.log(event)
    }
}

private fun statsBackend(context: Context): StatsBackend {
    val version = context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()
    val userAgent = "Tepal/$version (Linux; Android ${Build.VERSION.RELEASE})"
    return WithOpenPanel(FirebaseBackend(context), OpenPanel(version, send = { postToOpenPanel(it, userAgent) }))
}
