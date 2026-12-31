package com.dculus.tepal.feature.viewer

import android.content.IntentSender
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dculus.tepal.core.faces.FaceIndex
import com.dculus.tepal.core.faces.FaceRepository
import com.dculus.tepal.core.media.CopyFormat
import com.dculus.tepal.core.media.FailureReason
import com.dculus.tepal.core.media.MediaChanges
import com.dculus.tepal.core.media.MediaItem
import com.dculus.tepal.core.media.MediaRepository
import com.dculus.tepal.core.media.MediaRequestLauncher
import com.dculus.tepal.core.media.MediaState
import com.dculus.tepal.core.media.RenameResult
import com.dculus.tepal.core.media.SaveResult
import com.dculus.tepal.core.media.errorType
import com.dculus.tepal.core.places.PlaceIndex
import com.dculus.tepal.core.places.PlaceName
import com.dculus.tepal.core.places.PlaceRepository
import com.dculus.tepal.core.search.SearchRepository
import com.dculus.tepal.core.stats.ErrorType
import com.dculus.tepal.core.stats.Feature
import com.dculus.tepal.core.stats.Screen
import com.dculus.tepal.core.stats.Stats
import com.dculus.tepal.core.stats.StatsEvent
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ViewerState(
    val items: List<MediaItem> = emptyList(),
    /** The item on screen. Every action works on this one. */
    val currentId: Long,
    /** Goes up when the pager must move to [currentId] although the list did not change. */
    val jumps: Int = 0,
    val loaded: Boolean = false,
    val failed: Boolean = false,
    val closed: Boolean = false,
    val sheet: ViewerSheet? = null,
    /** The item just moved to the bin, while Undo is offered. */
    val undo: MediaItem? = null,
    val message: ViewerMessage? = null,
    val saving: Boolean = false,
    val controlsVisible: Boolean = true,
    /** By item id; empty without permission to see locations. */
    val places: Map<Long, PlaceName> = emptyMap(),
) {
    val current: MediaItem? get() = items.firstOrNull { it.id == currentId }
}

/** A sheet or dialog, tied to the item it was opened for. */
sealed interface ViewerSheet {
    val item: MediaItem

    data class Details(override val item: MediaItem) : ViewerSheet

    data class More(override val item: MediaItem) : ViewerSheet

    data class ConfirmBin(override val item: MediaItem) : ViewerSheet

    data class Rename(override val item: MediaItem) : ViewerSheet
}

enum class ViewerMessage { CopySaved, NoSpace, StorageRemoved, Missing, CouldNotSave, NameTaken, CouldNotRename, NoApp, Failed }

/** Android requests for the screen to show, and what to do with the answer. */
class MediaPrompt(val requests: List<IntentSender>, val onOutcome: (MediaRequestLauncher.Outcome) -> Unit)

/** Where a video was, so rotating the phone or coming back doesn't start it again. */
data class VideoMemory(val id: Long = -1, val positionMillis: Long = 0, val playing: Boolean = false)

private const val KEY_CURRENT = "current"

class ViewerViewModel(
    private val repository: MediaRepository,
    private val changes: MediaChanges,
    private val details: DetailsReader,
    private val location: LocationRemover,
    private val source: ViewerSource,
    startId: Long,
    private val saved: SavedStateHandle,
    /** Whether Photos includes WhatsApp, so that swiping from there matches it. */
    private val showWhatsApp: Boolean = true,
    private val places: PlaceRepository? = null,
    search: SearchRepository? = null,
    faces: FaceRepository? = null,
) : ViewModel() {
    private val mutableState = MutableStateFlow(ViewerState(currentId = saved[KEY_CURRENT] ?: startId))
    val state = mutableState.asStateFlow()

    private val promptChannel = Channel<MediaPrompt>(Channel.BUFFERED)
    val prompts = promptChannel.receiveAsFlow()

    var videoMemory = VideoMemory()
    var muted = false
    var speed = 1f

    private var library: List<MediaItem>? = null
    private var binned = emptySet<Long>()

    /** The ids in the place, search or people being swiped through, null until known. */
    private var placed: Set<Long>? = null

    /** Sent to the bin and not yet answered, or restored and not yet back. The viewer stays open meanwhile. */
    private var binning: MediaItem? = null
    private var restoring: MediaItem? = null
    /** Target favourite state until MediaStore reports it (or the request fails or is refused). */
    private val pendingFavourites = HashMap<Long, Boolean>()
    private var preparing: Job? = null

    init {
        if (places != null) viewModelScope.launch { places.index.collect(::onPlaces) }
        if (source is ViewerSource.Search && search != null) {
            viewModelScope.launch {
                search.ids(source.query).collect {
                    placed = it
                    publish()
                }
            }
        }
        if (source is ViewerSource.People && faces != null) {
            viewModelScope.launch {
                faces.index.collect { index ->
                    // Nothing is known until the saved groups have been read, as after the app was killed.
                    if (!index.ready) return@collect
                    placed = index.photosWithAll(source.ids)
                    publish()
                }
            }
        }
        viewModelScope.launch {
            repository.library.collect { media ->
                when (media) {
                    is MediaState.Ready -> {
                        library = media.items
                        publish()
                    }
                    MediaState.Failed -> if (library == null) mutableState.update { it.copy(failed = true) }
                    MediaState.Loading -> Unit
                }
            }
        }
        // If the screen was recreated while Android's request was open, its answer is lost. The bin still tells.
        viewModelScope.launch {
            repository.bin.collect { media ->
                if (media is MediaState.Ready) {
                    binned = media.items.mapTo(HashSet()) { it.id }
                    binning?.takeIf { it.id in binned }?.let(::offerUndo)
                }
            }
        }
    }

    private fun onPlaces(index: PlaceIndex) {
        mutableState.update { it.copy(places = index.names) }
        if (source !is ViewerSource.Place || !index.ready) return
        val group = index.places.firstOrNull { it.name.place.id == source.id }
        placed = group?.items?.mapTo(HashSet()) { it.id }.orEmpty()
        publish()
    }

    private fun publish() {
        val all = library?.let(::applyPendingFavourites) ?: return
        val picked = source is ViewerSource.Place || source is ViewerSource.Search || source is ViewerSource.People
        if (picked && placed == null) return
        mutableState.update { old ->
            val returned = restoring?.takeIf { waiting -> all.any { it.id == waiting.id } }
            val items = all.forSource(source, returned?.id ?: old.currentId, showWhatsApp, placed.orEmpty())
            val next = when {
                returned != null && items.any { it.id == returned.id } -> returned.id
                // A start item that is already gone has no neighbours to fall back to: close rather than guess.
                !old.loaded -> old.currentId.takeIf { id -> items.any { it.id == id } }
                else -> nextCurrent(old.items, items, old.currentId)
            }
            if (returned != null) restoring = null
            val waiting = binning != null || restoring != null || old.undo != null
            old.copy(
                items = items,
                currentId = next ?: old.currentId,
                jumps = if (returned != null) old.jumps + 1 else old.jumps,
                loaded = true,
                failed = false,
                closed = old.closed || (next == null && !waiting),
                // A sheet is about one item: it goes when that item does, and shows its latest name and star.
                sheet = old.sheet?.let { sheet ->
                    items.firstOrNull { it.id == sheet.item.id && it.id == next }?.let { sheet.withItem(it) }
                },
            )
        }
        saved[KEY_CURRENT] = mutableState.value.currentId
        binning?.takeIf { it.id in binned }?.let(::offerUndo)
    }

    private fun applyPendingFavourites(all: List<MediaItem>): List<MediaItem> {
        if (pendingFavourites.isEmpty()) return all
        val seen = HashSet<Long>(pendingFavourites.size)
        val updated = all.map { item ->
            val target = pendingFavourites[item.id] ?: return@map item
            seen.add(item.id)
            if (item.isFavourite == target) {
                pendingFavourites.remove(item.id)
                item
            } else {
                item.copy(isFavourite = target)
            }
        }
        pendingFavourites.keys.retainAll(seen)
        return updated
    }

    private fun ViewerSheet.withItem(item: MediaItem): ViewerSheet = when (this) {
        is ViewerSheet.Details -> ViewerSheet.Details(item)
        is ViewerSheet.More -> ViewerSheet.More(item)
        is ViewerSheet.ConfirmBin -> ViewerSheet.ConfirmBin(item)
        is ViewerSheet.Rename -> ViewerSheet.Rename(item)
    }

    /** The pager came to rest on another item. */
    fun onSettled(id: Long) {
        val now = mutableState.value
        if (now.currentId == id || now.items.none { it.id == id }) return
        mutableState.update { it.copy(currentId = id, sheet = null) }
        // Drops an unstarred favourite that was only kept while it was on screen.
        if (source == ViewerSource.Favourites) publish() else saved[KEY_CURRENT] = id
    }

    fun retry() = repository.refresh()

    /** True when a photo that will not open may only be missing the location permission. */
    fun needsLocationAccess(): Boolean = changes.needsLocationAccess(isMove = false)

    fun toggleControls() = mutableState.update { it.copy(controlsVisible = !it.controlsVisible) }

    fun showDetails() {
        Stats.log(StatsEvent.ScreenOpened(Screen.Details))
        open { ViewerSheet.Details(it) }
    }

    fun showMore() = open { ViewerSheet.More(it) }

    fun showRename() = open { ViewerSheet.Rename(it) }

    private fun open(sheet: (MediaItem) -> ViewerSheet) =
        mutableState.update { state -> state.copy(sheet = state.current?.let(sheet), message = null) }

    fun dismissSheet() = mutableState.update { it.copy(sheet = null) }

    fun dismissMessage() = mutableState.update { it.copy(message = null) }

    fun showMessage(message: ViewerMessage) = mutableState.update { it.copy(message = message) }

    fun toggleFavourite() {
        if (preparing?.isActive == true) return
        val item = state.value.current ?: return
        val target = !item.isFavourite
        val optimistic = changes.skipsSystemConfirmation()
        if (optimistic) {
            pendingFavourites[item.id] = target
            publish()
        }
        prepare {
            val asked = prompt(changes.favouriteRequests(listOf(item.uri), target)) { outcome ->
                used(Feature.Favourite, outcome)
                if (outcome.approvedRequests > 0) {
                    pendingFavourites[item.id] = target
                    publish()
                    repository.refresh()
                } else if (optimistic) {
                    clearPendingFavourite(item.id)
                }
            }
            if (!asked && optimistic) clearPendingFavourite(item.id)
        }
    }

    private fun clearPendingFavourite(id: Long) {
        if (pendingFavourites.remove(id) != null) publish()
    }

    /** Exactly one confirmation: ours when Android shows none, otherwise only Android's. */
    fun delete() {
        val item = state.value.current ?: return
        if (changes.skipsSystemConfirmation()) {
            mutableState.update { it.copy(sheet = ViewerSheet.ConfirmBin(item)) }
        } else {
            bin(item)
        }
    }

    fun confirmBin() {
        val item = (state.value.sheet as? ViewerSheet.ConfirmBin)?.item ?: return
        dismissSheet()
        bin(item)
    }

    private fun bin(item: MediaItem) = prepare {
        mutableState.update { it.copy(undo = null, message = null) }
        binning = item
        val asked = prompt(changes.binRequests(listOf(item.uri))) { outcome ->
            if (binning?.id != item.id) return@prompt
            used(Feature.Delete, outcome)
            if (outcome.approvedRequests > 0) {
                offerUndo(item)
            } else {
                binning = null
                publish()
            }
        }
        if (!asked) {
            binning = null
            publish()
        }
    }

    private fun offerUndo(item: MediaItem) {
        binning = null
        mutableState.update { it.copy(undo = item) }
    }

    fun undo() {
        val item = state.value.undo ?: return
        restoring = item
        mutableState.update { it.copy(undo = null) }
        prepare {
            val asked = prompt(changes.restoreRequests(listOf(item.uri))) { outcome ->
                used(Feature.Restore, outcome)
                if (outcome.approvedRequests == 0) restoring = null
                publish()
            }
            if (!asked) {
                restoring = null
                publish()
            }
        }
    }

    fun dismissUndo() {
        mutableState.update { it.copy(undo = null) }
        publish()
    }

    fun rename(newName: String) {
        val item = (state.value.sheet as? ViewerSheet.Rename)?.item ?: return
        dismissSheet()
        if (newName == item.name) return
        prepare {
            val request = changes.renameRequest(item.uri) ?: return@prepare showMessage(ViewerMessage.Missing)
            prompt(listOf(request)) { outcome ->
                if (outcome.approvedRequests > 0) finishRename(item, newName)
            }
        }
    }

    private fun finishRename(item: MediaItem, newName: String) {
        viewModelScope.launch {
            val result = guard(RenameResult.Failed(FailureReason.CouldNotWrite)) { changes.rename(item.uri, newName) }
            when (result) {
                RenameResult.Renamed -> {
                    Stats.log(StatsEvent.FeatureUsed(Feature.Rename))
                    repository.refresh()
                }
                RenameResult.NameTaken -> {
                    Stats.log(StatsEvent.ErrorSeen(ErrorType.NameTaken))
                    showMessage(ViewerMessage.NameTaken)
                }
                is RenameResult.Failed -> {
                    Stats.log(StatsEvent.ErrorSeen(result.reason.errorType))
                    showMessage(messageFor(result.reason, ViewerMessage.CouldNotRename))
                }
            }
        }
    }

    /** Names already used beside [item], for the rename dialog. */
    fun siblingNames(item: MediaItem): List<String> =
        library.orEmpty().filter { it.album == item.album && it.id != item.id }.map { it.name }

    suspend fun details(item: MediaItem): MediaDetails = details.read(item)

    suspend fun placeName(at: Coordinates): String? = places?.nameAt(at)?.label

    fun canRemoveLocation(item: MediaItem): Boolean = !item.isVideo && location.supports(item.mimeType)

    fun removeLocation() {
        val item = (state.value.sheet as? ViewerSheet.Details)?.item ?: return
        if (state.value.saving || !canRemoveLocation(item)) return
        mutableState.update { it.copy(saving = true) }
        viewModelScope.launch {
            val format = CopyFormat(item.mimeType, FileNames.extension(item.name).removePrefix("."))
            val result = guard(SaveResult.Failed(FailureReason.CouldNotWrite)) {
                changes.saveCopy(item, format) { out -> location.writeWithoutLocation(item, out) }
            }
            Stats.log(
                when (result) {
                    is SaveResult.Saved -> StatsEvent.FeatureUsed(Feature.RemoveLocation)
                    is SaveResult.Failed -> StatsEvent.ErrorSeen(result.reason.errorType)
                },
            )
            val message = when (result) {
                is SaveResult.Saved -> ViewerMessage.CopySaved
                is SaveResult.Failed -> messageFor(result.reason, ViewerMessage.CouldNotSave)
            }
            mutableState.update { it.copy(saving = false, sheet = null, message = message) }
        }
    }

    /** A request the person refused is not a use. */
    private fun used(feature: Feature, outcome: MediaRequestLauncher.Outcome) {
        if (outcome.approvedRequests > 0) Stats.log(StatsEvent.FeatureUsed(feature))
    }

    private fun messageFor(reason: FailureReason, other: ViewerMessage) = when (reason) {
        FailureReason.NoSpace -> ViewerMessage.NoSpace
        FailureReason.StorageRemoved -> ViewerMessage.StorageRemoved
        FailureReason.SourceMissing -> ViewerMessage.Missing
        else -> other
    }

    /** Ignores a second tap while the first one's request is still being made. */
    private fun prepare(block: suspend () -> Unit) {
        if (preparing?.isActive == true) return
        preparing = viewModelScope.launch {
            guard(Unit) { block() }
        }
    }

    private suspend fun prompt(
        requests: List<IntentSender>,
        onOutcome: (MediaRequestLauncher.Outcome) -> Unit,
    ): Boolean {
        if (requests.isEmpty()) return false
        promptChannel.send(MediaPrompt(requests, onOutcome))
        return true
    }

    /** A file can vanish or a volume be pulled out at any moment: that must show a message, never crash. */
    private suspend fun <T> guard(onFailure: T, block: suspend () -> T): T = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        binning = null
        restoring = null
        val hadPending = pendingFavourites.isNotEmpty()
        pendingFavourites.clear()
        showMessage(ViewerMessage.Failed)
        if (hadPending) publish()
        onFailure
    }
}

/** The ids of the photos that show every one of [personIds], hidden people too. Nothing when one of them is gone. */
private fun FaceIndex.photosWithAll(personIds: List<Long>): Set<Long> {
    val everyone = (people + hidden).associateBy { it.id }
    return personIds.map { id -> everyone[id]?.items.orEmpty().mapTo(HashSet()) { it.id } }
        .reduceOrNull { all, next -> all.apply { retainAll(next) } }
        .orEmpty()
}
