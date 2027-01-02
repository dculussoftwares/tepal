package com.dculus.tepal.feature.memories

import androidx.lifecycle.ViewModel
import com.dculus.tepal.core.memories.MemoriesRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

/** For the row on Photos and the card on Tools. */
@HiltViewModel
class MemoriesCardViewModel @Inject constructor(private val repository: MemoriesRepository) : ViewModel() {
    val memories = repository.state

    fun onReturn() = repository.refresh()
}
