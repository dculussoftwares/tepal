package com.dculus.tepal.feature.memories.widget

import android.app.Application
import android.appwidget.AppWidgetManager
import android.content.Context
import android.graphics.Bitmap
import android.view.View
import android.widget.TextView
import androidx.core.graphics.createBitmap
import androidx.work.Configuration
import androidx.work.Worker
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import androidx.work.testing.WorkManagerTestInitHelper
import com.dculus.tepal.R
import com.dculus.tepal.core.data.SettingsStore
import com.dculus.tepal.core.faces.FakeFaceRepository
import com.dculus.tepal.core.media.MediaState
import com.dculus.tepal.core.media.PhotoAccess
import com.dculus.tepal.core.memories.FakePlaces
import com.dculus.tepal.core.memories.HiddenStore
import com.dculus.tepal.core.memories.HiddenThing
import com.dculus.tepal.core.memories.MemoriesRepository
import com.dculus.tepal.core.memories.OpenRequest
import com.dculus.tepal.core.memories.Today
import com.dculus.tepal.core.memories.taken
import com.dculus.tepal.feature.photos.FakeRepository
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

/** Draws into widgets as Android would, so that a layout or call a widget cannot use shows up here. */
@RunWith(RobolectricTestRunner::class)
class WidgetUpdaterTest {
    @get:Rule val folder = TemporaryFolder()

    private val context: Application get() = RuntimeEnvironment.getApplication()
    private val scope = CoroutineScope(Job() + Dispatchers.Default)
    private val photo = taken(1, "2026-01-02")
    private val media = FakeRepository().apply { library.value = MediaState.Ready(listOf(photo)) }
    private val store by lazy { HiddenStore({ File(folder.root, "memories.preferences_pb") }, scope) }
    private val settings by lazy { SettingsStore({ File(folder.root, "settings.preferences_pb") }, scope) }
    private var readable = true

    private val updater by lazy {
        val memories = MemoriesRepository(
            media, store, MutableStateFlow(false), FakePlaces(), FakeFaceRepository(), scope, Dispatchers.Default,
        ) { Today(LocalDate.parse("2027-01-02"), ZoneId.systemDefault()) }
        WidgetUpdater(context, { media }, { memories }, { settings }, WidgetStore(context), Dispatchers.Default) { _, w, h ->
            if (readable) createBitmap(w, h, Bitmap.Config.ARGB_8888) else null
        }
    }

    private val widgets by lazy { shadowOf(AppWidgetManager.getInstance(context)) }

    /** Adding a widget asks for an update. Here that work must do nothing: the test draws by itself. */
    @Before
    fun work() = WorkManagerTestInitHelper.initializeTestWorkManager(
        context,
        Configuration.Builder().setWorkerFactory(
            object : WorkerFactory() {
                override fun createWorker(appContext: Context, workerClassName: String, workerParameters: WorkerParameters) =
                    object : Worker(appContext, workerParameters) {
                        override fun doWork() = Result.success()
                    }
            },
        ).build(),
    )

    @After
    fun stop() {
        scope.cancel()
    }

    private fun add(provider: Class<out PhotoWidget>) = widgets.createWidget(provider, R.layout.widget_photo)

    private fun View.words(id: Int) = findViewById<TextView>(id).takeIf { it.visibility == View.VISIBLE }?.text?.toString()

    @Test
    fun `the photo with how long ago, and no longer once it is hidden`() = runBlocking {
        val id = add(OnThisDayWidget::class.java)

        updater.update()
        assertEquals("1 year ago", widgets.getViewFor(id).findViewById<TextView>(R.id.widget_title).text.toString())

        store.hide(HiddenThing.day(LocalDate.parse("2026-01-02")))
        updater.update()
        assertEquals(context.getString(R.string.widget_nothing), widgets.getViewFor(id).words(R.id.widget_message))
    }

    @Test
    fun `a photo that cannot be read and lost access leave only words`() = runBlocking {
        val id = add(OnThisDayWidget::class.java)
        readable = false

        updater.update()
        assertEquals(context.getString(R.string.widget_nothing), widgets.getViewFor(id).words(R.id.widget_message))

        media.access.value = PhotoAccess.None
        updater.update()
        assertEquals(context.getString(R.string.widget_open), widgets.getViewFor(id).words(R.id.widget_message))
    }

    @Test
    fun `the album widget shows its album`() = runBlocking {
        val id = add(AlbumWidget::class.java)

        updater.update()
        assertEquals(context.getString(R.string.widget_album_empty), widgets.getViewFor(id).words(R.id.widget_message))

        WidgetStore(context).setAlbum(id, photo.album)
        updater.update()
        val view = widgets.getViewFor(id)
        assertEquals(View.VISIBLE, view.findViewById<View>(R.id.widget_picture).visibility)
        assertEquals(null, view.words(R.id.widget_message))
    }

    @Test
    fun `a tap brings back the page it asked for`() {
        fun opened(widget: Int, request: OpenRequest): OpenRequest? =
            openRequestOf(shadowOf(context.openApp(widget, request)).savedIntent)

        assertEquals(OpenRequest.Memory(3), opened(1, OpenRequest.Memory(3)))
        assertEquals(OpenRequest.Photo(1, photo.album), opened(2, OpenRequest.Photo(1, photo.album)))
    }
}
