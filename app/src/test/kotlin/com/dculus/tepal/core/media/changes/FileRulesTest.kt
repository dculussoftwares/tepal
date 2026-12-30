package com.dculus.tepal.core.media.changes

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FileRulesTest {
    @Test
    fun goodAlbumNames() {
        listOf("Trip", "Summer 2026", "v1.2", "🌸 Garden", "குடும்பம்", "a".repeat(100)).forEach {
            assertNull(it, AlbumNames.problem(it))
        }
        assertEquals("Pictures/குடும்பம்/", AlbumNames.relativePath("குடும்பம்"))
    }

    @Test
    fun badAlbumNames() {
        val bad = mapOf(
            "" to AlbumNameProblem.Empty,
            "   " to AlbumNameProblem.Empty,
            "a/b" to AlbumNameProblem.BadCharacter,
            "a\\b" to AlbumNameProblem.BadCharacter,
            "a:b" to AlbumNameProblem.BadCharacter,
            "why?" to AlbumNameProblem.BadCharacter,
            "a\nb" to AlbumNameProblem.BadCharacter,
            "a\u0000b" to AlbumNameProblem.BadCharacter,
            "a\u007f" to AlbumNameProblem.BadCharacter,
            "." to AlbumNameProblem.DotsOrSpacesAtTheEnds,
            ".." to AlbumNameProblem.DotsOrSpacesAtTheEnds,
            ".hidden" to AlbumNameProblem.DotsOrSpacesAtTheEnds,
            "Trip." to AlbumNameProblem.DotsOrSpacesAtTheEnds,
            "Trip " to AlbumNameProblem.DotsOrSpacesAtTheEnds,
            " Trip" to AlbumNameProblem.DotsOrSpacesAtTheEnds,
            "a".repeat(101) to AlbumNameProblem.TooLong,
            "க".repeat(90) to AlbumNameProblem.TooLong,
        )
        bad.forEach { (name, problem) -> assertEquals(name, problem, AlbumNames.problem(name)) }
    }

    @Test
    fun foldersAllowedPerKind() {
        assertTrue(isAllowedFolder("DCIM/Camera/", isVideo = false))
        assertTrue(isAllowedFolder("Pictures/", isVideo = false))
        assertTrue(isAllowedFolder("Movies/Clips/", isVideo = true))
        assertTrue(isAllowedFolder("Pictures/Trip/", isVideo = true))
        assertFalse(isAllowedFolder("Movies/", isVideo = false))
        assertFalse(isAllowedFolder("Download/", isVideo = false))
        assertFalse(isAllowedFolder("Android/media/com.whatsapp/WhatsApp/Media/", isVideo = true))
        assertFalse(isAllowedFolder("", isVideo = false))
        assertFalse(isAllowedFolder("Pictures/../Download/", isVideo = false))
    }

    @Test
    fun editedNames() {
        assertEquals("IMG_1234_edited.jpg", editedName("IMG_1234.jpg", "jpg", 1))
        assertEquals("IMG_1234_edited_2.jpg", editedName("IMG_1234_edited.jpg", "jpg", 2))
        assertEquals("IMG_1234_edited.jpg", editedName("IMG_1234_edited_7.heic", "jpg", 1))
        assertEquals("scan_edited.png", editedName("scan", "png", 1))
        assertTrue(editedName("க".repeat(100) + ".jpg", "jpg", 12).toByteArray().size <= 200)
    }

    @Test
    fun typeSentToAndroidFollowsTheExtensionSoTheNameSurvives() {
        val types = mapOf("jpg" to "image/jpeg", "png" to "image/png", "mp4" to "video/mp4", "txt" to "text/plain")
        fun mime(name: String, stored: String, video: Boolean = false) = mimeFor(name, stored, video, types::get)

        assertEquals("image/png", mime("a.png", "image/jpeg"))
        assertEquals("image/jpeg", mime("a.JPG", ""))
        assertEquals("image/jpeg", mime("a", "image/jpeg"))
        assertEquals("image/jpeg", mime("a.txt", "image/jpeg"))
        assertEquals("image/x-new", mime("a.new", "image/x-new"))
        assertEquals("image/jpeg", mime("a", ""))
        assertEquals("video/mp4", mime("a", "application/octet-stream", video = true))
    }
}
