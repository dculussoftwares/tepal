package com.dculus.tepal.core.media

import android.Manifest.permission.ACCESS_MEDIA_LOCATION
import android.Manifest.permission.READ_EXTERNAL_STORAGE
import android.Manifest.permission.READ_MEDIA_IMAGES
import android.Manifest.permission.READ_MEDIA_VIDEO
import android.Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhotoPermissionsTest {
    private fun access(sdk: Int, vararg granted: String) =
        PhotoPermissions.accessFor(sdk) { it in granted }

    @Test
    fun `Android 11 and 12 are all or nothing, decided by storage`() {
        for (sdk in 30..32) {
            assertEquals(PhotoAccess.All, access(sdk, READ_EXTERNAL_STORAGE))
            assertEquals(PhotoAccess.None, access(sdk))
            // Permissions that do not exist yet count for nothing.
            assertEquals(PhotoAccess.None, access(sdk, READ_MEDIA_IMAGES, READ_MEDIA_VIDEO))
        }
    }

    @Test
    fun `Android 13 uses the media permissions, not storage`() {
        assertEquals(PhotoAccess.All, access(33, READ_MEDIA_IMAGES, READ_MEDIA_VIDEO))
        assertEquals(PhotoAccess.Partial, access(33, READ_MEDIA_IMAGES))
        assertEquals(PhotoAccess.Partial, access(33, READ_MEDIA_VIDEO))
        assertEquals(PhotoAccess.None, access(33, READ_EXTERNAL_STORAGE))
        assertEquals(PhotoAccess.None, access(33, READ_MEDIA_VISUAL_USER_SELECTED))
    }

    @Test
    fun `Android 14 and later know all, some and none`() {
        for (sdk in 34..37) {
            val all = access(sdk, READ_MEDIA_IMAGES, READ_MEDIA_VIDEO, READ_MEDIA_VISUAL_USER_SELECTED)
            assertEquals(PhotoAccess.All, all)
            assertEquals(PhotoAccess.Partial, access(sdk, READ_MEDIA_VISUAL_USER_SELECTED))
            assertEquals(PhotoAccess.None, access(sdk, ACCESS_MEDIA_LOCATION))
        }
    }

    @Test
    fun `choosing some is offered only from Android 14`() {
        assertFalse(PhotoPermissions.canChooseSome(30))
        assertFalse(PhotoPermissions.canChooseSome(33))
        assertTrue(PhotoPermissions.canChooseSome(34))
    }

    @Test
    fun `each version asks for the permissions it has`() {
        assertEquals(listOf(READ_EXTERNAL_STORAGE, ACCESS_MEDIA_LOCATION), PhotoPermissions.toRequest(32))
        assertEquals(
            listOf(READ_MEDIA_IMAGES, READ_MEDIA_VIDEO, ACCESS_MEDIA_LOCATION),
            PhotoPermissions.toRequest(33),
        )
        assertEquals(
            listOf(READ_MEDIA_IMAGES, READ_MEDIA_VIDEO, READ_MEDIA_VISUAL_USER_SELECTED, ACCESS_MEDIA_LOCATION),
            PhotoPermissions.toRequest(34),
        )
    }
}
