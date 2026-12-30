package com.dculus.tepal.core.media

import android.Manifest.permission.ACCESS_MEDIA_LOCATION
import android.Manifest.permission.READ_EXTERNAL_STORAGE
import android.Manifest.permission.READ_MEDIA_IMAGES
import android.Manifest.permission.READ_MEDIA_VIDEO
import android.Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
import android.annotation.SuppressLint
import android.os.Build

/** Which photo permissions exist on which Android version, and what a set of grants amounts to. */
@SuppressLint("InlinedApi") // The newer names are only used on the versions that have them.
object PhotoPermissions {
    fun accessFor(sdk: Int, isGranted: (String) -> Boolean): PhotoAccess {
        if (sdk < Build.VERSION_CODES.TIRAMISU) {
            return if (isGranted(READ_EXTERNAL_STORAGE)) PhotoAccess.All else PhotoAccess.None
        }
        val images = isGranted(READ_MEDIA_IMAGES)
        val videos = isGranted(READ_MEDIA_VIDEO)
        val selected = canChooseSome(sdk) && isGranted(READ_MEDIA_VISUAL_USER_SELECTED)
        return when {
            images && videos -> PhotoAccess.All
            images || videos || selected -> PhotoAccess.Partial
            else -> PhotoAccess.None
        }
    }

    /** Android 14 added the dialog choice to share only some photos. */
    fun canChooseSome(sdk: Int): Boolean = sdk >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE

    /**
     * One request shows one dialog. ACCESS_MEDIA_LOCATION rides along with it, so copies can keep
     * the location; access does not depend on it.
     */
    fun toRequest(sdk: Int): List<String> = buildList {
        if (sdk < Build.VERSION_CODES.TIRAMISU) {
            add(READ_EXTERNAL_STORAGE)
        } else {
            add(READ_MEDIA_IMAGES)
            add(READ_MEDIA_VIDEO)
            if (canChooseSome(sdk)) add(READ_MEDIA_VISUAL_USER_SELECTED)
        }
        add(ACCESS_MEDIA_LOCATION)
    }

    /** The permission whose "may we ask again" answer stands for the whole request. */
    fun primary(sdk: Int): String =
        if (sdk < Build.VERSION_CODES.TIRAMISU) READ_EXTERNAL_STORAGE else READ_MEDIA_IMAGES
}
