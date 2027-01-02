package com.dculus.tepal.feature.swipe

import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

private const val DAY = 24L * 60 * 60 * 1000

@RunWith(RobolectricTestRunner::class)
class RatingTest {
    @get:Rule val folder = TemporaryFolder()

    private var clock = 100 * DAY

    /** One run of the app. */
    private fun <T> run(block: suspend (RatingStore) -> T): T = runBlocking {
        val job = Job()
        val store = RatingStore(
            { File(folder.root, "rating.preferences_pb") },
            CoroutineScope(job + Dispatchers.IO),
        ) { clock }
        try {
            block(store)
        } finally {
            job.cancelAndJoin()
        }
    }

    @Test
    fun `ten or more, three days in, and not asked before`() {
        val first = 0L
        assertEquals(true, shouldAskRating(10, first, asked = false, nowMillis = 3 * DAY))
        assertEquals(false, shouldAskRating(9, first, asked = false, nowMillis = 3 * DAY))
        assertEquals(false, shouldAskRating(10, first, asked = false, nowMillis = 3 * DAY - 1))
        assertEquals(false, shouldAskRating(10, first, asked = true, nowMillis = 30 * DAY))
        assertEquals(false, shouldAskRating(10, null, asked = false, nowMillis = 30 * DAY))
    }

    @Test
    fun `it asks once, counting from the first use, across restarts`() {
        run {
            it.used()
            assertEquals(false, it.takeQuestion(50))
        }
        clock += 2 * DAY
        run {
            // Opening again does not start the three days anew.
            it.used()
            assertEquals(false, it.takeQuestion(50))
        }
        clock += DAY
        run {
            assertEquals(false, it.takeQuestion(9))
            assertEquals(true, it.takeQuestion(10))
            assertEquals(false, it.takeQuestion(10))
        }
        clock += 300 * DAY
        run { assertEquals(false, it.takeQuestion(100)) }
    }
}
