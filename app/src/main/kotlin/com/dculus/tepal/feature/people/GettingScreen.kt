package com.dculus.tepal.feature.people

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import com.dculus.tepal.R
import com.dculus.tepal.core.faces.FacesState
import com.dculus.tepal.core.ui.HeroProgress
import com.dculus.tepal.core.ui.MessageCard
import com.dculus.tepal.core.ui.MessagePage
import com.dculus.tepal.core.ui.PillButton
import com.dculus.tepal.core.ui.SubPageHeader
import com.dculus.tepal.core.ui.TepalSizes
import kotlin.math.roundToInt

private const val BYTES_PER_MB = 1_000_000.0

/** While Google Play fetches the face model. */
@Composable
internal fun GettingScreen(
    state: FacesState.Getting,
    onBack: () -> Unit,
    onSettings: () -> Unit,
    onConfirm: () -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        SubPageHeader(
            title = stringResource(R.string.people_title),
            subtitle = stringResource(
                when (state.wait) {
                    FacesState.Getting.Wait.None -> R.string.people_getting
                    FacesState.Getting.Wait.Wifi -> R.string.people_wait_wifi
                    FacesState.Getting.Wait.Confirmation -> R.string.people_wait_confirm
                },
            ),
            subtitleModifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            onBack = onBack,
        ) { SettingsGear(onSettings) }
        MessagePage {
            val total = state.totalBytes
            val done = state.downloadedBytes
            HeroProgress(
                title = stringResource(R.string.people_getting),
                number = stringResource(R.string.people_getting_mb, (done / BYTES_PER_MB).roundToInt()),
                of = stringResource(R.string.people_getting_of, (total / BYTES_PER_MB).roundToInt()),
                fraction = if (total > 0) (done.toFloat() / total).coerceIn(0f, 1f) else null,
            )
            Text(
                stringResource(
                    when (state.wait) {
                        FacesState.Getting.Wait.None -> R.string.people_getting_body
                        FacesState.Getting.Wait.Wifi -> R.string.people_wait_wifi_body
                        FacesState.Getting.Wait.Confirmation -> R.string.people_wait_confirm_body
                    },
                ),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth().padding(horizontal = TepalSizes.Space4),
            )
            if (state.wait == FacesState.Getting.Wait.Confirmation) {
                PillButton(stringResource(R.string.people_confirm_download), onConfirm, Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
internal fun GetFailedScreen(
    reason: FacesState.GetFailed.Reason,
    onBack: () -> Unit,
    onSettings: () -> Unit,
    onRetry: () -> Unit,
) {
    val (title, body) = when (reason) {
        FacesState.GetFailed.Reason.NoSpace -> R.string.people_failed_space_title to R.string.people_failed_space_body
        FacesState.GetFailed.Reason.NoNetwork ->
            R.string.people_failed_network_title to R.string.people_failed_network_body
        FacesState.GetFailed.Reason.NotFromPlay ->
            R.string.people_failed_play_title to R.string.people_failed_play_body
        FacesState.GetFailed.Reason.Other -> R.string.people_failed_other_title to R.string.people_failed_other_body
    }
    Column(Modifier.fillMaxSize()) {
        SubPageHeader(title = stringResource(R.string.people_title), onBack = onBack) { SettingsGear(onSettings) }
        MessagePage {
            MessageCard(R.drawable.ic_people_download, stringResource(title), stringResource(body)) {
                // Trying again cannot change where this copy came from.
                if (reason != FacesState.GetFailed.Reason.NotFromPlay) {
                    PillButton(stringResource(R.string.people_try_again), onRetry, Modifier.fillMaxWidth())
                }
            }
        }
    }
}
