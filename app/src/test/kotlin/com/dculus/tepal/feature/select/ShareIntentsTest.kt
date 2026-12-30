package com.dculus.tepal.feature.select

import android.content.Intent
import android.net.Uri
import android.os.Parcel
import com.dculus.tepal.core.media.item
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ShareIntentsTest {
    @Test
    fun `the type is as narrow as fits them all`() {
        assertEquals("image/jpeg", commonMimeType(listOf("image/jpeg", "image/jpeg")))
        assertEquals("image/*", commonMimeType(listOf("image/jpeg", "image/png")))
        assertEquals("video/*", commonMimeType(listOf("video/mp4", "video/quicktime")))
        assertEquals("*/*", commonMimeType(listOf("image/jpeg", "video/mp4")))
    }

    private fun inner(chooser: Intent) = chooser.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)!!

    @Test
    fun `several items go with permission to read every one`() {
        val items = listOf(item(1), item(2), item(3, video = true))

        val send = inner(shareIntent(items))

        assertEquals(Intent.ACTION_SEND_MULTIPLE, send.action)
        assertEquals("*/*", send.type)
        assertEquals(items.map { it.uri }, send.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java))
        assertEquals(items.map { it.uri }, (0 until send.clipData!!.itemCount).map { send.clipData!!.getItemAt(it).uri })
        assertTrue(send.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
    }

    @Test
    fun `one item is sent on its own`() {
        val send = inner(shareIntent(listOf(item(1))))

        assertEquals(Intent.ACTION_SEND, send.action)
        assertEquals("image/jpeg", send.type)
        assertEquals(item(1).uri, send.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java))
    }

    @Test
    fun `the largest share leaves room in Android's transaction`() {
        // Long ids and a named SD card make the longest addresses.
        val items = (1L..SHARE_LIMIT).map { item(1_000_000_000_000 + it, volume = "1234-abcd") }
        val parcel = Parcel.obtain()

        shareIntent(items).writeToParcel(parcel, 0)

        assertTrue("${parcel.dataSize()} bytes", parcel.dataSize() < 500_000)
        parcel.recycle()
    }
}
