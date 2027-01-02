package com.dculus.tepal.core.clearer

import android.app.ActivityManager
import android.content.Context
import android.os.PowerManager
import android.os.Process
import android.os.SystemClock
import android.provider.MediaStore
import com.dculus.tepal.core.faces.openFaceFinder
import com.dculus.tepal.core.media.MediaChanges
import com.dculus.tepal.core.media.maxOutputPixels
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.io.FileNotFoundException
import java.util.concurrent.Executors
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.delay

@Module
@InstallIn(SingletonComponent::class)
internal object ClearerModule {
    @Provides
    @Singleton
    fun clearer(@ApplicationContext context: Context, changes: MediaChanges): Clearer = clearerOn(context, changes)

    private const val COOLING_MILLIS = 5_000L
    private const val BREATH_MILLIS = 500L

    /** With everything the phone really has. */
    fun clearerOn(context: Context, changes: MediaChanges): DefaultClearer {
        val resolver = context.contentResolver
        val memory = context.getSystemService(ActivityManager::class.java)
        val power = context.getSystemService(PowerManager::class.java)
        val atOnce = atOnce(Runtime.getRuntime().availableProcessors(), memory.isLowRamDevice)
        val model by lazy { mapModel(context) }
        return DefaultClearer(
            cacheDir = context.cacheDir,
            bytes = { uri, original ->
                val target = if (original) MediaStore.setRequireOriginal(uri) else uri
                resolver.openInputStream(target) ?: throw FileNotFoundException("no stream")
            },
            changes = changes,
            enlarger = Enlarger({ LiteRtTileModel(model) }, atOnce, threads(atOnce), SystemClock::elapsedRealtime),
            findFaces = { openFaceFinder(context) },
            cool = { onRest ->
                // Somebody is waiting, so a warm phone only gets a breath. A hot one gets a real rest.
                if (power.currentThermalStatus == PowerManager.THERMAL_STATUS_MODERATE) delay(BREATH_MILLIS)
                while (power.currentThermalStatus >= PowerManager.THERMAL_STATUS_SEVERE) {
                    onRest()
                    delay(COOLING_MILLIS)
                }
            },
            maxOutputPixels = {
                val info = ActivityManager.MemoryInfo().also(memory::getMemoryInfo)
                maxOutputPixels(info.availMem, info.threshold, info.totalMem)
            },
            io = Dispatchers.IO,
        )
    }
}

/** Half the cores: the others keep the phone quick. Each tile needs memory of its own. */
internal fun atOnce(cores: Int, littleMemory: Boolean) = if (littleMemory) 1 else (cores / 2).coerceIn(1, 4)

/** Threads that give way to everything on screen, but stay above Android's background level and its slowest cores. */
private fun threads(count: Int) = Executors.newFixedThreadPool(count) { task ->
    Thread({
        Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND + Process.THREAD_PRIORITY_MORE_FAVORABLE)
        task.run()
    }, "clearer")
}.asCoroutineDispatcher()
