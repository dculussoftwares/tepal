package com.dculus.tepal.core.clearer

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Photos must not be able to leave the phone, or reach a log or the statistics. */
class ClearerStaysHereTest {
    private val root = File("src/main/kotlin/com/dculus/tepal")
    private val engine = root.resolve("core/clearer").walk().filter { it.extension == "kt" }.toList()
    private val screens = root.resolve("feature/clearer").walk().filter { it.extension == "kt" }.toList()

    private fun found(files: List<File>, what: String) = files.flatMap { file ->
        file.readLines().filter(Regex(what)::containsMatchIn).map { "${file.name}: $it" }
    }

    @Test
    fun `no network`() {
        assertTrue(engine.size >= 5 && screens.size >= 3)
        val network = """java\.net|javax\.net|android\.net\.(?!Uri)|android\.webkit|okhttp|ktor|firebase|HttpURL|play\.core"""
        assertEquals(emptyList<String>(), found(engine + screens, network))
    }

    @Test
    fun `no logs, and only kinds of errors are counted`() {
        assertEquals(emptyList<String>(), found(engine + screens, """Log\.[a-z]|println\(|printStackTrace"""))
        assertEquals(emptyList<String>(), found(engine, """core\.stats"""))
        val counted = found(screens, """Stats\.log""").map { it.substringAfter("Stats.log") }
        assertEquals(listOf("(StatsEvent.ErrorSeen(result.error.type))"), counted)
    }
}
