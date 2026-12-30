package com.dculus.tepal.feature.consent

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dculus.tepal.core.ui.SystemBarIcons

/**
 * Asks once, after the welcome screen. It stands in front of the whole app rather than over it, so it can never
 * cover something the person is in the middle of.
 */
@Composable
fun ConsentGate(viewModel: ConsentViewModel = hiltViewModel(), content: @Composable () -> Unit) {
    val answered by viewModel.answered.collectAsStateWithLifecycle()
    if (answered) {
        content()
    } else {
        SystemBarIcons(darkStatus = false, darkNavigation = false)
        ConsentScreen(onSave = viewModel::save)
    }
}
