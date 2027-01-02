package com.dculus.tepal.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dculus.tepal.core.data.SettingsStore
import com.dculus.tepal.core.data.ThemeChoice
import com.dculus.tepal.core.describe.DescribeRepository
import com.dculus.tepal.core.describe.DescribeState
import com.dculus.tepal.core.faces.FaceRepository
import com.dculus.tepal.core.faces.FacesState
import com.dculus.tepal.core.media.MediaRepository
import com.dculus.tepal.core.stats.StatsConsent
import com.dculus.tepal.core.text.TextInPhotos
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What the face groups row says. [named] is null until the saved groups have been read. */
internal data class FacesLine(val state: FacesState = FacesState.Unknown, val named: Int? = null)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val store: SettingsStore,
    private val repository: MediaRepository,
    private val consent: StatsConsent,
    faceGroups: FaceRepository,
    private val text: TextInPhotos,
    search: DescribeRepository,
) : ViewModel() {
    val settings = store.settings
    val access = repository.access
    val choices = consent.choices
    internal val faces: StateFlow<FacesLine> = combine(faceGroups.state, faceGroups.index) { state, index ->
        FacesLine(state, index.named.size.takeIf { index.ready })
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), FacesLine(faceGroups.state.value))

    internal val describe: StateFlow<DescribeState> = search.state

    private val mutableTextBytes = MutableStateFlow(0L)

    /** How much space the download for text in photos takes, 0 without one. */
    val textBytes: StateFlow<Long> = mutableTextBytes.asStateFlow()

    fun lookForTextModels() {
        viewModelScope.launch { mutableTextBytes.value = textModelBytes() }
    }

    private suspend fun textModelBytes() = withContext(Dispatchers.IO) {
        text.models.check()
        text.models.bytes()
    }

    fun removeTextModels(onFailed: () -> Unit) {
        viewModelScope.launch {
            val removed = text.models.remove()
            mutableTextBytes.value = if (removed) 0 else textModelBytes()
            if (!removed) onFailed()
        }
    }

    fun setTheme(theme: ThemeChoice) = store.setTheme(theme)

    fun setWhatsAppInPhotos(shown: Boolean) = store.setWhatsAppInPhotos(shown)

    fun setUsageStatistics(on: Boolean) = consent.setUsageStatistics(on)

    fun setCrashReports(on: Boolean) = consent.setCrashReports(on)

    fun onAccessMayHaveChanged() = repository.onAccessMayHaveChanged()
}
