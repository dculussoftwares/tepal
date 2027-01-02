package com.dculus.tepal.feature.swipe

import android.content.IntentSender
import android.net.Uri
import android.util.Log
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dculus.tepal.core.data.SwipeChoice
import com.dculus.tepal.core.data.SwipeChoiceDao
import com.dculus.tepal.core.media.MediaChangeRunner
import com.dculus.tepal.core.media.MediaChanges
import com.dculus.tepal.core.media.MediaItem
import com.dculus.tepal.core.media.MediaRepository
import com.dculus.tepal.core.media.MediaState
import com.dculus.tepal.core.media.PhotoAccess
import com.dculus.tepal.core.stats.CountRange
import com.dculus.tepal.core.stats.Feature
import com.dculus.tepal.core.stats.Stats
import com.dculus.tepal.core.stats.StatsEvent
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.ZoneId
import javax.inject.Inject
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

private const val KEY_PAGE = "page"

/** The same name as in [SwipeRoute], so a pile asked for in the route is open from the start. */
private const val KEY_PILE = "pile"
private const val KEY_DONE = "done"
private const val KEY_DONE_BYTES = "doneBytes"
private const val KEY_DONE_PHOTOS = "donePhotos"
private const val KEY_ASK = "askRating"
private const val KEY_ASKING = "asking"
private const val REMOVE_AT_ONCE = 500

/**
 * MediaStore's library and bin are read one after the other, so for a moment an item can be in neither. Notes are only
 * tidied once both have been still this long.
 */
private const val SETTLE_MILLIS = 2_000L

/** The card on top, the one behind it, and one more to have its picture ready. */
private const val CARDS = 3

internal enum class SwipePage { Pick, Deck, Review, Done }

/** One line on the pick page. */
internal data class PileRow(
    val key: PileKey,
    val count: Int,
    val bytes: Long,
    val status: PileStatus,
    val cover: MediaItem,
)

/** The pile that is open. */
internal data class PileView(
    val key: PileKey,
    val total: Int = 0,
    val decided: Int = 0,
    /** The next ones to decide, the top one first. */
    val cards: List<MediaItem> = emptyList(),
    val marked: List<MediaItem> = emptyList(),
    val canUndo: Boolean = false,
    /** Another month has something left. */
    val hasNext: Boolean = false,
)

/** What the last confirmed list did. */
internal data class Cleaned(val count: Int, val bytes: Long, val photosOnly: Boolean, val askRating: Boolean)

internal sealed interface SwipeState {
    data object Loading : SwipeState

    data object NoAccess : SwipeState

    data object Failed : SwipeState

    data class Content(
        val page: SwipePage,
        val piles: List<PileRow>,
        /** Null on the pick page. */
        val pile: PileView?,
        val cleaned: Cleaned?,
    ) : SwipeState
}

internal enum class SwipeMessage { NothingChanged, Failed }

/**
 * Swipe to clean. Deciding only writes a note; the one thing that changes files is [moveToBin] from the list at the
 * end, and its [undoBin].
 */
@HiltViewModel
internal class SwipeViewModel(
    private val repository: MediaRepository,
    private val changes: MediaChanges,
    private val dao: SwipeChoiceDao,
    private val rating: RatingStore,
    private val volumes: Volumes,
    private val saved: SavedStateHandle,
    private val work: CoroutineDispatcher,
    private val now: () -> Long,
    private val zone: () -> ZoneId,
) : ViewModel() {
    @Inject constructor(
        repository: MediaRepository,
        changes: MediaChanges,
        dao: SwipeChoiceDao,
        rating: RatingStore,
        volumes: Volumes,
        saved: SavedStateHandle,
    ) : this(
        repository, changes, dao, rating, volumes, saved, Dispatchers.Default, System::currentTimeMillis,
        ZoneId::systemDefault,
    )

    private val choices: Flow<Map<Long, SwipeChoice>> = dao.choices()
        .catch {
            Log.w("Swipe", "Could not read the choices", it)
            emit(emptyList())
        }
        .map { list -> list.associateBy { it.id } }

    private class Library(val items: Map<Long, MediaItem>, val entries: List<SwipeEntry>)

    private val library = repository.library.map { media ->
        (media as? MediaState.Ready)?.let { Library(it.items.associateBy { item -> item.id }, entriesOf(it.items)) }
    }.flowOn(work)

    private data class Where(val page: SwipePage, val pile: PileKey?, val cleaned: Cleaned?)

    private val where = combine(
        saved.getStateFlow(KEY_PAGE, saved.get<String>(KEY_PILE)?.let { SwipePage.Deck.name } ?: SwipePage.Pick.name),
        saved.getStateFlow<String?>(KEY_PILE, null),
        saved.getStateFlow<LongArray?>(KEY_DONE, null),
        saved.getStateFlow(KEY_ASK, false),
    ) { page, pile, done, ask ->
        val cleaned = done?.let {
            Cleaned(it.size, saved[KEY_DONE_BYTES] ?: 0L, saved[KEY_DONE_PHOTOS] ?: false, ask)
        }
        Where(SwipePage.valueOf(page), pile?.let(PileKey::of), cleaned)
    }

    val state: StateFlow<SwipeState> = combine(
        repository.access,
        repository.library,
        library,
        choices,
        where,
    ) { access, media, library, choices, where ->
        when {
            access == PhotoAccess.None -> SwipeState.NoAccess
            media == MediaState.Failed -> SwipeState.Failed
            library == null -> SwipeState.Loading
            else -> content(library, choices, where)
        }
    }.flowOn(work).stateIn(viewModelScope, SharingStarted.Eagerly, SwipeState.Loading)

    private fun content(library: Library, choices: Map<Long, SwipeChoice>, where: Where): SwipeState.Content {
        val piles = pilesOf(library.entries, choices, zone())
        val rows = piles.map { PileRow(it.key, it.ids.size, it.bytes, it.status, library.items.getValue(it.ids.last())) }
        val view = where.pile?.let { key ->
            val pile = piles.firstOrNull { it.key == key }
            if (pile == null) {
                PileView(key, hasNext = nextPile(piles, key) != null)
            } else {
                PileView(
                    key = key,
                    total = pile.ids.size,
                    decided = pile.decided,
                    cards = pile.undecided.take(CARDS).map(library.items::getValue),
                    marked = pile.marked.map(library.items::getValue),
                    canUndo = pile.decided > 0,
                    hasNext = nextPile(piles, key) != null,
                )
            }
        }
        return SwipeState.Content(where.page, rows, view, where.cleaned)
    }

    private val mutableAsking = MutableStateFlow(false)

    /** Android's question is open, so nothing else may be started. */
    val asking = mutableAsking.asStateFlow()

    private val mutableMessage = MutableStateFlow<SwipeMessage?>(null)
    val message = mutableMessage.asStateFlow()

    val requests = MediaChangeRunner(viewModelScope) {
        answered()
        mutableMessage.value = SwipeMessage.Failed
    }

    /** One change of the notes at a time, so that Undo sees the decision made just before it. */
    private val writing = Mutex()
    private var lastStamp = 0L

    /** True when the app was stopped while Android asked about the bin, so the answer never came. */
    private var answerLost = saved.get<LongArray>(KEY_ASKING) != null

    init {
        viewModelScope.launch { rating.used() }
        // Only a change of what is there cleans up, never a change of the notes themselves.
        viewModelScope.launch {
            combine(repository.access, repository.library, repository.bin, ::Triple)
                .distinctUntilChanged()
                .collectLatest { (access, library, bin) ->
                    delay(SETTLE_MILLIS)
                    tidy(access, library, bin)
                }
        }
        viewModelScope.launch {
            repository.bin.collect { media ->
                if (!answerLost || media !is MediaState.Ready) return@collect
                val asked = saved.get<LongArray>(KEY_ASKING)?.toHashSet() ?: return@collect
                val went = media.items.filter { it.id in asked }
                if (went.isEmpty()) return@collect
                answerLost = false
                binned(went)
            }
        }
    }

    private suspend fun tidy(access: PhotoAccess, library: MediaState, bin: MediaState) {
        if (library !is MediaState.Ready || bin !is MediaState.Ready) return
        write {
            val gone = withContext(work) {
                goneChoices(
                    choices = dao.choices().first(),
                    library = library.items.mapTo(HashSet()) { it.id },
                    bin = bin.items.mapTo(HashSet()) { it.id },
                    mounted = volumes.mounted(),
                    mayClean = access == PhotoAccess.All,
                )
            }
            gone.chunked(REMOVE_AT_ONCE).forEach { dao.remove(it) }
        }
    }

    /** A full disk or a damaged database shows a message, never crashes. */
    private suspend fun write(change: suspend () -> Unit) {
        try {
            writing.withLock { change() }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("Swipe", "Could not save the choices", e)
            mutableMessage.value = SwipeMessage.Failed
        }
    }

    private fun choice(item: MediaItem, keep: Boolean): SwipeChoice {
        // Never the same time twice, so that Undo has one order.
        lastStamp = maxOf(now(), lastStamp + 1)
        return SwipeChoice(item.id, keep, lastStamp, item.album.volume)
    }

    private val content get() = state.value as? SwipeState.Content

    private fun show(page: SwipePage) {
        saved[KEY_PAGE] = page.name
    }

    private fun clearCleaned() {
        saved[KEY_DONE] = null as LongArray?
        saved[KEY_ASK] = false
    }

    fun open(key: PileKey) {
        answerLost = false
        clearCleaned()
        saved[KEY_PILE] = key.text
        show(SwipePage.Deck)
    }

    /** False on the first page, where back leaves Swipe to clean. */
    fun back(): Boolean {
        when (content?.page) {
            null, SwipePage.Pick -> return false
            SwipePage.Review -> show(SwipePage.Deck)
            SwipePage.Deck, SwipePage.Done -> {
                clearCleaned()
                saved[KEY_PILE] = null as String?
                show(SwipePage.Pick)
            }
        }
        return true
    }

    fun check() = show(SwipePage.Review)

    /** Notes that [item] stays or goes. The file is not touched. */
    fun decide(item: MediaItem, keep: Boolean) {
        if (mutableAsking.value) return
        answerLost = false
        val note = choice(item, keep)
        viewModelScope.launch { write { dao.save(listOf(note)) } }
    }

    fun undo() {
        if (mutableAsking.value) return
        val key = content?.pile?.key ?: return
        viewModelScope.launch {
            write {
                val all = dao.choices().first().associateBy { it.id }
                val entries = (repository.library.value as? MediaState.Ready)?.items.orEmpty().let(::entriesOf)
                val pile = pilesOf(entries, all, zone()).firstOrNull { it.key == key } ?: return@write
                lastDecided(pile, all)?.let { dao.remove(listOf(it)) }
            }
        }
    }

    /** Makes [item] a favourite and keeps it. */
    fun favourite(item: MediaItem) {
        if (item.isFavourite) return decide(item, keep = true)
        change(listOf(item), { changes.favouriteRequests(it, true) }) { approved ->
            if (item.uri in approved) {
                decide(item, keep = true)
                repository.refresh()
            }
        }
    }

    /**
     * Sends [items], the marked ones the list showed, to the system bin. The list is the app's confirmation, and
     * Android adds its own unless it was told not to. A refusal leaves everything marked.
     */
    fun moveToBin(items: List<MediaItem>) {
        if (items.isEmpty() || mutableAsking.value) return
        answerLost = false
        saved[KEY_ASKING] = items.map { it.id }.toLongArray()
        change(items, changes::binRequests) { approved ->
            val went = items.filter { it.uri in approved }
            if (went.isNotEmpty()) binned(went)
        }
    }

    private fun binned(went: List<MediaItem>) {
        saved[KEY_ASKING] = null as LongArray?
        Stats.log(StatsEvent.FeatureUsed(Feature.SwipeCleaned, CountRange.of(went.size)))
        viewModelScope.launch {
            write { went.map { it.id }.chunked(REMOVE_AT_ONCE).forEach { dao.remove(it) } }
            val ask = rating.takeQuestion(went.size)
            saved[KEY_DONE_BYTES] = went.sumOf { it.sizeBytes }
            saved[KEY_DONE_PHOTOS] = went.none { it.isVideo }
            saved[KEY_ASK] = ask
            saved[KEY_DONE] = went.map { it.id }.toLongArray()
            show(SwipePage.Done)
        }
    }

    /** Puts back what was just binned, and the list of marks as it was before the button. */
    fun undoBin() {
        val done = saved.get<LongArray>(KEY_DONE)?.toHashSet() ?: return
        if (mutableAsking.value) return
        val items = (repository.bin.value as? MediaState.Ready)?.items.orEmpty().filter { it.id in done }
        if (items.isEmpty()) {
            mutableMessage.value = SwipeMessage.NothingChanged
            return
        }
        change(items, changes::restoreRequests) { approved ->
            val back = items.filter { it.uri in approved }
            if (back.isEmpty()) return@change
            viewModelScope.launch {
                write { dao.save(back.map { choice(it, keep = false) }) }
                if (back.size == items.size) {
                    clearCleaned()
                    show(SwipePage.Review)
                } else {
                    // The rest is still in the bin, and Undo still offers it.
                    val left = done - back.mapTo(HashSet()) { it.id }
                    saved[KEY_DONE_BYTES] = items.filter { it.id in left }.sumOf { it.sizeBytes }
                    saved[KEY_DONE] = left.toLongArray()
                }
            }
        }
    }

    fun nextMonth() {
        val key = content?.pile?.key ?: return
        val entries = (repository.library.value as? MediaState.Ready)?.items.orEmpty().let(::entriesOf)
        viewModelScope.launch {
            val all = choices.first()
            val next = nextPile(pilesOf(entries, all, zone()), key)
            if (next == null) back() else open(next.key)
        }
    }

    fun notNow() {
        saved[KEY_ASK] = false
    }

    fun retry() = repository.refresh()

    fun dismissMessage() {
        mutableMessage.value = null
    }

    private fun answered() {
        mutableAsking.value = false
        saved[KEY_ASKING] = null as LongArray?
    }

    private fun change(
        items: List<MediaItem>,
        request: suspend (List<Uri>) -> List<IntentSender>,
        onAnswer: (approved: Set<Uri>) -> Unit,
    ) {
        mutableMessage.update { null }
        mutableAsking.value = true
        requests.start(
            items.map { it.uri },
            request,
            onNothing = {
                answered()
                mutableMessage.value = SwipeMessage.NothingChanged
            },
            onDone = { approved, _ ->
                answered()
                onAnswer(approved)
            },
        )
    }
}
