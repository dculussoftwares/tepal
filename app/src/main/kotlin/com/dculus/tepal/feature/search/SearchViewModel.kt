package com.dculus.tepal.feature.search

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dculus.tepal.core.data.SettingsStore
import com.dculus.tepal.core.describe.DescribeRepository
import com.dculus.tepal.core.describe.DescribeState
import com.dculus.tepal.core.describe.Described
import com.dculus.tepal.core.faces.FaceRepository
import com.dculus.tepal.core.faces.FacesState
import com.dculus.tepal.core.media.LocationPermission
import com.dculus.tepal.core.media.MediaRepository
import com.dculus.tepal.core.media.MediaState
import com.dculus.tepal.core.media.PhotoAccess
import com.dculus.tepal.core.search.MAX_QUERY
import com.dculus.tepal.core.search.SearchIndex
import com.dculus.tepal.core.search.SearchRepository
import com.dculus.tepal.core.search.SearchResult
import com.dculus.tepal.core.search.Suggestions
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest

/** What shows under the search box. */
sealed interface Answer {
    /** The box is empty. */
    data class Start(val suggestions: Suggestions) : Answer

    /** [result] is sure. [described] holds other photos, which seem to show what the words describe. */
    data class Found(val query: String, val result: SearchResult, val described: Described = Described()) : Answer

    /** [placesUnknown] when Tepal may not see where photos were taken, so no place could match. */
    data class Nothing(val placesUnknown: Boolean) : Answer
}

sealed interface SearchUiState {
    data object Loading : SearchUiState

    data object NoAccess : SearchUiState

    data object Failed : SearchUiState

    /** [partial] when only the photos shared with Tepal are searched. */
    data class Content(val partial: Boolean, val answer: Answer) : SearchUiState
}

/** What the Search page says about face groups before anything is typed. */
enum class FacesCard {
    /** They are off: what they are for. */
    Offer,

    /** They are on, there are people, and none of them has a name to search for. */
    NamePeople,
}

private const val KEY_QUERY = "query"

/** A pause in the typing before searching. */
internal const val TYPING_MILLIS = 120L

/** Longer before saying there is nothing: a word half typed should not be called a failure. */
internal const val NOTHING_MILLIS = 600L

/** After [TYPING_MILLIS], before the words are read as a description: that is more work than looking for names. */
internal const val DESCRIBE_MILLIS = 400L

/**
 * Offered as descriptions, if they find something. English, as the model knows no other language. Only common things:
 * never how people look, or anything about origin, religion, health or nudity.
 */
internal val EXAMPLES = listOf(
    "Sunset by the sea",
    "Food",
    "Receipts",
    "Lights at night",
    "Cat",
    "Dog",
    "Mountains",
    "Flowers",
    "Birthday cake",
    "Waterfall",
    "Train",
    "Rain",
)

private const val EXAMPLES_SHOWN = 6

/** The words typed are kept here and in the screen's saved state, and nowhere else. */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class SearchViewModel(
    private val repository: MediaRepository,
    val search: SearchRepository,
    location: LocationPermission,
    private val saved: SavedStateHandle,
    dispatcher: CoroutineDispatcher,
    faces: FaceRepository,
    private val settings: SettingsStore,
    private val describe: DescribeRepository,
) : ViewModel() {
    @Inject constructor(
        repository: MediaRepository,
        search: SearchRepository,
        location: LocationPermission,
        saved: SavedStateHandle,
        faces: FaceRepository,
        settings: SettingsStore,
        describe: DescribeRepository,
    ) : this(repository, search, location, saved, Dispatchers.Default, faces, settings, describe)

    /** What is in the box. Compose state, so that the cursor does not jump while typing. */
    var query by mutableStateOf(saved.get<String>(KEY_QUERY).orEmpty())
        private set

    private val typed = saved.getStateFlow(KEY_QUERY, "")

    private val answers: Flow<Answer> = typed
        .transformLatest { text ->
            if (text.isNotBlank()) delay(TYPING_MILLIS)
            emitAll(search.index.map { it to text })
        }
        .combine(location.granted) { (index, text), allowed -> Request(index, text, allowed) }
        .combine(descriptions(), ::Pair)
        .transformLatest { (request, looked) ->
            // Null while the description is still being read: then what was on screen stays there.
            answer(request, looked.found.takeIf { looked.text == request.text })?.let { emit(it) }
        }

    /** What was found by reading [text] as a description. [found] is null until that is known. */
    private data class Looked(val text: String, val found: Described?)

    private fun descriptions(): Flow<Looked> = typed.transformLatest { text ->
        if (text.isBlank()) return@transformLatest emit(Looked(text, Described()))
        emit(Looked(text, null))
        delay(TYPING_MILLIS + DESCRIBE_MILLIS)
        emitAll(
            search.index.map { search.mayDescribe(it, text) }.distinctUntilChanged()
                .flatMapLatest { may -> if (may) describe.find(text.trim()) else flowOf(null) }
                .map { Looked(text, it ?: Described()) },
        )
    }

    val state: StateFlow<SearchUiState> = combine(repository.access, repository.library) { access, library ->
        when {
            access == PhotoAccess.None -> SearchUiState.NoAccess
            library == MediaState.Loading -> SearchUiState.Loading
            library == MediaState.Failed -> SearchUiState.Failed
            else -> SearchUiState.Content(access == PhotoAccess.Partial, Answer.Start(Suggestions()))
        }
    }
        .distinctUntilChanged()
        .flatMapLatest { frame ->
            if (frame !is SearchUiState.Content) {
                flowOf(frame)
            } else {
                flow { emitAll(answers.map { frame.copy(answer = it) }) }
            }
        }
        .flowOn(dispatcher)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SearchUiState.Loading)

    /** Apart from [state], so that searching never waits for faces. */
    val facesCard: StateFlow<FacesCard?> =
        combine(faces.state, faces.index, settings.settings) { state, index, chosen ->
            when {
                chosen == null || chosen.facesCardClosed -> null
                state == FacesState.Off -> FacesCard.Offer
                state is FacesState.On && index.ready && index.named.isEmpty() && index.people.isNotEmpty() ->
                    FacesCard.NamePeople
                else -> null
            }
        }
            .distinctUntilChanged()
            .flowOn(dispatcher)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val describeState: StateFlow<DescribeState> = describe.state

    /** Whether the card that tells about search by description is shown. */
    val describeCard: StateFlow<Boolean> =
        combine(describe.state, settings.settings) { state, chosen ->
            state == DescribeState.Off && chosen?.describeCardClosed == false
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    /** Asked for only while the box is empty, which also gets everything ready for the first search. */
    val examples: StateFlow<List<String>> = typed.map { it.isBlank() }.distinctUntilChanged()
        .flatMapLatest { empty -> if (empty) describe.finding(EXAMPLES).map { it.take(EXAMPLES_SHOWN) } else flow {} }
        .flowOn(dispatcher)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun closeDescribeCard() = settings.closeDescribeCard()

    fun closeFacesCard() = settings.closeFacesCard()

    fun onQuery(text: String) {
        query = text.take(MAX_QUERY)
        saved[KEY_QUERY] = query
    }

    fun retry() = repository.refresh()

    private suspend fun answer(request: Request, described: Described?): Answer? {
        val (index, text, placesAllowed) = request
        val result = search.search(index, text) ?: return Answer.Start(index.suggestions)
        val named = result.places.isNotEmpty() || result.albums.isNotEmpty() || result.people.isNotEmpty()
        val sure = result.items.mapTo(HashSet()) { it.id }
        val others = Described(
            described?.best.orEmpty().filter { it.id !in sure },
            described?.maybe.orEmpty().filter { it.id !in sure },
        )
        if (result.items.isEmpty() && !named && others.isEmpty) {
            if (described == null) return null
            delay(NOTHING_MILLIS)
            return Answer.Nothing(placesUnknown = !placesAllowed)
        }
        return Answer.Found(text, result, others)
    }

    private data class Request(val index: SearchIndex, val text: String, val placesAllowed: Boolean)
}
