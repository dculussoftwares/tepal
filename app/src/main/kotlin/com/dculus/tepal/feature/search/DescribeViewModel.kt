package com.dculus.tepal.feature.search

import android.app.Activity
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dculus.tepal.core.data.SettingsStore
import com.dculus.tepal.core.describe.DescribeRepository
import com.dculus.tepal.core.media.MediaRepository
import com.dculus.tepal.core.media.PhotoAccess
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** The page about search by description: turning it on and off, and how far it is. */
@HiltViewModel
internal class DescribeViewModel @Inject constructor(
    private val describe: DescribeRepository,
    settings: SettingsStore,
    media: MediaRepository,
) : ViewModel() {
    private val space = MutableStateFlow<Long?>(null)
    private val deleteFailed = MutableStateFlow(false)
    private val turningOff = MutableStateFlow(false)

    val ui: StateFlow<DescribeUi> =
        combine(describe.state, settings.settings, space, deleteFailed, media.access) { state, saved, space, failed, access ->
            DescribeUi(
                state = state,
                onlyWhileCharging = saved?.describeOnlyWhileCharging != false,
                spaceUsed = space,
                deleteFailed = failed,
                partial = access == PhotoAccess.Partial,
            )
        }.combine(turningOff) { ui, off -> ui.copy(turningOff = off) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DescribeUi(describe.state.value))

    fun countSpace() {
        viewModelScope.launch { space.value = describe.spaceUsed() }
    }

    fun turnOn() = describe.turnOn()

    /** [onDone] when everything is deleted and there is nothing left to set. */
    fun turnOff(onDone: () -> Unit) {
        if (turningOff.value) return
        turningOff.value = true
        viewModelScope.launch {
            if (describe.turnOff()) return@launch onDone()
            turningOff.value = false
            deleteFailed.value = true
        }
    }

    fun noticeSeen() {
        deleteFailed.value = false
    }

    fun confirmDownload(activity: Activity) = describe.confirmDownload(activity)

    fun setOnlyWhileCharging(only: Boolean) = describe.setOnlyWhileCharging(only)
}
