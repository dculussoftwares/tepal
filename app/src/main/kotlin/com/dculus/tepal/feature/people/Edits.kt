package com.dculus.tepal.feature.people

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dculus.tepal.core.faces.FaceUndo
import com.dculus.tepal.core.faces.Person
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What happened, to tell the person. */
internal sealed interface PeopleMessage {
    data class Joined(val name: String?) : PeopleMessage
    data class TakenOut(val name: String?, val count: Int) : PeopleMessage
    data object SaveFailed : PeopleMessage
    data object DeleteFailed : PeopleMessage
}

/** [undo] takes the change back; [undone] runs after that worked. */
internal class PeopleNotice(
    val message: PeopleMessage,
    val undo: FaceUndo? = null,
    val undone: () -> Unit = {},
)

/** The changes a page asks for: each one finishes even if the page closes, and says when it was not saved. */
internal class FaceEdits(private val model: ViewModel) {
    private val current = MutableStateFlow<PeopleNotice?>(null)
    val notice: StateFlow<PeopleNotice?> = current.asStateFlow()

    private var running = 0
    private val working = MutableStateFlow(false)

    /** True while a change is being saved. */
    val busy: StateFlow<Boolean> = working.asStateFlow()

    fun run(change: suspend () -> Unit) {
        running++
        working.value = true
        model.viewModelScope.launch {
            withContext(NonCancellable) {
                try {
                    change()
                } finally {
                    running--
                    working.value = running > 0
                }
            }
        }
    }

    fun show(notice: PeopleNotice) {
        current.value = notice
    }

    fun failed() = show(PeopleNotice(PeopleMessage.SaveFailed))

    fun dismiss() {
        current.value = null
    }
}

/** Someone else who already has [name]: two groups with one name would be the same person twice. */
internal fun namesake(people: List<Person>, personId: Long, name: String): Person? {
    val wanted = name.trim()
    if (wanted.isEmpty()) return null
    return people.firstOrNull { it.id != personId && it.name?.trim().equals(wanted, ignoreCase = true) }
}
