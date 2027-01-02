package com.dculus.tepal.feature.memories.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.util.Size
import android.widget.RemoteViews
import com.dculus.tepal.R
import com.dculus.tepal.core.data.SettingsStore
import com.dculus.tepal.core.data.ThemeChoice
import com.dculus.tepal.core.media.MediaItem
import com.dculus.tepal.core.media.MediaRepository
import com.dculus.tepal.core.media.MediaState
import com.dculus.tepal.core.media.PhotoAccess
import com.dculus.tepal.core.memories.MemoriesRepository
import com.dculus.tepal.core.memories.Memory
import com.dculus.tepal.core.memories.OpenRequest
import com.dculus.tepal.feature.memories.placeOrDate
import com.dculus.tepal.feature.memories.yearsAgo
import dagger.Lazy
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.filterNot
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** The ids of the widgets on the home screen. Asking reads nothing else. */
internal class WidgetIds(val memories: IntArray, val albums: IntArray) {
    val isEmpty get() = memories.isEmpty() && albums.isEmpty()
}

internal fun Context.widgetIds(): WidgetIds {
    val manager = getSystemService(AppWidgetManager::class.java) ?: return WidgetIds(IntArray(0), IntArray(0))
    fun ids(provider: Class<*>) = manager.getAppWidgetIds(ComponentName(this, provider)) ?: IntArray(0)
    return WidgetIds(ids(OnThisDayWidget::class.java), ids(AlbumWidget::class.java))
}

/** Draws every widget afresh. Reads nothing when there is none. */
@Singleton
class WidgetUpdater internal constructor(
    private val context: Context,
    private val media: Lazy<MediaRepository>,
    private val memories: Lazy<MemoriesRepository>,
    private val settings: Lazy<SettingsStore>,
    private val store: WidgetStore,
    private val dispatcher: CoroutineDispatcher,
    /** Null when the photo has gone or cannot be read. */
    private val picture: (MediaItem, Int, Int) -> Bitmap?,
) {
    @Inject constructor(
        @ApplicationContext context: Context,
        media: Lazy<MediaRepository>,
        memories: Lazy<MemoriesRepository>,
        settings: Lazy<SettingsStore>,
        store: WidgetStore,
    ) : this(context, media, memories, settings, store, Dispatchers.IO, { item, width, height ->
        try {
            context.contentResolver.loadThumbnail(item.uri, Size(width, height), null)
        } catch (_: Exception) {
            null
        }
    })

    /** One at a time: the last change must be the one that stays. */
    private val updating = Mutex()

    suspend fun update() = withContext(dispatcher) {
        updating.withLock {
            val ids = context.widgetIds()
            if (ids.isEmpty) return@withLock
            try {
                draw(ids)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // The widget keeps what it had; the next update tries again.
            }
        }
    }

    private suspend fun draw(ids: WidgetIds) {
        val manager = context.getSystemService(AppWidgetManager::class.java)
        val theme = settings.get().settings.filterNotNull().first().theme
        val repository = media.get()
        repository.onAccessMayHaveChanged()
        val access = repository.access.value
        if (ids.memories.isNotEmpty()) {
            val now = withTimeoutOrNull(WAIT_MILLIS) { memories.get().now() } ?: return
            val choice = onThisDayChoice(access, now)
            ids.memories.forEach { id ->
                manager.updateAppWidget(id, memoriesViews(manager, id, choice, now.week, theme))
            }
        }
        if (ids.albums.isNotEmpty()) {
            val library = if (access == PhotoAccess.None) {
                MediaState.Ready(emptyList())
            } else {
                withTimeoutOrNull(WAIT_MILLIS) { repository.library.filterNot { it == MediaState.Loading }.first() }
            }
            val items = (library as? MediaState.Ready)?.items ?: return
            ids.albums.forEach { id ->
                val album = store.album(id)
                val choice = albumChoice(access, items, album, LocalDate.now())
                manager.updateAppWidget(id, albumViews(manager, id, choice, theme))
            }
        }
    }

    private fun memoriesViews(
        manager: AppWidgetManager,
        id: Int,
        choice: WidgetChoice<Pair<Memory, MediaItem>>,
        week: Boolean,
        theme: ThemeChoice,
    ): RemoteViews {
        val size = size(manager, id)
        val found = (choice as? WidgetChoice.Pictures)?.candidates?.firstNotNullOfOrNull { (memory, item) ->
            read(item, size)?.let { memory to it }
        }
        if (found == null) {
            val words = if (choice == WidgetChoice.NoAccess) R.string.widget_open else R.string.widget_nothing
            return context.messageViews(context.getString(words), theme, context.openApp(id, null))
        }
        val (memory, bitmap) = found
        val title = context.resources.yearsAgo(memory.yearsAgo)
        val place = memory.placeOrDate(context.resources.configuration.locales[0])
        val under = if (week) context.getString(R.string.widget_week, place) else place
        val name = context.getString(if (week) R.string.memories_week else R.string.memories_title)
        return context.photoViews(
            bitmap,
            title,
            under,
            context.getString(R.string.widget_description, name, "$title, $place"),
            context.openApp(id, OpenRequest.Memory(memory.yearsAgo)),
        )
    }

    private fun albumViews(
        manager: AppWidgetManager,
        id: Int,
        choice: WidgetChoice<MediaItem>,
        theme: ThemeChoice,
    ): RemoteViews {
        val size = size(manager, id)
        val found = (choice as? WidgetChoice.Pictures)?.candidates?.firstNotNullOfOrNull { item ->
            read(item, size)?.let { item to it }
        }
        if (found == null) {
            val words = if (choice == WidgetChoice.NoAccess) R.string.widget_open else R.string.widget_album_empty
            return context.messageViews(context.getString(words), theme, context.openApp(id, null))
        }
        val (item, bitmap) = found
        return context.photoViews(
            bitmap,
            title = null,
            subtitle = null,
            description = item.albumName,
            onClick = context.openApp(id, OpenRequest.Photo(item.id, item.album)),
        )
    }

    private fun read(item: MediaItem, size: Size): Bitmap? {
        val source = picture(item, size.width, size.height) ?: return null
        val radius = CORNER_DP * context.resources.displayMetrics.density
        return roundedPicture(source, size.width, size.height, radius)
    }

    /** The widget's size in pixels on an upright phone, kept small: a widget may only carry so much. */
    private fun size(manager: AppWidgetManager, id: Int): Size {
        val options = manager.getAppWidgetOptions(id)
        val width = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH).takeIf { it > 0 } ?: DEFAULT_WIDTH_DP
        val height = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT).takeIf { it > 0 } ?: DEFAULT_HEIGHT_DP
        val density = context.resources.displayMetrics.density
        val scale = minOf(density, MOST_PIXELS / maxOf(width, height).toFloat())
        return Size((width * scale).toInt().coerceAtLeast(1), (height * scale).toInt().coerceAtLeast(1))
    }

    private companion object {
        const val WAIT_MILLIS = 30_000L
        const val CORNER_DP = 36f
        const val MOST_PIXELS = 720
        const val DEFAULT_WIDTH_DP = 320
        const val DEFAULT_HEIGHT_DP = 180
    }
}
