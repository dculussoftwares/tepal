package com.dculus.tepal.core.faces

import android.app.Activity
import com.dculus.tepal.core.media.MediaItem
import com.dculus.tepal.core.media.item
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow

fun person(id: Long, name: String? = null, items: List<MediaItem>) =
    Person(id, name, FaceCrop(items.first(), 0f, 0f, 1f, 1f), items)

fun person(id: Long, name: String? = null, ids: LongRange) = person(id, name, ids.map { item(it) })

/** Puts the people in the order the real index has and says who is in which photo. */
fun faceIndex(people: List<Person>, pairs: List<SamePair> = emptyList(), hidden: List<Person> = emptyList()) =
    FaceIndex(
        people = people.sortedWith(compareBy<Person> { it.name == null }.thenByDescending { it.items.size }),
        hidden = hidden,
        pairs = pairs,
        inPhoto = people.flatMap { person -> person.items.map { it.id to person.id } }
            .groupBy({ it.first }, { it.second })
            .mapValues { it.value.toSet() },
        ready = true,
    )

/** Keeps the people in memory and changes them as the real one would. */
class FakeFaceRepository(
    index: FaceIndex = FaceIndex(ready = true),
    state: FacesState = FacesState.On(10, 10, FacesState.On.Activity.Done),
) : FaceRepository {
    override val state = MutableStateFlow(state)
    override val index = MutableStateFlow(index)

    /** What was asked, in order. */
    val calls = mutableListOf<String>()

    /** Every change then says it was not saved. */
    var fails = false

    /** When set, changes wait for it, so a test can look while one is being saved. */
    var gate: CompletableDeferred<Unit>? = null

    var watching = false
    var space = 18_000_000L

    private class Before(val index: FaceIndex) : FaceUndo

    private fun edit(call: String, change: (FaceIndex) -> FaceIndex): Before? {
        calls += call
        if (fails) return null
        val before = Before(index.value)
        index.value = change(index.value)
        return before
    }

    private fun FaceIndex.with(people: List<Person> = this.people, hidden: List<Person> = this.hidden) = faceIndex(
        people,
        pairs.mapNotNull { pair ->
            val first = people.firstOrNull { it.id == pair.first.id }
            val second = people.firstOrNull { it.id == pair.second.id }
            if (first == null || second == null) null else SamePair(first, second)
        },
        hidden,
    )

    override fun turnOn() {
        calls += "turnOn"
        state.value = FacesState.Getting(0, 58_000_000)
    }

    override suspend fun turnOff(): Boolean {
        gate?.await()
        calls += "turnOff"
        state.value = FacesState.Off
        if (fails) return false
        index.value = FaceIndex(ready = true)
        return true
    }

    override fun confirmDownload(activity: Activity) {
        calls += "confirmDownload"
    }

    override fun setPaused(paused: Boolean) {
        calls += "setPaused $paused"
        val on = state.value as? FacesState.On ?: return
        state.value = on.copy(activity = if (paused) FacesState.On.Activity.Paused else FacesState.On.Activity.Running)
    }

    override fun setOnlyWhileCharging(only: Boolean) {
        calls += "setOnlyWhileCharging $only"
    }

    override fun setWatched(watched: Boolean) {
        watching = watched
    }

    override suspend fun spaceUsed() = space

    override suspend fun rename(personId: Long, name: String): Boolean {
        gate?.await()
        return edit("rename $personId $name") { index ->
            index.with(index.people.map { if (it.id == personId) it.copy(name = name.ifBlank { null }) else it })
        } != null
    }

    override suspend fun setMainPhoto(personId: Long, itemId: Long): Boolean =
        edit("setMainPhoto $personId $itemId") { it } != null

    override suspend fun join(from: Long, into: Long): FaceUndo? {
        gate?.await()
        return edit("join $from $into") { index ->
            val gone = index.people.first { it.id == from }
            index.with(
                index.people.filter { it.id != from }.map { kept ->
                    if (kept.id != into) {
                        kept
                    } else {
                        kept.copy(
                            name = kept.name ?: gone.name,
                            items = (kept.items + gone.items).distinctBy { it.id }.sortedByDescending { it.takenAtMillis },
                        )
                    }
                },
            )
        }
    }

    override suspend fun notSame(first: Long, second: Long): Boolean = edit("notSame $first $second") { index ->
        index.copy(pairs = index.pairs.filterNot { it.first.id == first && it.second.id == second })
    } != null

    override suspend fun setHidden(personId: Long, hidden: Boolean): Boolean =
        edit("setHidden $personId $hidden") { index ->
            val person = (index.people + index.hidden).first { it.id == personId }
            if (hidden) {
                index.with(index.people - person, index.hidden + person)
            } else {
                index.with(index.people + person, index.hidden - person)
            }
        } != null

    override suspend fun takeOut(personId: Long, itemIds: Set<Long>): FaceUndo? {
        gate?.await()
        return edit("takeOut $personId ${itemIds.sorted()}") { index ->
            index.with(
                index.people.mapNotNull { person ->
                    if (person.id != personId) return@mapNotNull person
                    val left = person.items.filter { it.id !in itemIds }
                    if (left.isEmpty()) null else person.copy(items = left)
                },
            )
        }
    }

    override suspend fun undo(change: FaceUndo): Boolean = edit("undo") { (change as Before).index } != null
}
