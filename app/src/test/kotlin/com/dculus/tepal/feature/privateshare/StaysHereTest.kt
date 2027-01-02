package com.dculus.tepal.feature.privateshare

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Photos, names, places and faces must not reach a network or a log from here. */
class StaysHereTest {
    private val sources = File("src/main/kotlin/com/dculus/tepal/feature/privateshare").walk()
        .filter { it.extension == "kt" }.toList()

    private val barred = Regex(
        """java\.net|javax\.net|android\.net\.(?!Uri)|android\.webkit|okhttp|ktor|firebase|HttpURL|Log\.|println\(|printStackTrace""",
    )

    @Test
    fun `no network and no log`() {
        assertTrue(sources.size > 8)
        val found = sources.flatMap { file -> file.readLines().filter(barred::containsMatchIn) }
        assertEquals(emptyList<String>(), found)
    }

    @Test
    fun `statistics hear only that it was used, and roughly how often`() {
        val logged = sources.flatMap { it.readLines() }.map(String::trim).filter { "Stats.log" in it }
        assertEquals(listOf("Stats.log(StatsEvent.FeatureUsed(Feature.PrivateShared, CountRange.of(count)))"), logged)
    }
}
