package com.dculus.tepal.core.media

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class WhatsAppTest {
    @Test
    fun `knows WhatsApp's folders, old and new, ordinary and business`() {
        listOf(
            "Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Images/",
            "Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Images/Sent/",
            "Android/media/com.whatsapp.w4b/WhatsApp Business/Media/WhatsApp Business Images/",
            "WhatsApp/Media/WhatsApp Video/",
            "Pictures/WhatsApp/",
        ).forEach { assertTrue(it, isWhatsApp(it)) }
    }

    @Test
    fun `leaves other folders alone, including ones only named after it`() {
        listOf("DCIM/Camera/", "Pictures/Trip/", "Pictures/WhatsApp memories/", "Download/", "").forEach {
            assertFalse(it, isWhatsApp(it))
        }
    }

    @Test
    fun `filtering keeps the order and the item being looked at`() {
        val whatsApp = "Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Images/"
        val items = listOf(item(1), item(2, path = whatsApp), item(3), item(4, path = whatsApp))

        assertEquals(listOf(1L, 3L), items.withoutWhatsApp().map { it.id })
        assertEquals(listOf(1L, 3L, 4L), items.withoutWhatsApp(keepId = 4).map { it.id })
    }
}
