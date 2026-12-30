package com.dculus.tepal.core.search

import com.dculus.tepal.core.media.MediaRepository
import com.dculus.tepal.core.media.MediaState
import com.dculus.tepal.core.places.PlaceIndex
import com.dculus.tepal.core.places.PlaceRepository
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.shareIn

/**
 * The library made ready to search. Built only while something collects it, again when the library or its places
 * change, and dropped soon after. Kept in memory only, like the words searched for.
 */
@Singleton
class SearchRepository internal constructor(
    library: Flow<MediaState>,
    places: Flow<PlaceIndex>,
    scope: CoroutineScope,
    dispatcher: CoroutineDispatcher,
    private val today: () -> LocalDate = LocalDate::now,
) {
    @Inject constructor(repository: MediaRepository, places: PlaceRepository) : this(
        repository.library,
        places.index,
        CoroutineScope(SupervisorJob() + Dispatchers.Default),
        Dispatchers.Default,
    )

    /** Nothing until the library and its places have been read. */
    val index: Flow<SearchIndex> = combine(library, places) { media, placed ->
        if (media is MediaState.Ready && placed.ready) SearchIndex(media.items, placed) else null
    }
        .filterNotNull()
        .flowOn(dispatcher)
        .shareIn(scope, SharingStarted.WhileSubscribed(KEEP_MILLIS, replayExpirationMillis = 0), replay = 1)

    fun search(index: SearchIndex, query: String): SearchResult? = index.search(query, today())

    /** The ids [query] finds, for as long as the library changes. */
    fun ids(query: String): Flow<Set<Long>> = index.map { found ->
        search(found, query)?.items.orEmpty().mapTo(HashSet()) { it.id }
    }

    private companion object {
        const val KEEP_MILLIS = 5_000L
    }
}
