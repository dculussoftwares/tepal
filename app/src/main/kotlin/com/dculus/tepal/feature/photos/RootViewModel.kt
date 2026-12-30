package com.dculus.tepal.feature.photos

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dculus.tepal.core.media.MediaRepository
import com.dculus.tepal.core.media.PhotoAccess
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Decides between the welcome screen and the app. */
@HiltViewModel
class RootViewModel @Inject constructor(
    private val repository: MediaRepository,
    private val store: WelcomeStore,
) : ViewModel() {
    private val answered = MutableStateFlow(false)

    /** Null until it is known, which only happens when there is no access to begin with. */
    val showWelcome: StateFlow<Boolean?> =
        combine(repository.access, store.isDone, answered) { access, done, answered ->
            access == PhotoAccess.None && !done && !answered
        }.stateIn(
            viewModelScope,
            SharingStarted.Eagerly,
            if (repository.access.value == PhotoAccess.None) null else false,
        )

    init {
        // Having access is a choice already made, so losing it later does not bring the welcome back.
        viewModelScope.launch {
            repository.access.first { it != PhotoAccess.None }
            store.markDone()
        }
    }

    fun onWelcomeAnswered() {
        answered.value = true
        repository.onAccessMayHaveChanged()
        viewModelScope.launch { store.markDone() }
    }
}
