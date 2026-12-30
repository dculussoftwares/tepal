package com.dculus.tepal.feature.places

import androidx.lifecycle.ViewModel
import com.dculus.tepal.core.places.PlaceRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

@HiltViewModel
class PlacesViewModel @Inject constructor(val repository: PlaceRepository) : ViewModel() {
    val index = repository.index
}
