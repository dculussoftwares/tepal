package com.dculus.tepal.feature.search

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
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
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest

/** What shows under the search box. */
sealed interface Answer {
    /** The box is empty. */
    data class Start(val suggestions: Suggestions) : Answer

    data class Found(val query: String, val result: SearchResult) : Answer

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

private const val KEY_QUERY = "query"

/** A pause in the typing before searching. */
internal const val TYPING_MILLIS = 120L

/** Longer before saying there is nothing: a word half typed should not be called a failure. */
internal const val NOTHING_MILLIS = 600L

/** The words typed are kept here and in the screen's saved state, and nowhere else. */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class SearchViewModel(
    private val repository: MediaRepository,
    val search: SearchRepository,
    location: LocationPermission,
    private val saved: SavedStateHandle,
    dispatcher: CoroutineDispatcher,
) : ViewModel() {
    @Inject constructor(
        repository: MediaRepository,
        search: SearchRepository,
        location: LocationPermission,
        saved: SavedStateHandle,
    ) : this(repository, search, location, saved, Dispatchers.Default)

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
        .mapLatest { (index, text, allowed) -> answer(index, text, allowed) }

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

    fun onQuery(text: String) {
        query = text.take(MAX_QUERY)
        saved[KEY_QUERY] = query
    }

    fun retry() = repository.refresh()

    private suspend fun answer(index: SearchIndex, text: String, placesAllowed: Boolean): Answer {
        val result = search.search(index, text) ?: return Answer.Start(index.suggestions)
        if (result.items.isEmpty() && result.places.isEmpty() && result.albums.isEmpty()) {
            delay(NOTHING_MILLIS)
            return Answer.Nothing(placesUnknown = !placesAllowed)
        }
        return Answer.Found(text, result)
    }

    private data class Request(val index: SearchIndex, val text: String, val placesAllowed: Boolean)
}
