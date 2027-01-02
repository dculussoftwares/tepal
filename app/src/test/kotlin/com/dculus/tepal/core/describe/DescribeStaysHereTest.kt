package com.dculus.tepal.core.describe

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** What photos show, and the words searched for, must not be able to leave the phone or reach a log or the statistics. */
class DescribeStaysHereTest {
    private val root = File("src/main/kotlin/com/dculus/tepal")
    private val core = root.resolve("core/describe").walk().filter { it.extension == "kt" }.toList()
    private val sources = core + root.resolve("feature/search").walk().filter { it.extension == "kt" } +
        listOf("core/data/PhotoMeanings.kt", "core/data/Scrub.kt", "core/models/ScanTurn.kt").map(root::resolve)

    private val barred = Regex(
        """java\.net|javax\.net|android\.net\.(?!Uri)|android\.webkit|okhttp|ktor|firebase|core\.stats|HttpURL|play\.core""",
    )

    private fun File.linesWith(what: Regex) = readLines().filter(what::containsMatchIn).map { "$name: $it" }

    @Test
    fun `no network or statistics`() {
        assertTrue(core.size > 6 && sources.all { it.isFile })
        assertEquals(emptyList<String>(), sources.flatMap { it.linesWith(barred) })
    }

    @Test
    fun `the only way to Google Play is the pack, which knows nothing about photos or words`() {
        val pack = root.resolve("core/models/PlayModelPack.kt")
        val online = pack.linesWith(barred).filterNot { "import com.google.android.play.core.assetpacks." in it }
        assertEquals(emptyList<String>(), online)
        assertEquals(emptyList<String>(), pack.linesWith(Regex("""core\.(media|data|describe)|MediaItem|PhotoMeaning""")))
    }

    @Test
    fun `the only log says nothing about what was found or searched for`() {
        val logged = sources.flatMap { it.readLines() }.map(String::trim)
            .filter { "Log." in it || "println(" in it || "printStackTrace" in it }
        assertEquals(listOf("""Log.w("PhotoScanner", "Could not go on")"""), logged)
    }

    @Test
    fun `it is not counted, not even that it is on`() {
        val stats = root.resolve("core/stats").walk().filter { it.extension == "kt" } + root.resolve("navigation/ScreenStats.kt")
        assertEquals(emptyList<String>(), stats.flatMap { it.linesWith(Regex("""(?i)settings\.describe|DescribeRepository|DescribeState|core\.describe""")) }.toList())
    }
}
