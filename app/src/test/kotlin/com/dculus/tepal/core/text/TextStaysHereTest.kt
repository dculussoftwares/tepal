package com.dculus.tepal.core.text

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The text of a photo must not leave the phone by itself, be kept, or reach a log or the statistics. */
class TextStaysHereTest {
    private val sources = listOf("core/text", "feature/phototext").flatMap { folder ->
        File("src/main/kotlin/com/dculus/tepal/$folder").walk().filter { it.extension == "kt" }
    }

    private fun lines(barred: Regex) = sources.flatMap { file ->
        file.readLines().filter(barred::containsMatchIn).map { "${file.name}: ${it.trim()}" }
    }

    @Test
    fun `no network and no statistics`() {
        assertTrue(sources.size > 8)
        val online = Regex("""java\.net|javax\.net|android\.net\.(?!Uri)|android\.webkit|okhttp|ktor|firebase|core\.stats|HttpURL|play\.core""")
        assertEquals(emptyList<String>(), lines(online))
    }

    @Test
    fun `nothing is written down`() {
        val storage = Regex("""androidx\.room|core\.data|datastore|SharedPreferences|java\.io\.File|FileOutputStream|openOutputStream|rememberSaveable|handle\[""")
        assertEquals(emptyList<String>(), lines(storage))
    }

    @Test
    fun `nothing is logged`() {
        assertEquals(emptyList<String>(), lines(Regex("""\bLog\.|println\(|printStackTrace""")))
    }

    @Test
    fun `another app gets a find only through a tap that opens it`() {
        val opens = lines(Regex("""Intent\.ACTION_"""))
        assertEquals(3, opens.size)
        assertTrue(opens.all { "ACTION_DIAL" in it || "ACTION_SENDTO" in it || "ACTION_VIEW" in it })
    }
}
