package com.dculus.tepal.core.stats

import android.app.job.JobScheduler
import android.content.Context
import android.os.Bundle
import com.google.firebase.FirebaseApp
import com.google.firebase.analytics.FirebaseAnalytics
import com.google.firebase.analytics.FirebaseAnalytics.ConsentStatus
import com.google.firebase.analytics.FirebaseAnalytics.ConsentType
import com.google.firebase.crashlytics.FirebaseCrashlytics
import com.google.firebase.installations.FirebaseInstallations
import java.io.File

/** The one place that knows Firebase. The manifest removes its automatic start, so [start] is the only way in. */
internal class FirebaseBackend(private val context: Context) : StatsBackend {
    private val analytics: FirebaseAnalytics
        get() = FirebaseAnalytics.getInstance(context)

    override fun start(): Boolean = FirebaseApp.initializeApp(context) != null

    override fun apply(choices: ConsentChoices) {
        if (choices.usageStatistics) {
            analytics.setConsent(consent(ConsentStatus.GRANTED))
            analytics.setAnalyticsCollectionEnabled(true)
        }
        val crashlytics = FirebaseCrashlytics.getInstance()
        crashlytics.setCrashlyticsCollectionEnabled(choices.crashReports)
        if (!choices.crashReports) crashlytics.deleteUnsentReports()
    }

    override fun forgetAnalytics() {
        analytics.setAnalyticsCollectionEnabled(false)
        analytics.setConsent(consent(ConsentStatus.DENIED))
        analytics.resetAnalyticsData()
    }

    /** Advertising stays denied whatever the person chose: Tepal has no use for it. */
    private fun consent(statistics: ConsentStatus) = mapOf(
        ConsentType.ANALYTICS_STORAGE to statistics,
        ConsentType.AD_STORAGE to ConsentStatus.DENIED,
        ConsentType.AD_USER_DATA to ConsentStatus.DENIED,
        ConsentType.AD_PERSONALIZATION to ConsentStatus.DENIED,
    )

    override fun deleteInstallation(onResult: (Boolean) -> Unit) {
        FirebaseInstallations.getInstance().delete().addOnCompleteListener { onResult(it.isSuccessful) }
    }

    override fun clearQueuedUploads() {
        // Crash reports and sessions wait in this library's own database for a job to upload them.
        context.getSystemService(JobScheduler::class.java)?.let { jobs ->
            jobs.allPendingJobs
                .filter { it.service.className.startsWith(UPLOADER) }
                .forEach { jobs.cancel(it.id) }
        }
        context.deleteDatabase("$UPLOADER.events")
    }

    override fun clearStoredCrashReports() {
        context.filesDir.listFiles()
            ?.filter { it.name.contains("crashlytics", ignoreCase = true) }
            ?.forEach(File::deleteRecursively)
    }

    override fun log(event: StatsEvent) {
        val payload = event.payload()
        val params = Bundle()
        payload.params.forEach { (key, value) -> params.putString(key, value) }
        analytics.logEvent(payload.name, params)
    }

    private companion object {
        const val UPLOADER = "com.google.android.datatransport"
    }
}
