package com.dculus.tepal.feature.people

import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dculus.tepal.core.faces.FaceIndex
import com.dculus.tepal.core.faces.FaceRepository
import com.dculus.tepal.core.faces.Person
import com.dculus.tepal.core.media.MediaItem
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn

/** The argument of [PersonRoute]. */
internal const val PERSON_ID = "personId"
private const val SHOWN_ID = "shownPerson"
private const val WITH_ID = "withPerson"
private const val MAX_CHIPS = 3

/** One cell of a person's page: the name of a month, or a photo of it. */
@Immutable
internal sealed interface PersonRow {
    /** Null for photos without a date. */
    val month: YearMonth?

    /** [firstId], the first photo under it, keeps the key of each heading different. */
    data class Month(override val month: YearMonth?, val firstId: Long) : PersonRow
    data class Photo(val item: MediaItem, override val month: YearMonth?) : PersonRow
}

@Immutable
internal data class PersonUi(
    val ready: Boolean = false,
    val personId: Long = 0,
    /** Null once they are gone or hidden. */
    val person: Person? = null,
    /** The named people most often in the same photos. */
    val chips: List<Person> = emptyList(),
    val withId: Long? = null,
    /** The photos shown: all of them, or those also showing [withId]. */
    val items: List<MediaItem> = emptyList(),
    val rows: List<PersonRow> = emptyList(),
    val firstYear: Int? = null,
    val lastYear: Int? = null,
    /** Who they could be joined with. */
    val others: List<Person> = emptyList(),
    val everyone: List<Person> = emptyList(),
)

internal fun personUi(index: FaceIndex, personId: Long, withId: Long?, zone: ZoneId): PersonUi {
    val person = index.people.firstOrNull { it.id == personId }
        ?: return PersonUi(ready = index.ready, personId = personId, everyone = index.people)

    val together = HashMap<Long, Int>()
    for (item in person.items) {
        for (other in index.inPhoto[item.id].orEmpty()) {
            if (other != personId) together[other] = (together[other] ?: 0) + 1
        }
    }
    val chips = index.people
        .filter { it.name != null && it.id in together }
        .sortedByDescending { together.getValue(it.id) }
        .take(MAX_CHIPS)
    val chosen = withId?.takeIf { id -> chips.any { it.id == id } }
    val items = if (chosen == null) person.items else person.items.filter { chosen in index.inPhoto[it.id].orEmpty() }

    val rows = ArrayList<PersonRow>(items.size + items.size / 16)
    var month: YearMonth? = null
    var first = true
    for (item in items) {
        val of = item.takenAtMillis.takeIf { it > 0 }?.let { YearMonth.from(Instant.ofEpochMilli(it).atZone(zone)) }
        if (first || of != month) {
            month = of
            first = false
            rows += PersonRow.Month(of, item.id)
        }
        rows += PersonRow.Photo(item, of)
    }

    var oldest = Long.MAX_VALUE
    var newest = 0L
    for (item in person.items) {
        val at = item.takenAtMillis
        if (at <= 0) continue
        if (at < oldest) oldest = at
        if (at > newest) newest = at
    }
    fun year(millis: Long) = Instant.ofEpochMilli(millis).atZone(zone).year

    return PersonUi(
        ready = index.ready,
        personId = personId,
        person = person,
        chips = chips,
        withId = chosen,
        items = items,
        rows = rows,
        firstYear = if (newest > 0) year(oldest) else null,
        lastYear = if (newest > 0) year(newest) else null,
        others = index.people.filter { it.id != personId },
        everyone = index.people,
    )
}

@HiltViewModel
internal class PersonViewModel(
    private val saved: SavedStateHandle,
    private val faces: FaceRepository,
    dispatcher: CoroutineDispatcher,
) : ViewModel() {
    @Inject constructor(saved: SavedStateHandle, faces: FaceRepository) : this(saved, faces, Dispatchers.Default)

    val edits = FaceEdits(this)

    // Not the route's own id: after a join the page goes on with the group that is left.
    private val shown = saved.getStateFlow(SHOWN_ID, checkNotNull(saved.get<Long>(PERSON_ID)))
    private val with = saved.getStateFlow(WITH_ID, NOBODY)

    val ui: StateFlow<PersonUi> = combine(faces.index, shown, with) { index, id, other ->
        personUi(index, id, other.takeIf { it != NOBODY }, ZoneId.systemDefault())
    }
        .flowOn(dispatcher)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PersonUi())

    fun showWith(personId: Long?) {
        saved[WITH_ID] = personId ?: NOBODY
    }

    fun rename(name: String) {
        val id = shown.value
        edits.run { if (!faces.rename(id, name)) edits.failed() }
    }

    fun setMainPhoto(itemId: Long) {
        val id = shown.value
        edits.run { if (!faces.setMainPhoto(id, itemId)) edits.failed() }
    }

    fun hide() {
        val id = shown.value
        edits.run { if (!faces.setHidden(id, true)) edits.failed() }
    }

    /** Puts this person and [other] together under whichever has a name, this one if both or neither. */
    fun join(other: Person) {
        val person = ui.value.person ?: return
        if (person.name == null && other.name != null) {
            join(person.id, other)
        } else {
            join(other.id, person)
        }
    }

    /** Everything of [from] goes to [into], and the page shows [into]. */
    fun join(from: Long, into: Person) {
        if (edits.busy.value) return
        val before = shown.value
        edits.run {
            // Before the change, so the page is never on a group that is gone.
            saved[SHOWN_ID] = into.id
            val undo = faces.join(from, into.id)
            if (undo == null) {
                saved[SHOWN_ID] = before
                edits.failed()
            } else {
                edits.show(PeopleNotice(PeopleMessage.Joined(into.name), undo) { saved[SHOWN_ID] = before })
            }
        }
    }

    fun takeOut(itemIds: Set<Long>) {
        val person = ui.value.person ?: return
        if (itemIds.isEmpty()) return
        edits.run {
            val undo = faces.takeOut(person.id, itemIds)
            if (undo == null) {
                edits.failed()
            } else {
                edits.show(PeopleNotice(PeopleMessage.TakenOut(person.name, itemIds.size), undo))
            }
        }
    }

    fun undo() {
        val notice = edits.notice.value ?: return
        val change = notice.undo ?: return
        edits.dismiss()
        edits.run { if (faces.undo(change)) notice.undone() else edits.failed() }
    }

    private companion object {
        const val NOBODY = Long.MIN_VALUE
    }
}
