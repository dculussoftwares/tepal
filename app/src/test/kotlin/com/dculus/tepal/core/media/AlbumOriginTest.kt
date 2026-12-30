package com.dculus.tepal.core.media

import org.junit.Assert.assertEquals
import org.junit.Test

class AlbumOriginTest {
    @Test
    fun `folders the person made are theirs`() {
        for (path in listOf("Pictures/Holiday/", "Pictures/Family/2025/", "Trip to Ooty/")) {
            assertEquals(path, AlbumOrigin.Mine, originOf(path))
        }
    }

    @Test
    fun `camera, screenshots, downloads and app folders are not`() {
        val paths = listOf(
            "DCIM/Camera/", "Pictures/Screenshots/", "DCIM/Screenshots/", "Download/", "Pictures/",
            "Pictures/Instagram/", "Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Images/",
            "Movies/", "Movies/Recordings/", "WhatsApp/Media/", "",
        )
        for (path in paths) {
            assertEquals(path, AlbumOrigin.FromApp, originOf(path))
        }
    }
}
