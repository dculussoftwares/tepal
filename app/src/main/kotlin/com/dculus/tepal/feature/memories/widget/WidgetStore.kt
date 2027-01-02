package com.dculus.tepal.feature.memories.widget

import android.content.Context
import androidx.core.content.edit
import com.dculus.tepal.core.media.AlbumKey
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

/** Which album each album widget shows. */
class WidgetStore @Inject constructor(@param:ApplicationContext private val context: Context) {
    private val preferences get() = context.getSharedPreferences("widgets", Context.MODE_PRIVATE)

    fun album(widgetId: Int): AlbumKey? {
        val volume = preferences.getString("volume$widgetId", null) ?: return null
        val path = preferences.getString("path$widgetId", null) ?: return null
        return AlbumKey(volume, path)
    }

    fun setAlbum(widgetId: Int, album: AlbumKey) = preferences.edit {
        putString("volume$widgetId", album.volume)
        putString("path$widgetId", album.relativePath)
    }

    fun forget(widgetIds: IntArray) = preferences.edit {
        widgetIds.forEach {
            remove("volume$it")
            remove("path$it")
        }
    }
}
