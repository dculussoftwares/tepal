package com.dculus.tepal.core.describe

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.await
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import java.util.concurrent.TimeUnit

/** Asks Android to check photos later, when the phone can spare the power. */
internal interface DescribeWork {
    /** Work for what is waiting now, and once a day for photos taken since. [anew] replaces work asked for before. */
    fun ask(onlyWhileCharging: Boolean, anew: Boolean)

    /** Another turn after the one that is running now. */
    fun askForMore(onlyWhileCharging: Boolean)

    /** Takes all of it back. */
    suspend fun cancel()
}

/** WorkManager starts with the first call, so not at all for people who do not use this. */
internal class WorkManagerDescribeWork(private val context: Context) : DescribeWork {
    private val manager get() = WorkManager.getInstance(context)

    override fun ask(onlyWhileCharging: Boolean, anew: Boolean) {
        val constraints = constraints(onlyWhileCharging)
        manager.enqueueUniqueWork(
            NOW,
            if (anew) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP,
            OneTimeWorkRequestBuilder<DescribeWorker>().setConstraints(constraints).build(),
        )
        manager.enqueueUniquePeriodicWork(
            DAILY,
            if (anew) ExistingPeriodicWorkPolicy.UPDATE else ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<DescribeWorker>(1, TimeUnit.DAYS).setConstraints(constraints).build(),
        )
    }

    override fun askForMore(onlyWhileCharging: Boolean) {
        manager.enqueueUniqueWork(
            NOW,
            ExistingWorkPolicy.APPEND_OR_REPLACE,
            OneTimeWorkRequestBuilder<DescribeWorker>().setConstraints(constraints(onlyWhileCharging)).build(),
        )
    }

    override suspend fun cancel() {
        manager.cancelUniqueWork(NOW).await()
        manager.cancelUniqueWork(DAILY).await()
        // Not even a trace that there was such work.
        manager.pruneWork().await()
    }

    companion object {
        const val NOW = "describe"
        const val DAILY = "describe-daily"

        fun constraints(onlyWhileCharging: Boolean): Constraints = Constraints.Builder()
            .setRequiresCharging(onlyWhileCharging)
            .setRequiresBatteryNotLow(!onlyWhileCharging)
            .setRequiresStorageNotLow(true)
            .build()
    }
}

/** One turn of checking photos in the background. Android stops it when the charger is pulled out. */
internal class DescribeWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        val photos = EntryPointAccessors.fromApplication(applicationContext, DescribeWorkerEntryPoint::class.java).describeForWorker()
        // Ending in good time keeps Android from counting the app as one that has to be stopped.
        return if (photos.checkInBackground(TURN_MILLIS)) Result.success() else Result.retry()
    }

    private companion object {
        /** Android allows ten minutes. */
        const val TURN_MILLIS = 8 * 60_000L
    }
}

@EntryPoint
@InstallIn(SingletonComponent::class)
internal interface DescribeWorkerEntryPoint {
    fun describeForWorker(): DefaultDescribeRepository
}
