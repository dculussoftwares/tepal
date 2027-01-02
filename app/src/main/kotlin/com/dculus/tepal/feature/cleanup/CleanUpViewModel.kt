package com.dculus.tepal.feature.cleanup

import android.os.SystemClock
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dculus.tepal.core.data.PhotoPrint
import com.dculus.tepal.core.data.PhotoPrintDao
import com.dculus.tepal.core.media.AppVisibility
import com.dculus.tepal.core.media.DigestMemory
import com.dculus.tepal.core.media.MediaItem
import com.dculus.tepal.core.media.MediaRepository
import com.dculus.tepal.core.media.MediaState
import com.dculus.tepal.core.media.PhotoAccess
import com.dculus.tepal.core.media.PrintFiller
import com.dculus.tepal.core.media.PrintReader
import com.dculus.tepal.core.media.isScreenshotFolder
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield

private const val PUBLISH_MILLIS = 1_500L
private const val REMOVE_AT_ONCE = 500

internal sealed interface CleanUpState {
    data object Loading : CleanUpState

    data object NoAccess : CleanUpState

    data object Failed : CleanUpState

    /** [read] of [toRead] files have been looked at; equal once done. */
    data class Content(
        val findings: Findings,
        val items: Map<Long, MediaItem>,
        val read: Int,
        val toRead: Int,
        val partial: Boolean,
        /** False when copies cannot be told apart from photos that lost their location. */
        val canProveCopies: Boolean = true,
    ) : CleanUpState {
        val reading get() = read < toRead
    }
}

/** What was shown as identical: every one of [members] held [digest]. */
private data class Offer(val digest: String, val members: List<Long>)

/** Looks for things to clean up while the page is open and the app is on screen. It never changes a file. */
@HiltViewModel
internal class CleanUpViewModel(
    private val repository: MediaRepository,
    visibility: AppVisibility,
    private val reader: PrintReader,
    private val dao: PhotoPrintDao,
    private val memory: DigestMemory,
    private val io: CoroutineDispatcher,
    private val now: () -> Long,
    private val ticks: () -> Long,
) : ViewModel() {
    @Inject constructor(
        repository: MediaRepository,
        visibility: AppVisibility,
        reader: PrintReader,
        dao: PhotoPrintDao,
        memory: DigestMemory,
    ) : this(
        repository, visibility, reader, dao, memory, Dispatchers.IO, System::currentTimeMillis,
        SystemClock::elapsedRealtime,
    )

    private val mutableState = MutableStateFlow<CleanUpState>(CleanUpState.Loading)
    val state = mutableState.asStateFlow()

    private val prints = ConcurrentHashMap<Long, PhotoPrint>()
    private val offered = ConcurrentHashMap<Long, Offer>()

    /** Versions that would not open, not tried again until the page is opened anew. */
    private val unreadable = ConcurrentHashMap.newKeySet<Pair<Long, Long>>()

    init {
        viewModelScope.launch {
            combine(repository.access, repository.library, visibility.visible) { access, library, visible ->
                Triple(access, library, visible)
            }.distinctUntilChanged().flowOn(io).collectLatest { (access, library, visible) ->
                when {
                    access == PhotoAccess.None -> mutableState.value = CleanUpState.NoAccess
                    library == MediaState.Loading -> mutableState.value = CleanUpState.Loading
                    library == MediaState.Failed -> mutableState.value = CleanUpState.Failed
                    visible -> withContext(io) {
                        scan((library as MediaState.Ready).items, access == PhotoAccess.Partial)
                    }
                }
            }
        }
    }

    fun retry() = repository.refresh()

    private suspend fun scan(items: List<MediaItem>, partial: Boolean) {
        val byId = items.associateBy { it.id }
        val shots = items.map { it.toShot() }
        loadPrints(byId)
        val unhashed = (if (reader.seesWholeFiles) sameSize(shots) else emptyList())
            .map { byId.getValue(it.id) }
            .filter { memory.get(it) == null && it.version() !in unreadable }
        val unprinted = items.filter { !it.isVideo && !prints.matches(it) && it.version() !in unreadable }
        val total = unhashed.size + unprinted.size
        var done = 0
        var due = ticks() + PUBLISH_MILLIS
        fun publish() {
            mutableState.value = content(shots, byId, done, total, partial)
        }
        fun step() {
            done++
            if (done < total && ticks() >= due) {
                publish()
                due = ticks() + PUBLISH_MILLIS
            }
        }
        publish()
        for (item in unhashed) {
            yield()
            val digest = reader.digest(item)
            if (digest != null) memory.put(item, digest) else unreadable += item.version()
            step()
        }
        PrintFiller(reader, dao::save, ticks).fill(unprinted) { item, print ->
            if (print != null) prints[print.id] = print else unreadable += item.version()
            step()
        }
        publish()
    }

    private suspend fun loadPrints(byId: Map<Long, MediaItem>) {
        val saved = try {
            dao.all()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("CleanUp", "Could not load prints", e)
            emptyList()
        }
        for (print in saved) {
            if (byId[print.id]?.modifiedAtSeconds == print.modifiedAtSeconds) prints[print.id] = print
        }
        forget(saved.map { it.id }.filterNot(byId::containsKey))
    }

    /** Rows of photos that have left the library. It is only a cache: one that comes back is read again. */
    private suspend fun forget(ids: List<Long>) {
        try {
            ids.chunked(REMOVE_AT_ONCE).forEach { dao.remove(it) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("CleanUp", "Could not remove old prints", e)
        }
    }

    private fun ConcurrentHashMap<Long, PhotoPrint>.matches(item: MediaItem) =
        get(item.id)?.modifiedAtSeconds == item.modifiedAtSeconds

    private fun content(
        shots: List<Shot>,
        byId: Map<Long, MediaItem>,
        read: Int,
        toRead: Int,
        partial: Boolean,
    ): CleanUpState.Content {
        val current = byId.values.filter { prints.matches(it) }.associate { it.id to prints.getValue(it.id) }
        val digests = HashMap<Long, String>()
        val wholeFiles = reader.seesWholeFiles
        if (wholeFiles) for (item in byId.values) memory.get(item)?.let { digests[item.id] = it }
        val findings = findings(shots, current, digests, now())
        for (group in findings.exact) {
            val offer = Offer(digests.getValue(group.first().id), group.map { it.id })
            group.forEach { offered[it.id] = offer }
        }
        return CleanUpState.Content(findings, byId, read, toRead, partial, wholeFiles)
    }

    /**
     * Which of [selected] may still go to the bin. A file that was offered as a copy is read again: it must still be
     * the same, and so must at least one of those staying behind. What fails is refused once; asked again, the person
     * has seen the page as it now is.
     */
    suspend fun verify(selected: List<MediaItem>): List<MediaItem> = withContext(io) {
        val ids = selected.mapTo(HashSet()) { it.id }
        val library = (repository.library.value as? MediaState.Ready)?.items.orEmpty().associateBy { it.id }
        val read = HashMap<Long, String?>()
        suspend fun digestOf(item: MediaItem): String? {
            if (item.id !in read) read[item.id] = reader.digest(item)?.also { memory.put(item, it) }
            return read[item.id]
        }
        val refused = mutableListOf<Long>()
        val safe = selected.filter { item ->
            val offer = offered[item.id] ?: return@filter true
            var ok = digestOf(item) == offer.digest
            if (ok && !offer.members.all { it in ids }) {
                ok = offer.members.filter { it !in ids }.mapNotNull(library::get).any { digestOf(it) == offer.digest }
            }
            if (!ok) refused += item.id
            ok
        }
        if (refused.isNotEmpty()) {
            refused.forEach(offered::remove)
            (state.value as? CleanUpState.Content)?.let { shown ->
                mutableState.value =
                    content(shown.items.values.map { it.toShot() }, shown.items, shown.read, shown.toRead, shown.partial)
            }
        }
        safe
    }

    private fun MediaItem.version() = id to modifiedAtSeconds
}

internal fun MediaItem.toShot() = Shot(
    id = id,
    isVideo = isVideo,
    takenAtMillis = takenAtMillis,
    hasDateTaken = hasDateTaken,
    sizeBytes = sizeBytes,
    width = width,
    height = height,
    isFavourite = isFavourite,
    isScreenshot = isScreenshotFolder(album.relativePath),
)
