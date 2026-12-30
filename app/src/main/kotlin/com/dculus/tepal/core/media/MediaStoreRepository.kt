package com.dculus.tepal.core.media

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * @param read reads the library (false) or the bin (true); blocking.
 * @param readAccess what the person allows right now.
 * @param io where [read] runs.
 */
internal class MediaStoreRepository(
    private val read: (binned: Boolean) -> MediaState,
    private val readAccess: () -> PhotoAccess,
    scope: CoroutineScope,
    private val io: CoroutineDispatcher,
) : MediaRepository {
    private val _access = MutableStateFlow(readAccess())
    override val access: StateFlow<PhotoAccess> = _access.asStateFlow()

    private val _library = MutableStateFlow(initialState())
    override val library: StateFlow<MediaState> = _library.asStateFlow()

    private val _bin = MutableStateFlow(initialState())
    override val bin: StateFlow<MediaState> = _bin.asStateFlow()

    override val albums: Flow<List<Album>> = combine(
        library.filterIsInstance<MediaState.Ready>().map { albumsOf(it.items) },
        // New albums with nothing in them yet live in Room; merge them in here once that exists.
        flowOf(emptyList<Album>()),
    ) { fromMedia, empty ->
        fromMedia + empty.filter { new -> fromMedia.none { it.key == new.key } }
    }.distinctUntilChanged().flowOn(io)

    /** True asks for a read now; false means MediaStore changed and more changes may follow. */
    private val signals = Channel<Boolean>(Channel.UNLIMITED)

    private var firstAccessCheck = true

    init {
        signals.trySend(true)
        scope.launch {
            for (urgent in signals) {
                if (!urgent) settle()
                while (signals.tryReceive().isSuccess) {
                    // One read answers everything queued so far.
                }
                load()
            }
        }
    }

    override fun onAccessMayHaveChanged() {
        val now = readAccess()
        val before = _access.value
        // The read that starts with the app already covers its first appearance on screen.
        val covered = firstAccessCheck && now == before
        firstAccessCheck = false
        if (covered) return
        if (now != before) {
            if (now == PhotoAccess.None) {
                publish(MediaState.Ready(emptyList()), MediaState.Ready(emptyList()))
            } else if (before == PhotoAccess.None) {
                // Not "no photos": they have not been read yet.
                publish(MediaState.Loading, MediaState.Loading)
            }
            _access.value = now
        }
        signals.trySend(true)
    }

    override fun refresh() {
        signals.trySend(true)
    }

    /** Called for every ContentObserver notification; a burst of them leads to one read. */
    fun onMediaChanged() {
        signals.trySend(false)
    }

    /** Waits until changes pause, but not for ever: a long import still shows progress. */
    private suspend fun settle() {
        withTimeoutOrNull(MAX_WAIT_MILLIS) {
            do {
                val next = withTimeoutOrNull(QUIET_MILLIS) { signals.receive() }
            } while (next == false)
        }
    }

    private suspend fun load() = withContext(io) {
        if (readAccess() == PhotoAccess.None) {
            publish(MediaState.Ready(emptyList()), MediaState.Ready(emptyList()))
            return@withContext
        }
        // StateFlow drops a value equal to the current one, so nothing is re-emitted for no change.
        _library.keep(read(false))
        _bin.keep(read(true))
        // Access may have been withdrawn while the query ran.
        if (readAccess() == PhotoAccess.None) {
            publish(MediaState.Ready(emptyList()), MediaState.Ready(emptyList()))
        }
    }

    /** One failed read must not take away photos that are already on screen. */
    private fun MutableStateFlow<MediaState>.keep(next: MediaState) {
        if (next != MediaState.Failed || value !is MediaState.Ready) value = next
    }

    private fun publish(library: MediaState, bin: MediaState) {
        _library.value = library
        _bin.value = bin
    }

    private fun initialState(): MediaState =
        if (_access.value == PhotoAccess.None) MediaState.Ready(emptyList()) else MediaState.Loading

    companion object {
        const val QUIET_MILLIS = 400L
        const val MAX_WAIT_MILLIS = 3_000L
    }
}
