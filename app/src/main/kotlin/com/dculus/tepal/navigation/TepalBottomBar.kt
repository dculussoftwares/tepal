package com.dculus.tepal.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import com.dculus.tepal.core.ui.TepalRadii
import com.dculus.tepal.core.ui.TepalSizes

@Composable
fun TepalBottomBar(
    selected: TopLevelTab,
    onSelect: (TopLevelTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(topStart = TepalRadii.BottomBarTop, topEnd = TepalRadii.BottomBarTop),
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier
                // Not safeDrawing: the bar stays under the keyboard rather than riding on it, over the results.
                .windowInsetsPadding(
                    WindowInsets.navigationBars.union(WindowInsets.displayCutout)
                        .only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal),
                )
                .padding(horizontal = TepalSizes.BottomBarPadding)
                .selectableGroup(),
        ) {
            TopLevelTab.entries.forEach { tab ->
                Tab(
                    tab = tab,
                    selected = tab == selected,
                    onClick = { onSelect(tab) },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun Tab(tab: TopLevelTab, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val contentColor = if (selected) colors.onSecondaryContainer else colors.onSurfaceVariant
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(TepalSizes.TabLabelGap, Alignment.CenterVertically),
        // heightIn, not height: large text must be able to grow the bar.
        modifier = modifier
            .selectable(selected = selected, onClick = onClick, role = Role.Tab)
            .heightIn(min = TepalSizes.BottomBarHeight),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(TepalSizes.TabIndicatorWidth, TepalSizes.TabIndicatorHeight)
                .background(if (selected) colors.secondaryContainer else Color.Transparent, CircleShape),
        ) {
            Icon(
                painter = painterResource(tab.icon),
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(TepalSizes.TabIcon),
            )
        }
        // Beyond this the four names run into each other.
        val density = LocalDensity.current
        val capped = Density(density.density, density.fontScale.coerceAtMost(MOST_LABEL_SCALE))
        CompositionLocalProvider(LocalDensity provides capped) {
            Text(
                text = stringResource(tab.label),
                style = MaterialTheme.typography.labelMedium,
                color = contentColor,
                textAlign = TextAlign.Center,
            )
        }
    }
}

private const val MOST_LABEL_SCALE = 1.6f
