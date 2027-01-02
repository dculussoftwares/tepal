package com.dculus.tepal.feature.memories.widget

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import java.util.concurrent.TimeUnit

/** Only to be used when there is a widget: the first call starts WorkManager. */
internal object WidgetWork {
    const val DAILY = "memories-widgets-daily"
    const val NOW = "memories-widgets"

    /** Several times a day, so that a new day does not wait long for its photo. */
    private const val EVERY_HOURS = 4L

    /** Keeps the regular update going. */
    fun keep(context: Context) {
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            DAILY,
            ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<WidgetWorker>(EVERY_HOURS, TimeUnit.HOURS).build(),
        )
    }

    /** An update now. The regular one comes first: with it waiting, WorkManager does not set off a new widget update. */
    fun ask(context: Context) {
        keep(context)
        WorkManager.getInstance(context).enqueueUniqueWork(
            NOW,
            ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequestBuilder<WidgetWorker>().build(),
        )
    }

    fun cancel(context: Context) {
        val manager = WorkManager.getInstance(context)
        manager.cancelUniqueWork(DAILY)
        manager.cancelUniqueWork(NOW)
    }
}

internal class WidgetWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        EntryPointAccessors.fromApplication(applicationContext, WidgetEntryPoint::class.java).widgetUpdater().update()
        return Result.success()
    }
}

@EntryPoint
@InstallIn(SingletonComponent::class)
internal interface WidgetEntryPoint {
    fun widgetUpdater(): WidgetUpdater

    fun widgetStore(): WidgetStore
}
