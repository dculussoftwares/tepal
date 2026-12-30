package com.dculus.tepal.feature.consent

import androidx.lifecycle.ViewModel
import com.dculus.tepal.core.stats.ConsentChoices
import com.dculus.tepal.core.stats.StatsConsent
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

@HiltViewModel
class ConsentViewModel @Inject constructor(private val consent: StatsConsent) : ViewModel() {
    val answered = consent.answered

    fun save(choices: ConsentChoices) = consent.save(choices)
}
