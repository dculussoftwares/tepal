package com.dculus.tepal.feature.phototext

import android.content.ClipData
import android.content.ClipDescription
import android.os.Build
import android.os.PersistableBundle
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.Clipboard

/** Marks everything copied as private, so that Android 13 and newer do not show the words in their preview. */
internal class PrivateClipboard(private val real: Clipboard) : Clipboard by real {
    override suspend fun setClipEntry(clipEntry: ClipEntry?) {
        clipEntry?.clipData?.description?.let { about ->
            about.extras = (about.extras ?: PersistableBundle()).apply { putBoolean(PRIVATE, true) }
        }
        real.setClipEntry(clipEntry)
    }

    suspend fun copy(text: String) = setClipEntry(ClipEntry(ClipData.newPlainText("", text)))

    private companion object {
        val PRIVATE = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ClipDescription.EXTRA_IS_SENSITIVE
        } else {
            // Some keyboards on older phones follow it too.
            "android.content.extra.IS_SENSITIVE"
        }
    }
}
