package com.dculus.tepal.core.places

import com.dculus.tepal.core.data.PhotoSpot
import com.dculus.tepal.core.media.MediaItem
import com.dculus.tepal.core.media.MediaState
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.withContext

/** The photos and videos taken in one town, newest first. Never empty. */
data class PlaceGroup(val name: PlaceName, val items: List<MediaItem>)

data class PlaceIndex(
    /** By item id. Items without a location, or far from any town, are not in it. */
    val names: Map<Long, PlaceName> = emptyMap(),
    /** The place with the newest item first. */
    val places: List<PlaceGroup> = emptyList(),
    /** False until the library has been read once. */
    val ready: Boolean = false,
    /** The library could not be read. */
    val failed: Boolean = false,
)

/** Where the library's items were taken. Empty without permission to see locations. */
interface PlaceRepository {
    val index: StateFlow<PlaceIndex>

    /** The name for a point, for a file whose location is not in [index] yet. */
    suspend fun nameAt(at: Coordinates): PlaceName?
}

/**
 * @param load reads the place list; called once, on [dispatcher], when the first location needs a name.
 * @param home country codes that count as the person's own.
 */
internal class DefaultPlaceRepository(
    library: Flow<MediaState>,
    spots: Flow<List<PhotoSpot>>,
    allowed: Flow<Boolean>,
    load: () -> PlaceLookup,
    private val home: () -> Set<String>,
    scope: CoroutineScope,
    private val dispatcher: CoroutineDispatcher,
) : PlaceRepository {
    private val lookup by lazy(load)

    /** Photos cluster: one search serves all taken within some hundred metres. */
    private val found = HashMap<Coordinates, Place?>()

    /** Reused from one [index] to the next, so that comparing two of them is cheap. */
    private val named = HashMap<Int, PlaceName>()
    private var namedFor = emptySet<String>()

    override val index: StateFlow<PlaceIndex> = combine(
        library,
        // A database that cannot be read means no names, not a crash.
        spots.catch { emit(emptyList()) },
        allowed,
    ) { library, spots, allowed ->
        when {
            library !is MediaState.Ready -> PlaceIndex(failed = library == MediaState.Failed)
            !allowed || spots.isEmpty() -> PlaceIndex(ready = true)
            else -> indexOf(library.items, spots)
        }
    }
        .distinctUntilChanged()
        .flowOn(dispatcher)
        .stateIn(scope, SharingStarted.WhileSubscribed(KEEP_MILLIS), PlaceIndex())

    override suspend fun nameAt(at: Coordinates): PlaceName? = withContext(dispatcher) {
        lookup.nearest(at)?.let { PlaceName.of(it, home()) }
    }

    private fun indexOf(items: List<MediaItem>, spots: List<PhotoSpot>): PlaceIndex {
        val byId = spots.associateBy { it.id }
        val home = home()
        if (home != namedFor) named.clear()
        namedFor = home
        val names = HashMap<Long, PlaceName>()
        val groups = LinkedHashMap<PlaceName, MutableList<MediaItem>>()
        for (item in items) {
            val spot = byId[item.id]?.takeIf { it.modifiedAtSeconds == item.modifiedAtSeconds } ?: continue
            val at = Coordinates.of(spot.latitude ?: continue, spot.longitude ?: continue) ?: continue
            val place = search(at) ?: continue
            val name = named.getOrPut(place.id) { PlaceName.of(place, home) }
            names[item.id] = name
            groups.getOrPut(name) { mutableListOf() } += item
        }
        return PlaceIndex(names, groups.map { PlaceGroup(it.key, it.value) }, ready = true)
    }

    /** Only [index]'s own coroutine calls this, one at a time. */
    private fun search(at: Coordinates): Place? {
        val near = Coordinates(Math.round(at.latitude * ROUND) / ROUND, Math.round(at.longitude * ROUND) / ROUND)
        return if (near in found) found[near] else lookup.nearest(near).also { found[near] = it }
    }

    private companion object {
        const val KEEP_MILLIS = 5_000L
        const val ROUND = 1_000.0
    }
}
