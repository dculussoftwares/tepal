package com.dculus.tepal.core.media

import android.content.IntentSender
import android.net.Uri
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** How a copy or move ended, in numbers the screen can put into words. */
data class TransferReport(
    val key: Long,
    val isMove: Boolean,
    /** The album's name; null after the app was restarted. */
    val target: String?,
    /** Items copied, or for a move, originals that went to the bin. */
    val done: Int,
    /** Verified copies whose originals stay because the person, or Android, said no. */
    val keptBoth: Int = 0,
    /** Originals that stay where they are for a reason of their own. */
    val stayed: Map<FailureReason, Int> = emptyMap(),
    val failed: Map<FailureReason, Int> = emptyMap(),
    val cancelled: Boolean = false,
    val favouritesNotKept: List<Uri> = emptyList(),
    /** Set when marking the favourites was asked for and there was nothing to ask Android. */
    val favouritesUnchanged: Boolean = false,
)

/** The app asks this itself, because Android's dialog must never open by surprise. */
data class FinishQuestion(val count: Int, val cancelled: Boolean)

/** Android requests for the screen to launch. [owner] is set once it did. */
data class SystemAsk(val requests: List<IntentSender>, val owner: Any? = null)

data class TransferState(
    val question: FinishQuestion? = null,
    val ask: SystemAsk? = null,
    val reports: List<TransferReport> = emptyList(),
)

/**
 * The single collector of [MediaChanges.results] for the whole app, and the place where a move is finished. It lives as
 * long as the process, so nothing is lost when a screen or the activity goes away. It changes no files itself.
 *
 * Everything here runs on [scope]'s dispatcher, which must be a single thread; call it from that thread.
 */
@Singleton
class TransferCenter(
    private val changes: MediaChanges,
    private val repository: MediaRepository,
    private val scope: CoroutineScope,
) {
    @Inject
    constructor(changes: MediaChanges, repository: MediaRepository) :
        this(changes, repository, CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate))

    private val _state = MutableStateFlow(TransferState())
    val state: StateFlow<TransferState> = _state.asStateFlow()

    val progress: StateFlow<TransferProgress?> get() = changes.transfer

    /** Transfers this run of the app started, with the album's name. Any other result is from an earlier run. */
    private val started = HashMap<Long, String>()
    private val waitingMoves = ArrayDeque<TransferResult>()
    private var move: TransferResult? = null
    private var kept: Map<Uri, FailureReason> = emptyMap()

    /** Non-null while the open [SystemAsk] is about favourites of this report. */
    private var favouritesOf: Long? = null

    /** A move's request that waits for the favourites request to close. */
    private var delayedAsk: SystemAsk? = null
    private var lastKey = 0L

    init {
        scope.launch { changes.results.collect(::receive) }
    }

    /** False when another transfer is running, and then nothing happens. */
    fun start(items: List<MediaItem>, to: AlbumKey, albumName: String, isMove: Boolean): Boolean {
        val accepted = if (isMove) changes.move(items, to) else changes.copy(items, to)
        // Should it already be over, the move is treated as an old one, which only means asking first.
        if (accepted) changes.transfer.value?.let { started[it.id] = albumName }
        return accepted
    }

    fun cancel() = changes.cancelTransfer()

    private fun receive(result: TransferResult) {
        if (result.isMove && result.originalsToBin.isNotEmpty()) {
            waitingMoves.addLast(result)
            nextMove()
        } else {
            report(
                result,
                done = if (result.isMove) 0 else result.copied.size,
            )
        }
    }

    private fun nextMove() {
        if (move != null) return
        val next = waitingMoves.removeFirstOrNull() ?: return
        move = next
        kept = emptyMap()
        // Choosing the target was the confirmation; anything else has to be asked about first.
        if (next.id in started && !next.cancelled) {
            prepare()
        } else {
            _state.update { it.copy(question = FinishQuestion(next.originalsToBin.size, next.cancelled)) }
        }
    }

    /** The person agreed to finish an interrupted or cancelled move. */
    fun confirmFinish() {
        if (_state.value.question == null) return
        _state.update { it.copy(question = null) }
        prepare()
    }

    /** The person wants to keep both copies. */
    fun declineFinish() {
        if (_state.value.question == null) return
        _state.update { it.copy(question = null) }
        finishMove(binned = 0)
    }

    private fun prepare() {
        val current = move ?: return
        scope.launch {
            val answer = attempt { changes.originalsToBinRequests(current.id) }
            if (answer == null) {
                kept = current.originalsToBin.associateWith { FailureReason.NotVerified }
                finishMove(binned = 0)
                return@launch
            }
            kept = answer.kept
            when {
                answer.requests.isNotEmpty() && favouritesOf == null ->
                    _state.update { it.copy(ask = SystemAsk(answer.requests)) }
                answer.requests.isNotEmpty() -> {
                    // A favourites request is open. Launch this one after it.
                    delayedAsk = SystemAsk(answer.requests)
                }
                // Nothing to ask: only claim a move for originals that really are gone.
                else -> finishMove(binned = gone(current.originalsToBin - answer.kept.keys))
            }
        }
    }

    private fun gone(uris: List<Uri>): Int {
        val library = repository.library.value as? MediaState.Ready ?: return 0
        val present = library.items.mapTo(HashSet()) { it.uri }
        return uris.count { it !in present }
    }

    /** The screen is about to launch the open requests. */
    fun launched(owner: Any) {
        _state.update { state -> state.copy(ask = state.ask?.copy(owner = owner)) }
    }

    fun answered(approvedRequests: Int, refused: Boolean) {
        val ask = _state.value.ask ?: return
        _state.update { it.copy(ask = null) }
        if (favouritesOf != null) {
            favouritesDone()
            return
        }
        val current = move ?: return
        val verified = current.originalsToBin.size - kept.size
        val all = !refused && approvedRequests >= ask.requests.size
        finishMove(binned = if (all) verified else minOf(approvedRequests * REQUEST_LIMIT, verified))
    }

    /**
     * The screen that launched the requests is gone, and with it the answer. Android has made whatever change the
     * person allowed, so ask MediaStore what is left to do.
     */
    fun answerLost(owner: Any) {
        val ask = _state.value.ask ?: return
        if (ask.owner == null || ask.owner == owner) return
        _state.update { it.copy(ask = null) }
        if (favouritesOf != null) {
            favouritesDone()
            return
        }
        val current = move ?: return
        scope.launch {
            val left = attempt { changes.originalsToBinRequests(current.id) }
            val verified = current.originalsToBin.size - kept.size
            val binned = when {
                left == null -> 0
                else -> {
                    kept = kept + left.kept
                    val stillToBin = left.requests.size
                    val done = if (stillToBin == 0) {
                        current.originalsToBin.size - kept.size
                    } else {
                        ((ask.requests.size - stillToBin) * REQUEST_LIMIT).coerceAtLeast(0)
                    }
                    minOf(done, verified)
                }
            }
            finishMove(binned.coerceAtLeast(0))
        }
    }

    private fun finishMove(binned: Int) {
        val current = move ?: return
        scope.launch {
            attempt { changes.onOriginalsHandled(current.id, binned > 0) }
            val verified = current.originalsToBin.size - kept.size
            report(
                current,
                done = binned,
                keptBoth = (verified - binned).coerceAtLeast(0),
                stayed = kept.values.groupingBy { it }.eachCount(),
            )
            move = null
            nextMove()
        }
    }

    private fun report(
        result: TransferResult,
        done: Int,
        keptBoth: Int = 0,
        stayed: Map<FailureReason, Int> = emptyMap(),
    ) {
        val report = TransferReport(
            key = ++lastKey,
            isMove = result.isMove,
            target = started[result.id],
            done = done,
            keptBoth = keptBoth,
            stayed = stayed,
            failed = result.failures.values.groupingBy { it }.eachCount(),
            cancelled = result.cancelled,
            favouritesNotKept = result.favouritesNotKept,
        )
        _state.update { it.copy(reports = it.reports + report) }
    }

    fun dismiss(key: Long) {
        _state.update { state -> state.copy(reports = state.reports.filterNot { it.key == key }) }
    }

    fun markFavourites(key: Long) {
        val report = _state.value.reports.firstOrNull { it.key == key } ?: return
        if (_state.value.ask != null || favouritesOf != null) return
        favouritesOf = key
        scope.launch {
            val requests = attempt { changes.favouriteRequests(report.favouritesNotKept, true) }.orEmpty()
            if (requests.isEmpty()) {
                change(key) { it.copy(favouritesNotKept = emptyList(), favouritesUnchanged = true) }
                favouritesOf = null
                showDelayed()
            } else {
                _state.update { it.copy(ask = SystemAsk(requests)) }
            }
        }
    }

    private fun favouritesDone() {
        // Whether they were marked shows in the library; the report only stops offering.
        favouritesOf?.let { key -> change(key) { it.copy(favouritesNotKept = emptyList()) } }
        favouritesOf = null
        showDelayed()
    }

    private fun showDelayed() {
        val next = delayedAsk ?: return
        delayedAsk = null
        _state.update { it.copy(ask = next) }
    }

    private fun change(key: Long, edit: (TransferReport) -> TransferReport) {
        _state.update { state -> state.copy(reports = state.reports.map { if (it.key == key) edit(it) else it }) }
    }

    private suspend fun <T> attempt(block: suspend () -> T): T? = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

    private companion object {
        /** Android takes no more items in one request. */
        const val REQUEST_LIMIT = 2_000
    }
}
