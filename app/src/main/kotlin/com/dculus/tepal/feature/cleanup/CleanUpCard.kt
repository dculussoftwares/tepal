package com.dculus.tepal.feature.cleanup

import android.text.format.Formatter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dculus.tepal.R
import com.dculus.tepal.core.ui.PillButton
import com.dculus.tepal.core.ui.PillButtonColors
import com.dculus.tepal.core.ui.TepalCleanUpSizes
import com.dculus.tepal.core.ui.TepalColors
import com.dculus.tepal.core.ui.TepalRadii
import com.dculus.tepal.core.ui.TepalSizes
import com.dculus.tepal.core.ui.LocalTepalPalette

/** The green card at the top of Albums. Shows nothing without a library. */
@Composable
fun CleanUpCard(onOpen: () -> Unit, viewModel: CleanUpCardViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    state?.let { CleanUpCardContent(it, onOpen) }
}

@Composable
internal fun CleanUpCardContent(state: CleanUpCardState, onOpen: () -> Unit) {
    val context = LocalContext.current
    Surface(
        shape = RoundedCornerShape(TepalRadii.Hero),
        color = LocalTepalPalette.current.hero,
        contentColor = TepalColors.OnDark,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = TepalSizes.ScreenPadding)
            .padding(top = TepalSizes.Space8, bottom = TepalSizes.Space4),
    ) {
        Column(
            Modifier.padding(
                start = TepalCleanUpSizes.CardPaddingStart,
                top = TepalCleanUpSizes.CardPadding,
                end = TepalCleanUpSizes.CardPadding,
                bottom = TepalCleanUpSizes.CardPadding,
            ),
        ) {
            Text(
                stringResource(R.string.cleanup_card_title),
                style = MaterialTheme.typography.titleMedium,
                fontSize = TepalCleanUpSizes.CardTitle,
                lineHeight = MaterialTheme.typography.titleLarge.lineHeight,
            )
            // The button goes under the number when large text leaves it no room beside it.
            FlowRow(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(TepalSizes.Space8),
                itemVerticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().padding(top = TepalSizes.Space4),
            ) {
                state.bytes?.let {
                    Text(Formatter.formatShortFileSize(context, it), style = MaterialTheme.typography.displaySmall)
                }
                PillButton(
                    stringResource(R.string.cleanup_card_button),
                    onOpen,
                    colors = PillButtonColors.onHero(),
                )
            }
        }
    }
}
