package com.dculus.tepal.feature.people

import androidx.lifecycle.ViewModel
import com.dculus.tepal.core.data.SettingsStore
import com.dculus.tepal.core.faces.FaceRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map

/** People settings and the list of hidden people. */
@HiltViewModel
internal class PeopleSettingsViewModel @Inject constructor(
    private val faces: FaceRepository,
    settings: SettingsStore,
) : ViewModel() {
    val state = faces.state
    val index = faces.index
    val onlyWhileCharging: Flow<Boolean> = settings.settings.map { it?.facesOnlyWhileCharging != false }

    val edits = FaceEdits(this)

    private val bytes = MutableStateFlow<Long?>(null)

    /** Null until counted. */
    val spaceUsed: StateFlow<Long?> = bytes.asStateFlow()

    private val off = MutableStateFlow(false)

    /** Everything was deleted and there is nothing left to set. */
    val turnedOff: StateFlow<Boolean> = off.asStateFlow()

    fun countSpace() = edits.run { bytes.value = faces.spaceUsed() }

    fun setOnlyWhileCharging(only: Boolean) = faces.setOnlyWhileCharging(only)

    fun turnOff() {
        if (edits.busy.value) return
        edits.run {
            if (faces.turnOff()) {
                off.value = true
            } else {
                edits.show(PeopleNotice(PeopleMessage.DeleteFailed))
                bytes.value = faces.spaceUsed()
            }
        }
    }

    fun showAgain(personId: Long) = edits.run {
        if (!faces.setHidden(personId, false)) edits.failed()
    }

    fun leftAfterTurningOff() {
        off.value = false
    }
}
