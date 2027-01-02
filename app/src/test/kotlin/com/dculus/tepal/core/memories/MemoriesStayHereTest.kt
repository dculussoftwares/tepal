package com.dculus.tepal.core.memories

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** What was shown or hidden must not leave the phone, or reach a log or the statistics. */
class MemoriesStayHereTest {
    @Test
    fun `no network, statistics or logs`() {
        val root = File("src/main/kotlin/com/dculus/tepal")
        val sources = listOf("core/memories", "feature/memories")
            .flatMap { root.resolve(it).walk().filter { file -> file.extension == "kt" }.toList() }
        val barred = Regex("""java\.net|javax\.net|okhttp|firebase|core\.stats|Log\.|println\(""")

        assertTrue(sources.size > 10)
        val found = sources.flatMap { file ->
            file.readLines().filter(barred::containsMatchIn).map { "${file.name}: $it" }
        }
        assertEquals(emptyList<String>(), found)
    }
}
