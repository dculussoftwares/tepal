package com.dculus.tepal.core.memories

import com.dculus.tepal.core.faces.FaceIndex
import com.dculus.tepal.core.faces.FaceRepository
import com.dculus.tepal.core.faces.FacesState
import com.dculus.tepal.core.media.MediaRepository
import com.dculus.tepal.core.media.MediaState
import com.dculus.tepal.core.media.PhotoAccess
import com.dculus.tepal.core.media.withoutWhatsApp
import com.dculus.tepal.core.places.PlaceRepository
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/**
 * Today's memories, worked out from the library. The one place that applies what was hidden, so the row, the story,
 * the Tools card and the widget always agree.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class MemoriesRepository(
    private val media: MediaRepository,
    private val hidden: HiddenStore,
    whatsApp: Flow<Boolean>,
    private val places: PlaceRepository,
    faces: FaceRepository,
    scope: CoroutineScope,
    dispatcher: CoroutineDispatcher,
    private val clock: () -> Today = { ZoneId.systemDefault().let { Today(LocalDate.now(it), it) } },
) {
    private val today = MutableStateFlow(clock())

    private class Choices(val hidden: List<HiddenThing>?, val faces: FaceIndex)

    /** Face groups are only read while a person is hidden: building them is work. */
    private val choices: Flow<Choices> = hidden.things.flatMapLatest { things ->
        if (things.orEmpty().none { it.kind == HiddenThing.Kind.Person }) {
            flowOf(Choices(things, FaceIndex(ready = true)))
        } else {
            combine(faces.state, faces.index) { state, index ->
                val waiting = state == FacesState.Unknown || state is FacesState.On && !index.ready
                Choices(things, if (waiting) FaceIndex() else index)
            }
        }
    }

    /** Null until it is known what may be shown. */
    private val computed: Flow<Memories?> = combine(
        media.library,
        choices,
        whatsApp,
        places.index,
        today,
    ) { library, choices, whatsApp, places, today ->
        val things = choices.hidden ?: return@combine Memories()
        if (library !is MediaState.Ready) return@combine null
        // A hidden place or person must not slip in while their photos are still being named.
        if (!places.ready && things.any { it.kind == HiddenThing.Kind.Place }) return@combine null
        if (!choices.faces.ready) return@combine null
        val items = library.items.let { if (whatsApp) it else it.withoutWhatsApp() }
        memoriesOf(items.without(things, today.zone, places.names, choices.faces), today, places.names)
    }
        .distinctUntilChanged()
        .flowOn(dispatcher)

    val state: StateFlow<Memories?> = computed.stateIn(scope, SharingStarted.WhileSubscribed(KEEP_MILLIS), null)

    /** Worked out afresh, for the widget. Nothing without access to photos. */
    suspend fun now(): Memories {
        refresh()
        if (media.access.value == PhotoAccess.None) return Memories()
        // A library that cannot be read never gives an answer.
        return combine(computed, media.library) { memories, library ->
            memories ?: Memories().takeIf { library == MediaState.Failed }
        }.filterNotNull().first()
    }

    /** Call when the app comes to the front: the date or the time zone may have changed. */
    fun refresh() {
        today.value = clock()
    }

    private companion object {
        /** Long enough to go from one page to the next without working it out again. */
        const val KEEP_MILLIS = 60_000L
    }
}
