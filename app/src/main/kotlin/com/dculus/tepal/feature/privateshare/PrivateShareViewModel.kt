package com.dculus.tepal.feature.privateshare

import android.graphics.Bitmap
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dculus.tepal.core.faces.FaceFinder
import com.dculus.tepal.core.media.MediaItem
import com.dculus.tepal.core.media.MediaRepository
import com.dculus.tepal.core.media.MediaState
import com.dculus.tepal.core.places.PlaceRepository
import com.dculus.tepal.core.stats.CountRange
import com.dculus.tepal.core.stats.Feature
import com.dculus.tepal.core.stats.Stats
import com.dculus.tepal.core.stats.StatsEvent
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.File
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.yield
import kotlinx.coroutines.withContext

/** The largest side of the picture faces are looked for in. */
private const val LOOK_SIDE = 2048

/** The largest side of a preview. */
private const val PREVIEW_SIDE = 1024

/** What will be removed, in the words of these photos. Only ever shown on the screen. */
data class Details(
    val seesPlace: Boolean = true,
    /** False while photos are being read, or when one could not be. */
    val known: Boolean = false,
    val hasPoint: Boolean = false,
    val towns: List<String> = emptyList(),
    val models: List<String> = emptyList(),
)

sealed interface Stage {
    data object Choosing : Stage

    data class Working(val done: Int, val total: Int) : Stage

    /** The copies are made. With nothing to report the chooser opens by itself. */
    data class Ready(val files: List<File>, val failed: List<Failure>, val smaller: Int) : Stage

    data object NoSpace : Stage

    data object NoApp : Stage
}

data class ShareUi(
    val loading: Boolean = true,
    val libraryFailed: Boolean = false,
    /** The photos a clean copy can be made of. */
    val photos: List<MediaItem> = emptyList(),
    val videos: Int = 0,
    val unusable: Int = 0,
    val gone: Int = 0,
    val options: ShareOptions = ShareOptions(),
    val details: Details = Details(),
    val scans: Map<Long, FaceScan> = emptyMap(),
    val finderFailed: Boolean = false,
    val marks: Map<Long, Marks> = emptyMap(),
    val stage: Stage = Stage.Choosing,
) {
    private fun scanOf(item: MediaItem) = scans[item.id]?.takeIf { it.modifiedAt == item.modifiedAtSeconds }

    fun faces(item: MediaItem) = scanOf(item)?.faces

    /** How many photos the finder has been through. */
    val looked: Int get() = photos.count { scanOf(it) != null }

    val found: Int get() = photos.sumOf { faces(it)?.size ?: 0 }

    val notLooked: Int get() = photos.count { scanOf(it)?.let { scan -> scan.faces == null } == true }

    /** With blurring on, not before the finder has been through every photo. */
    val canShare: Boolean
        get() = !loading && photos.isNotEmpty() && stage == Stage.Choosing &&
            (!options.blurFaces || !finderFailed && looked == photos.size)
}

@HiltViewModel
class PrivateShareViewModel internal constructor(
    private val repository: MediaRepository,
    private val places: PlaceRepository,
    private val tools: ShareTools,
    private val saved: SavedStateHandle,
    private val io: CoroutineDispatcher,
) : ViewModel() {
    @Inject
    constructor(repository: MediaRepository, places: PlaceRepository, tools: ShareTools, saved: SavedStateHandle) :
        this(repository, places, tools, saved, Dispatchers.IO)

    private val state = MutableStateFlow(
        ShareUi(
            options = ShareOptions(
                removePlace = saved[PLACE] ?: true,
                removeCamera = saved[CAMERA] ?: true,
                renameFiles = saved[NAMES] ?: true,
                blurFaces = saved[BLUR] ?: false,
            ),
        ),
    )
    val ui: StateFlow<ShareUi> = state.asStateFlow()

    private var ids: List<Long>? = null

    /** By id and modified time. */
    private val facts = HashMap<Pair<Long, Long>, PhotoFacts>()
    private var sharing: Job? = null

    /** The photos chosen before this page opened. Only the first call counts. */
    fun start(chosen: List<Long>) {
        if (ids != null) return
        ids = chosen
        state.update { ui -> ui.copy(marks = chosen.associateWith(::savedMarks).filterValues { it != Marks() }) }
        viewModelScope.launch {
            combine(repository.library, state.map { it.options.blurFaces }.distinctUntilChanged(), ::Pair)
                // A newer library or switch stops the reading between two photos and starts over with what is new.
                .collectLatest { (library, blur) ->
                    when (library) {
                        is MediaState.Ready -> read(chosen, library.items, blur)
                        MediaState.Failed -> state.update { it.copy(loading = false, libraryFailed = true) }
                        else -> Unit
                    }
                }
        }
    }

    private suspend fun read(chosen: List<Long>, library: List<MediaItem>, blur: Boolean) {
        val wanted = chosen.toHashSet()
        val byId = library.filter { it.id in wanted }.associateBy { it.id }
        val items = chosen.mapNotNull(byId::get)
        withContext(io) {
            for (item in items) {
                val key = item.id to item.modifiedAtSeconds
                if (!item.isVideo && key !in facts) facts[key] = tools.pictures.facts(item)
            }
        }
        val stills = items.mapNotNull { item ->
            (facts[item.id to item.modifiedAtSeconds] as? PhotoFacts.Still)?.let { item to it }
        }
        val points = stills.mapNotNull { it.second.point }
        val towns = points.mapNotNull { places.nameAt(it)?.place?.town }.distinct()
        state.update {
            it.copy(
                loading = false,
                libraryFailed = false,
                photos = stills.map { pair -> pair.first },
                videos = items.count(MediaItem::isVideo),
                unusable = items.count { item -> !item.isVideo } - stills.size,
                gone = chosen.size - items.size,
                details = Details(
                    seesPlace = tools.pictures.seesPlace(),
                    known = stills.all { pair -> pair.second.read },
                    hasPoint = points.isNotEmpty(),
                    towns = towns,
                    models = stills.mapNotNull { pair -> pair.second.model }.distinct(),
                ),
            )
        }
        if (blur) lookForFaces()
    }

    private suspend fun lookForFaces() {
        val missing = state.value.let { ui -> ui.photos.filter { ui.faces(it) == null } }
        if (missing.isEmpty()) return
        withContext(io) {
            var finder: FaceFinder? = null
            try {
                finder = try {
                    tools.openFinder()
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Throwable) {
                    // A phone that cannot run the model. Nothing about a photo is in this.
                    state.update { it.copy(finderFailed = true) }
                    return@withContext
                }
                state.update { it.copy(finderFailed = false) }
                for (item in missing) {
                    val faces = try {
                        val picture = tools.pictures.picture(item, LOOK_SIDE)
                        try {
                            finder.find(picture)
                        } finally {
                            picture.recycle()
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        null
                    } catch (_: OutOfMemoryError) {
                        null
                    }
                    state.update { it.copy(scans = it.scans + (item.id to FaceScan(item.modifiedAtSeconds, faces))) }
                    yield()
                }
            } finally {
                finder?.close()
            }
        }
    }

    /** Null when the photo cannot be opened. */
    suspend fun preview(item: MediaItem): Bitmap? = withContext(io) {
        try {
            tools.pictures.picture(item, PREVIEW_SIDE)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        } catch (_: OutOfMemoryError) {
            null
        }
    }

    fun setOptions(options: ShareOptions) {
        if (state.value.stage != Stage.Choosing) return
        saved[PLACE] = options.removePlace
        saved[CAMERA] = options.removeCamera
        saved[NAMES] = options.renameFiles
        saved[BLUR] = options.blurFaces
        state.update { it.copy(options = options) }
    }

    fun setMarks(id: Long, marks: Marks) {
        // Kept across the app being closed, so that a blur the person added does not quietly go away.
        saved["$CLEAR$id"] = marks.clear.toIntArray()
        saved["$SPOTS$id"] = marks.spots.flatMap { listOf(it.x, it.y) }.toFloatArray()
        state.update { it.copy(marks = it.marks + (id to marks)) }
    }

    private fun savedMarks(id: Long): Marks {
        val clear = saved.get<IntArray>("$CLEAR$id")?.toSet().orEmpty()
        val spots = saved.get<FloatArray>("$SPOTS$id")?.toList().orEmpty().chunked(2) { Spot(it[0], it[1]) }
        return Marks(clear, spots)
    }

    fun share() {
        val ui = state.value
        if (!ui.canShare) return
        state.update { it.copy(stage = Stage.Working(0, ui.photos.size)) }
        sharing = viewModelScope.launch {
            // This run's own: a run that is cancelled must not delete the folder of the next one.
            var folder: File? = null
            var keep = false
            try {
                val result = withContext(io) {
                    val target = newShareFolder(tools.cacheDir).also { folder = it }
                    makeCopies(tools.pictures, ui.photos, ui.options, ui.scans, ui.marks, target) { done ->
                        state.update { it.copy(stage = Stage.Working(done, ui.photos.size)) }
                    }
                }
                val stage = when (result) {
                    RunResult.NoSpace -> Stage.NoSpace
                    is RunResult.Finished -> {
                        keep = result.files.isNotEmpty()
                        Stage.Ready(result.files, result.failed, result.smaller)
                    }
                }
                state.update { it.copy(stage = stage) }
            } catch (e: CancellationException) {
                throw e
            } catch (_: java.io.IOException) {
                state.update { it.copy(stage = Stage.NoSpace) }
            } finally {
                if (!keep) folder?.deleteRecursively()
            }
        }
    }

    /** Stops the work, or puts away what it found. */
    fun cancel() {
        sharing?.cancel()
        state.update { it.copy(stage = Stage.Choosing) }
    }

    /** The chooser is open. The copies stay: the app that gets them may still read them. */
    fun opened(count: Int) {
        Stats.log(StatsEvent.FeatureUsed(Feature.PrivateShared, CountRange.of(count)))
        state.update { it.copy(stage = Stage.Choosing) }
    }

    fun noApp() = state.update { it.copy(stage = Stage.NoApp) }

    private companion object {
        const val PLACE = "removePlace"
        const val CAMERA = "removeCamera"
        const val NAMES = "renameFiles"
        const val BLUR = "blurFaces"
        const val CLEAR = "clear-"
        const val SPOTS = "spots-"
    }
}
