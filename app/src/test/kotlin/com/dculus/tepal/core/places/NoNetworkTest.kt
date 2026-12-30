package com.dculus.tepal.core.places

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Locations must not be able to leave the phone, or reach a log, from the code that names them. */
class NoNetworkTest {
    private val sources = File("src/main/kotlin/com/dculus/tepal").let { root ->
        root.resolve("core/places").walk().filter { it.extension == "kt" }.toList() +
            listOf("core/media/SpotFiller.kt", "core/media/SpotReader.kt").map(root::resolve)
    }

    private val barred = Regex(
        """java\.net|javax\.net|android\.net\.(?!Uri)|android\.webkit|okhttp|ktor|firebase|core\.stats|Geocoder|HttpURL""",
    )

    @Test
    fun `no network, statistics or online geocoder`() {
        assertTrue(sources.size > 5)
        val found = sources.flatMap { file ->
            file.readLines().filter(barred::containsMatchIn).map { "${file.name}: $it" }
        }
        assertEquals(emptyList<String>(), found)
    }

    @Test
    fun `the only log says nothing about what was read`() {
        val logged = sources.flatMap { it.readLines() }.map(String::trim).filter { "Log." in it || "println(" in it }
        assertEquals(listOf("""Log.w("SpotFiller", "Could not save locations")"""), logged)
    }
}
