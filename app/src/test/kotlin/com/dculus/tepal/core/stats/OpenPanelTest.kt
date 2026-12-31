package com.dculus.tepal.core.stats

import java.io.IOException
import java.time.Instant
import java.util.concurrent.Executor
import org.junit.Assert.assertEquals
import org.junit.Test

class OpenPanelTest {
    private val sent = mutableListOf<String>()
    private val waiting = mutableListOf<Runnable>()
    private val openPanel = OpenPanel(
        appVersion = "1.2.3",
        send = { sent += it },
        executor = Executor { waiting += it },
        now = { Instant.parse("2026-12-31T10:00:00.123456Z") },
    )
    private val firebase = FakeBackend()
    private val backend = WithOpenPanel(firebase, openPanel)
    private val event = StatsEvent.ScreenOpened(Screen.AllAlbums)

    private fun deliver() = waiting.toList().also { waiting.clear() }.forEach(Runnable::run)

    @Test
    fun `an event carries the screen, the version and the time, and no ID`() {
        backend.apply(ConsentChoices(usageStatistics = true))
        backend.log(event)
        deliver()

        assertEquals(
            listOf(
                """{"type":"track","payload":{"name":"screen_opened","properties":{"platform":"android",""" +
                    """"app_version":"1.2.3","screen":"all_albums","__timestamp":"2026-12-31T10:00:00.123Z"}}}""",
            ),
            sent,
        )
        assertEquals(listOf<StatsEvent>(event), firebase.events)
    }

    @Test
    fun `nothing is sent unless usage statistics are chosen`() {
        backend.log(event)
        backend.apply(ConsentChoices(crashReports = true))
        backend.log(event)
        deliver()

        assertEquals(emptyList<String>(), sent)
    }

    @Test
    fun `an event still waiting when statistics go off is never sent`() {
        backend.apply(ConsentChoices(usageStatistics = true))
        backend.log(event)
        backend.forgetAnalytics()
        deliver()

        assertEquals(emptyList<String>(), sent)
    }

    @Test
    fun `being offline is not an error`() {
        val offline = OpenPanel("1", send = { throw IOException() }, executor = Executor(Runnable::run))
        offline.enabled = true

        offline.log(event)
    }
}
