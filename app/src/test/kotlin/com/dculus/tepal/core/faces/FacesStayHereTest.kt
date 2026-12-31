package com.dculus.tepal.core.faces

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Faces must not be able to leave the phone, or reach a log or the statistics. */
class FacesStayHereTest {
    private val sources = File("src/main/kotlin/com/dculus/tepal").let { root ->
        root.resolve("core/faces").walk().filter { it.extension == "kt" }.toList() +
            listOf("core/data/Faces.kt", "core/ui/FaceImage.kt").map(root::resolve)
    }

    private val barred = Regex(
        """java\.net|javax\.net|android\.net\.(?!Uri)|android\.webkit|okhttp|ktor|firebase|core\.stats|HttpURL|play\.core""",
    )

    @Test
    fun `no network or statistics, and only one file may ask Google Play for the models`() {
        assertTrue(sources.size > 10 && sources.all { it.isFile })
        val found = sources.filter { it.name != "PlayFaceModels.kt" }.flatMap { file ->
            file.readLines().filter(barred::containsMatchIn).map { "${file.name}: $it" }
        }
        assertEquals(emptyList<String>(), found)
    }

    @Test
    fun `that file knows nothing about photos and people, and uses only Play's asset packs`() {
        val lines = sources.single { it.name == "PlayFaceModels.kt" }.readLines()
        val online = lines.filter(barred::containsMatchIn).filterNot { it.startsWith("import com.google.android.play.core.assetpacks.") }
        assertEquals(emptyList<String>(), online)
        assertEquals(emptyList<String>(), lines.filter { Regex("""core\.(media|data)|MediaItem|FaceDao|FaceStore""").containsMatchIn(it) })
    }

    @Test
    fun `the only log says nothing about what was found`() {
        val logged = sources.flatMap { it.readLines() }.map(String::trim)
            .filter { "Log." in it || "println(" in it || "printStackTrace" in it }
        assertEquals(listOf("""Log.w("FaceScanner", "Could not save faces")"""), logged)
    }
}
