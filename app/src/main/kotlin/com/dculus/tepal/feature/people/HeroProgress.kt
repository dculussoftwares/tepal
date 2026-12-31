package com.dculus.tepal.feature.people

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import com.dculus.tepal.core.ui.LocalTepalPalette
import com.dculus.tepal.core.ui.TepalPeopleSizes
import com.dculus.tepal.core.ui.TepalRadii
import com.dculus.tepal.core.ui.TepalSizes

/**
 * The hero card with a big number and a bar, for the download and for looking at photos. A null [fraction] is a bar
 * that only says something is happening.
 */
@Composable
internal fun HeroProgress(
    title: String,
    number: String,
    of: String,
    fraction: Float?,
    modifier: Modifier = Modifier,
    button: (@Composable () -> Unit)? = null,
) {
    val palette = LocalTepalPalette.current
    Surface(
        shape = RoundedCornerShape(TepalRadii.Hero),
        color = palette.hero,
        contentColor = palette.onHero,
        modifier = modifier.widthIn(max = TepalSizes.ContentMaxWidth).fillMaxWidth(),
    ) {
        Column(
            Modifier.padding(
                start = TepalSizes.Space24,
                end = TepalSizes.Space24,
                top = TepalSizes.Space20,
                bottom = TepalSizes.Space24,
            ),
        ) {
            FlowRow(
                horizontalArrangement = Arrangement.SpaceBetween,
                itemVerticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(title, style = MaterialTheme.typography.labelLarge)
                button?.invoke()
            }
            Text(
                number,
                style = MaterialTheme.typography.displaySmall.copy(
                    fontSize = TepalPeopleSizes.BigNumber,
                    lineHeight = TepalPeopleSizes.BigNumberLineHeight,
                ),
            )
            Text(of, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(bottom = TepalSizes.Space14))
            val bar = Modifier.fillMaxWidth().height(TepalPeopleSizes.ProgressHeight).clip(CircleShape)
            if (fraction == null) {
                LinearProgressIndicator(
                    color = palette.onHero,
                    trackColor = palette.heroTrack,
                    modifier = bar.semantics { contentDescription = title },
                )
            } else {
                Box(
                    bar.background(palette.heroTrack).semantics(mergeDescendants = true) {
                        contentDescription = title
                        progressBarRangeInfo = ProgressBarRangeInfo(fraction, 0f..1f)
                    },
                ) {
                    Box(Modifier.fillMaxWidth(fraction).fillMaxHeight().background(palette.onHero, CircleShape))
                }
            }
        }
    }
}
