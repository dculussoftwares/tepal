package com.dculus.tepal.feature.albums

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dculus.tepal.R
import com.dculus.tepal.core.faces.FaceCrop
import com.dculus.tepal.core.faces.FaceIndex
import com.dculus.tepal.core.faces.FaceRepository
import com.dculus.tepal.core.faces.FacesState
import com.dculus.tepal.core.ui.NamedFace
import com.dculus.tepal.core.ui.TepalAlbumsHomeSizes
import com.dculus.tepal.core.ui.TepalRadii
import com.dculus.tepal.core.ui.TepalSizes
import com.dculus.tepal.core.ui.ToolRow
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn

@Immutable
data class NamedPerson(val id: Long, val name: String, val face: FaceCrop)

/** What the People part of the Albums tab shows. */
sealed interface PeopleRow {
    /** The settings have not been read yet. */
    data object Unknown : PeopleRow

    /** Face groups are on, and the saved people have not been read yet. */
    data object Reading : PeopleRow

    /** Face groups are off, or nobody was found. A card leads to the People page, which explains them. */
    data object Find : PeopleRow

    /** There are people and none has a name. */
    data object Name : PeopleRow

    /** The named people who are not hidden, never empty. */
    data class Faces(val people: List<NamedPerson>) : PeopleRow
}

/** Nothing about faces is logged or counted. */
internal fun peopleRowOf(state: FacesState, index: FaceIndex): PeopleRow = when (state) {
    FacesState.Unknown -> PeopleRow.Unknown
    is FacesState.On -> {
        // `people` is already without the hidden ones.
        val named = index.named.mapNotNull { person -> person.name?.let { NamedPerson(person.id, it, person.face) } }
        when {
            named.isNotEmpty() -> PeopleRow.Faces(named)
            !index.ready -> PeopleRow.Reading
            index.people.isNotEmpty() -> PeopleRow.Name
            else -> PeopleRow.Find
        }
    }
    else -> PeopleRow.Find
}

@HiltViewModel
class AlbumsPeopleViewModel(faces: FaceRepository, dispatcher: CoroutineDispatcher) : ViewModel() {
    @Inject constructor(faces: FaceRepository) : this(faces, Dispatchers.Default)

    val row: StateFlow<PeopleRow> = combine(faces.state, faces.index, ::peopleRowOf)
        .distinctUntilChanged()
        .flowOn(dispatcher)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), peopleRowOf(faces.state.value, faces.index.value))
}

/**
 * While it is not yet known what to show, an unseen copy of the likeliest content holds its room, so that what is
 * below does not jump. A change of height after that is animated.
 */
@Composable
internal fun PeopleSection(row: PeopleRow, onOpenPeople: () -> Unit, onOpenPerson: (Long) -> Unit) {
    Column(Modifier.fillMaxWidth().animateContentSize()) {
        when (row) {
            PeopleRow.Unknown -> Unseen { FindCard(R.string.albums_people_find, {}) }
            PeopleRow.Reading -> Unseen {
                Column {
                    PeopleHeader {}
                    // One empty face is as high as a row of them.
                    Text(
                        "\n",
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(top = TepalAlbumsHomeSizes.Face + TepalSizes.Space4),
                    )
                }
            }
            PeopleRow.Find -> FindCard(R.string.albums_people_find, onOpenPeople)
            PeopleRow.Name -> FindCard(R.string.albums_people_name, onOpenPeople)
            is PeopleRow.Faces -> {
                PeopleHeader(onOpenPeople)
                LazyRow(
                    contentPadding = PaddingValues(horizontal = TepalSizes.ScreenPadding),
                    horizontalArrangement = Arrangement.spacedBy(TepalAlbumsHomeSizes.FaceGap),
                ) {
                    items(row.people, key = { it.id }) { person ->
                        NamedFace(
                            person.face,
                            person.name,
                            TepalAlbumsHomeSizes.Face,
                            TepalAlbumsHomeSizes.FaceNameMax,
                            onClick = { onOpenPerson(person.id) },
                            style = MaterialTheme.typography.labelMedium,
                            minLines = 2,
                        )
                    }
                }
            }
        }
    }
}

/** Holds room, and is not there for TalkBack or a finger. */
@Composable
private fun Unseen(content: @Composable () -> Unit) {
    Box(Modifier.alpha(0f).clearAndSetSemantics {}) { content() }
}

@Composable
private fun PeopleHeader(onSeeAll: () -> Unit) {
    SectionHeader(
        stringResource(R.string.albums_people),
        stringResource(R.string.albums_see_all),
        stringResource(R.string.albums_see_all_people),
        onSeeAll,
    )
}

@Composable
private fun FindCard(hint: Int, onOpen: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(TepalRadii.Card),
        color = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = TepalSizes.ScreenPadding, end = TepalSizes.ScreenPadding, top = TepalSizes.Space12),
    ) {
        ToolRow(
            R.drawable.ic_people,
            stringResource(R.string.albums_people),
            stringResource(hint),
            onOpen,
            Modifier.padding(horizontal = TepalSizes.Space16),
        )
    }
}
