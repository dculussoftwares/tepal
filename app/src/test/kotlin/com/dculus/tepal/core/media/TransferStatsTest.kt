package com.dculus.tepal.core.media

import com.dculus.tepal.core.stats.CountRange
import com.dculus.tepal.core.stats.ErrorType
import com.dculus.tepal.core.stats.Feature
import com.dculus.tepal.core.stats.StatsEvent
import org.junit.Assert.assertEquals
import org.junit.Test

class TransferStatsTest {
    private val report = TransferReport(key = 1, isMove = false, target = "Holiday with Sam", done = 0)

    @Test
    fun `a move says roughly how many, and never where to`() {
        val events = report.copy(isMove = true, done = 37).statsEvents()

        assertEquals(listOf(StatsEvent.FeatureUsed(Feature.Move, CountRange.TenTo99)), events)
    }

    @Test
    fun `each kind of failure is counted once, moved or not`() {
        val events = report.copy(
            done = 1,
            failed = mapOf(FailureReason.NoSpace to 2),
            stayed = mapOf(FailureReason.NoSpace to 9, FailureReason.NotVerified to 1),
        ).statsEvents()

        assertEquals(
            listOf(
                StatsEvent.FeatureUsed(Feature.Copy, CountRange.One),
                StatsEvent.ErrorSeen(ErrorType.NoSpace, CountRange.TenTo99),
                StatsEvent.ErrorSeen(ErrorType.NotVerified, CountRange.One),
            ),
            events,
        )
    }

    @Test
    fun `nothing done and nothing wrong says nothing`() {
        assertEquals(emptyList<StatsEvent>(), report.statsEvents())
    }
}
