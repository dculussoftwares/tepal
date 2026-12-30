package com.dculus.tepal.feature.settings

import androidx.lifecycle.ViewModel
import com.dculus.tepal.core.data.SettingsStore
import com.dculus.tepal.core.data.ThemeChoice
import com.dculus.tepal.core.media.MediaRepository
import com.dculus.tepal.core.stats.StatsConsent
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val store: SettingsStore,
    private val repository: MediaRepository,
    private val consent: StatsConsent,
) : ViewModel() {
    val settings = store.settings
    val access = repository.access
    val choices = consent.choices

    fun setTheme(theme: ThemeChoice) = store.setTheme(theme)

    fun setWhatsAppInPhotos(shown: Boolean) = store.setWhatsAppInPhotos(shown)

    fun setUsageStatistics(on: Boolean) = consent.setUsageStatistics(on)

    fun setCrashReports(on: Boolean) = consent.setCrashReports(on)

    fun onAccessMayHaveChanged() = repository.onAccessMayHaveChanged()
}
