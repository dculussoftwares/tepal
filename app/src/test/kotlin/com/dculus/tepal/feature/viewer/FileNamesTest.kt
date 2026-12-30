package com.dculus.tepal.feature.viewer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FileNamesTest {
    private fun problem(base: String, siblings: List<String> = emptyList()) =
        FileNames.problem("IMG_1.jpg", base, siblings)

    @Test
    fun `keeps the extension`() {
        assertEquals("Hills.jpg", FileNames.rename("IMG_1.jpg", " Hills "))
        assertEquals("a.b.tar.gz", FileNames.rename("x.gz", "a.b.tar"))
        assertEquals("plain", FileNames.rename("noext", "plain"))
        assertEquals("", FileNames.extension(".hidden"))
    }

    @Test
    fun `rejects bad names`() {
        assertEquals(NameProblem.Empty, problem("   "))
        for (bad in listOf("a/b", "a\\b", "a:b", "a*b", "a?b", "a\"b", "a<b", "a>b", "a|b", "a\nb", "a\u0000b")) {
            assertEquals(bad, NameProblem.BadCharacter, problem(bad))
        }
        assertEquals(NameProblem.Hidden, problem(".secret"))
        assertEquals(NameProblem.Hidden, problem(".."))
    }

    @Test
    fun `the length limit counts bytes, not letters`() {
        assertNull(problem("a".repeat(251)))
        assertEquals(NameProblem.TooLong, problem("a".repeat(252)))
        assertEquals(NameProblem.TooLong, problem("த".repeat(90)))
    }

    @Test
    fun `clashes ignore case`() {
        assertEquals(NameProblem.Taken, problem("hills", listOf("Hills.JPG")))
        assertNull(problem("hills", listOf("hills.png")))
    }

    @Test
    fun `the current name is fine, and so is a change of case`() {
        assertNull(problem("IMG_1", listOf("other.jpg")))
        assertNull(problem("img_1"))
    }
}
