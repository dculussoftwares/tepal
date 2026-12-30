package com.dculus.tepal.core.stats

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.dculus.tepal.core.stats.FakeBackend.Companion.CLEAR_REPORTS
import com.dculus.tepal.core.stats.FakeBackend.Companion.CLEAR_UPLOADS
import com.dculus.tepal.core.stats.FakeBackend.Companion.DELETE_INSTALLATION
import com.dculus.tepal.core.stats.FakeBackend.Companion.FORGET_ANALYTICS
import com.dculus.tepal.core.stats.FakeBackend.Companion.START
import com.google.firebase.FirebaseApp
import java.io.File
import java.io.FileNotFoundException
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ConsentControllerTest {
    private val context: Context = ApplicationProvider.getApplicationContext<Application>()
    private val event = StatsEvent.ScreenOpened(Screen.Photos)
    private val statisticsOnly = ConsentChoices(usageStatistics = true)
    private val crashesOnly = ConsentChoices(crashReports = true)
    private val both = ConsentChoices(usageStatistics = true, crashReports = true)

    private var original: Thread.UncaughtExceptionHandler? = null
    private val system = mutableListOf<Throwable>()
    private val systemHandler = Thread.UncaughtExceptionHandler { _, error -> system += error }

    @Before
    fun setUp() {
        original = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler(systemHandler)
    }

    @After
    fun tearDown() {
        Thread.setDefaultUncaughtExceptionHandler(original)
        Stats.sink = {}
    }

    /** A new controller over the same storage: what a restarted or updated app has. */
    private fun launch(backend: FakeBackend = FakeBackend(), canSend: Boolean = true): Pair<ConsentController, FakeBackend> {
        Thread.setDefaultUncaughtExceptionHandler(systemHandler)
        val controller = ConsentController(ConsentStore(context), backend, canSend)
        controller.start()
        return controller to backend
    }

    private fun crash(error: Throwable = FileNotFoundException("/storage/DCIM/me.jpg")) =
        Thread.getDefaultUncaughtExceptionHandler()!!.uncaughtException(Thread.currentThread(), error)

    @Test
    fun `a fresh install is unanswered, both off, and touches nothing`() {
        val (consent, backend) = launch()
        Stats.log(event)
        crash()

        assertFalse(consent.answered.value)
        assertEquals(ConsentChoices(), consent.choices.value)
        assertFalse(backend.touchedSdk)
        assertEquals(1, system.size)
        assertTrue(backend.reported.isEmpty())
    }

    @Test
    fun `refusing is remembered and stays silent after a restart or an update`() {
        launch().first.save(ConsentChoices())

        val (consent, backend) = launch()
        Stats.log(event)

        assertTrue(consent.answered.value)
        assertFalse(backend.touchedSdk)
    }

    @Test
    fun `a real Firebase is not initialised before consent or after refusing`() {
        val controller = ConsentController(ConsentStore(context), FirebaseBackend(context), canSend = true)
        controller.start()
        Stats.log(event)
        controller.save(ConsentChoices())
        ConsentController(ConsentStore(context), FirebaseBackend(context), canSend = true).start()

        assertTrue(FirebaseApp.getApps(context).isEmpty())
    }

    @Test
    fun `storage that cannot be read counts as no`() {
        File(context.dataDir, "shared_prefs").mkdirs()
        File(context.dataDir, "shared_prefs/${ConsentStore.FILE}.xml").writeText("<map><boolean name=\"crash_rep")

        val (consent, backend) = launch()

        assertEquals(ConsentChoices(), consent.choices.value)
        assertFalse(backend.touchedSdk)
    }

    @Test
    fun `a value of the wrong kind counts as no`() {
        context.getSharedPreferences(ConsentStore.FILE, Context.MODE_PRIVATE).edit()
            .putString(ConsentStore.USAGE, "true")
            .putInt(ConsentStore.CRASH, 1)
            .commit()

        val (consent, backend) = launch()

        assertEquals(ConsentChoices(), consent.choices.value)
        assertFalse(backend.touchedSdk)
    }

    @Test
    fun `usage statistics alone logs events and reports no crash`() {
        val (consent, backend) = launch()
        consent.save(statisticsOnly)
        Stats.log(event)
        crash()

        assertEquals(statisticsOnly, backend.applied)
        assertEquals(listOf<StatsEvent>(event), backend.events)
        assertTrue(backend.reported.isEmpty())
        assertEquals(1, system.size)
    }

    @Test
    fun `crash reports alone reports a stripped crash and logs no event`() {
        val (consent, backend) = launch()
        consent.save(crashesOnly)
        Stats.log(event)
        crash()

        assertEquals(crashesOnly, backend.applied)
        assertTrue(backend.events.isEmpty())
        assertEquals("java.io.FileNotFoundException", backend.reported.single().message)
        assertTrue(system.isEmpty())
    }

    @Test
    fun `agreeing survives a restart`() {
        launch().first.save(both)

        val (_, backend) = launch()
        Stats.log(event)
        crash()

        assertEquals(both, backend.applied)
        assertEquals(1, backend.events.size)
        assertEquals(1, backend.reported.size)
        assertFalse(DELETE_INSTALLATION in backend.calls)
    }

    @Test
    fun `old crash reports are removed before Firebase starts when crash reports are newly turned on`() {
        val (consent, backend) = launch()
        backend.calls.clear()

        consent.save(crashesOnly)

        assertTrue(backend.calls.indexOf(CLEAR_REPORTS) < backend.calls.indexOf(START))
    }

    @Test
    fun `reports waiting from the last run are kept while crash reports stay on`() {
        launch().first.save(crashesOnly)

        val (_, backend) = launch()

        assertFalse(CLEAR_REPORTS in backend.calls)
        assertFalse(CLEAR_UPLOADS in backend.calls)
    }

    @Test
    fun `switching usage statistics off stops logging, resets the ID and deletes the installation`() {
        val (consent, backend) = launch()
        consent.save(both)
        backend.calls.clear()

        consent.setUsageStatistics(false)
        Stats.log(event)
        crash()

        assertTrue(backend.events.isEmpty())
        assertEquals(crashesOnly, backend.applied)
        assertTrue(FORGET_ANALYTICS in backend.calls)
        assertTrue(DELETE_INSTALLATION in backend.calls)
        assertEquals(1, backend.reported.size)
    }

    @Test
    fun `switching crash reports off drops what is queued and leaves statistics on`() {
        val (consent, backend) = launch()
        consent.save(both)
        backend.calls.clear()

        consent.setCrashReports(false)
        Stats.log(event)
        crash()

        assertEquals(statisticsOnly, backend.applied)
        assertTrue(CLEAR_UPLOADS in backend.calls)
        assertTrue(DELETE_INSTALLATION in backend.calls)
        assertFalse(FORGET_ANALYTICS in backend.calls)
        assertTrue(backend.reported.isEmpty())
        assertEquals(1, system.size)
        assertEquals(1, backend.events.size)
    }

    @Test
    fun `switching off while offline is finished at a later start, and only until it worked`() {
        val offline = FakeBackend().apply { online = false }
        val (consent, _) = launch(offline)
        consent.save(both)
        consent.save(ConsentChoices())

        val (_, stillOffline) = launch(FakeBackend().apply { online = false })
        assertTrue(DELETE_INSTALLATION in stillOffline.calls)
        assertTrue(FORGET_ANALYTICS in stillOffline.calls)

        val (_, online) = launch()
        Stats.log(event)
        crash()
        assertTrue(DELETE_INSTALLATION in online.calls)
        assertTrue(online.events.isEmpty())
        assertTrue(online.reported.isEmpty())

        val (_, after) = launch()
        assertFalse(after.touchedSdk)
    }

    @Test
    fun `an older deletion answering late does not finish a newer one`() {
        val backend = FakeBackend().apply { holdDeletions = true }
        val (consent, _) = launch(backend)
        consent.save(both)
        consent.setUsageStatistics(false)
        consent.setCrashReports(false)
        backend.heldDeletions.first()(true)

        val (_, next) = launch()

        assertTrue(DELETE_INSTALLATION in next.calls)
    }

    @Test
    fun `a debug build asks but never sends`() {
        val (consent, backend) = launch(canSend = false)
        consent.save(both)
        Stats.log(event)
        crash()

        assertTrue(consent.answered.value)
        assertEquals(both, consent.choices.value)
        assertTrue(backend.calls.isEmpty())
        assertTrue(backend.events.isEmpty())
        assertTrue(backend.reported.isEmpty())
    }

    @Test
    fun `a build where Firebase cannot start stays quiet and keeps the system's handler`() {
        val (consent, backend) = launch(FakeBackend().apply { canStart = false })
        consent.save(both)
        Stats.log(event)

        assertTrue(backend.events.isEmpty())
        assertNull(backend.applied)
        assertEquals(systemHandler, Thread.getDefaultUncaughtExceptionHandler())
    }
}
