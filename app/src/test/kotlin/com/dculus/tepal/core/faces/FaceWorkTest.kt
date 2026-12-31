package com.dculus.tepal.core.faces

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.WorkManagerTestInitHelper
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class FaceWorkTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val work = WorkManagerFaceWork(context)

    @Before
    fun startWorkManager() = WorkManagerTestInitHelper.initializeTestWorkManager(context)

    private fun work(name: String): WorkInfo? = WorkManager.getInstance(context).getWorkInfosForUniqueWork(name).get().singleOrNull()

    @Test
    fun `it waits for a charger, or for a battery that is not low if the person allows that`() {
        for (charging in listOf(true, false)) {
            work.ask(onlyWhileCharging = charging, anew = true)
            for (name in listOf(WorkManagerFaceWork.NOW, WorkManagerFaceWork.DAILY)) {
                val constraints = checkNotNull(work(name)).constraints
                assertEquals(charging, constraints.requiresCharging())
                assertEquals(!charging, constraints.requiresBatteryNotLow())
                assertTrue(constraints.requiresStorageNotLow())
            }
        }
    }

    @Test
    fun `asking twice does not start it twice`() {
        work.ask(onlyWhileCharging = true, anew = false)
        val first = work(WorkManagerFaceWork.NOW)?.id
        work.ask(onlyWhileCharging = true, anew = false)

        assertEquals(first, work(WorkManagerFaceWork.NOW)?.id)
        assertEquals(WorkInfo.State.ENQUEUED, work(WorkManagerFaceWork.NOW)?.state)
    }

    @Test
    fun `taking it back leaves no trace`() = runBlocking {
        work.ask(onlyWhileCharging = true, anew = false)
        work.cancel()

        assertEquals(null, work(WorkManagerFaceWork.NOW))
        assertEquals(null, work(WorkManagerFaceWork.DAILY))
        assertFalse(WorkManager.getInstance(context).getWorkInfosByTag(FaceWorker::class.java.name).get().any())
    }
}
