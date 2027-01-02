package com.dculus.tepal.feature.memories.widget

import android.app.Application
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.WorkManagerTestInitHelper
import com.dculus.tepal.core.data.SettingsStore
import com.dculus.tepal.core.media.AppVisibility
import com.dculus.tepal.core.memories.HiddenStore
import com.dculus.tepal.core.memories.HiddenThing
import dagger.Lazy
import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class WidgetWorkTest {
    @get:Rule val folder = TemporaryFolder()

    private val context: Application get() = RuntimeEnvironment.getApplication()

    private fun states(name: String) =
        WorkManager.getInstance(context).getWorkInfosForUniqueWork(name).get().map { it.state }

    @Test
    fun `without a widget nothing is read and WorkManager is never started`() = runBlocking {
        fun <T> untouched() = Lazy<T> { error("read without a widget") }

        WidgetUpdater(context, untouched(), untouched(), untouched(), WidgetStore(context), Dispatchers.Unconfined) { _, _, _ ->
            null
        }.update()
        OnThisDayWidget().onDisabled(context.also { WorkManagerTestInitHelper.initializeTestWorkManager(it) })

        assertEquals(emptyList<WorkInfo.State>(), states(WidgetWork.DAILY))
    }

    @Test
    fun `the keeper does nothing without a widget, and updates at once with one`() = runBlocking {
        val job = Job()
        val scope = CoroutineScope(job + Dispatchers.IO)
        val hidden = HiddenStore({ File(folder.root, "memories.preferences_pb") }, scope)
        val settings = SettingsStore({ File(folder.root, "settings.preferences_pb") }, scope)
        val visibility = AppVisibility()
        var widgets = false
        var updates = 0
        var kept = 0
        WidgetKeeper(visibility, { hidden }, { settings }, { widgets }, { updates++ }, { kept++ }, Dispatchers.IO).start()
        settings.settings.filterNotNull().first()
        delay(SETTLE)

        visibility.visible.value = true
        delay(SETTLE)
        assertEquals(0 to 0, updates to kept)

        widgets = true
        hidden.hide(HiddenThing.day(LocalDate.parse("2026-01-02")))
        withTimeout(5_000) { while (updates == 0) delay(10) }
        assertFalse(kept == 0)
        scope.cancel()
    }

    @Test
    fun `with a widget there is a daily update, and removing the last one takes all work back`() {
        WorkManagerTestInitHelper.initializeTestWorkManager(context)

        WidgetWork.keep(context)
        assertEquals(1, states(WidgetWork.DAILY).count { !it.isFinished })

        // Robolectric has no widgets on a home screen: this is the last one going.
        AlbumWidget().onDisabled(context)
        assertEquals(listOf(WorkInfo.State.CANCELLED), states(WidgetWork.DAILY))
    }

    private companion object {
        const val SETTLE = 500L
    }
}
