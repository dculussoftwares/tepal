package com.dculus.tepal.feature.consent

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import androidx.core.net.toUri
import com.dculus.tepal.core.ui.LocalTepalPalette
import com.dculus.tepal.R
import com.dculus.tepal.core.stats.ConsentChoices
import com.dculus.tepal.core.stats.PRIVACY_POLICY_URL
import com.dculus.tepal.core.ui.PillButton
import com.dculus.tepal.core.ui.PillButtonColors
import com.dculus.tepal.core.ui.SideBySide
import com.dculus.tepal.core.ui.TepalColors
import com.dculus.tepal.core.ui.TepalRadii
import com.dculus.tepal.core.ui.TepalSizes

/** Looks like the welcome screen. Both switches start off, and both buttons look the same. */
@Composable
internal fun ConsentScreen(onSave: (ConsentChoices) -> Unit, modifier: Modifier = Modifier) {
    var statistics by rememberSaveable { mutableStateOf(false) }
    var crashes by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    val palette = LocalTepalPalette.current
    BoxWithConstraints(modifier.fillMaxSize().background(palette.hero).safeDrawingPadding()) {
        val height = maxHeight
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        ) {
            // As tall as the screen, so the buttons sit at the bottom; taller text scrolls.
            Column(
                verticalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .widthIn(max = TepalSizes.ContentMaxWidth)
                    .fillMaxWidth()
                    .heightIn(min = height)
                    .padding(horizontal = TepalSizes.Space28),
            ) {
                Column {
                    Text(
                        stringResource(R.string.consent_title),
                        style = MaterialTheme.typography.displayLarge,
                        color = palette.onHero,
                        modifier = Modifier.padding(top = TepalSizes.WelcomeTop).semantics { heading() },
                    )
                    Text(
                        stringResource(R.string.consent_body),
                        style = MaterialTheme.typography.bodyLarge,
                        color = palette.onHero,
                        modifier = Modifier.padding(top = TepalSizes.Space16),
                    )
                    Column(
                        Modifier
                            .padding(top = TepalSizes.Space28)
                            .fillMaxWidth()
                            .background(palette.heroCard, RoundedCornerShape(TepalRadii.Card))
                            .padding(horizontal = TepalSizes.Space20, vertical = TepalSizes.Space4),
                    ) {
                        Choice(R.string.consent_statistics, R.string.consent_statistics_detail, statistics) {
                            statistics = it
                        }
                        HorizontalDivider(thickness = TepalSizes.Divider, color = palette.heroCardDivider)
                        Choice(R.string.consent_crashes, R.string.consent_crashes_detail, crashes) { crashes = it }
                    }
                    Text(
                        stringResource(R.string.consent_never),
                        style = MaterialTheme.typography.bodyLarge,
                        color = palette.onHero,
                        modifier = Modifier.padding(top = TepalSizes.Space16),
                    )
                    TextButton(
                        onClick = { context.openPrivacyPolicy() },
                        colors = PillButtonColors.textOnHero(),
                        // In line with the text above it.
                        contentPadding = PaddingValues(vertical = TepalSizes.Space8),
                        modifier = Modifier.heightIn(min = TepalSizes.MinTouchTarget),
                    ) {
                        Text(
                            stringResource(R.string.consent_policy),
                            style = MaterialTheme.typography.labelLarge,
                            textDecoration = TextDecoration.Underline,
                        )
                    }
                }
                SideBySide(Modifier.fillMaxWidth().padding(vertical = TepalSizes.Space24)) {
                    PillButton(
                        stringResource(R.string.consent_not_now),
                        onClick = { onSave(ConsentChoices()) },
                        colors = PillButtonColors.onHero(),
                        minHeight = TepalSizes.MinTouchTarget,
                    )
                    PillButton(
                        stringResource(R.string.consent_save),
                        onClick = { onSave(ConsentChoices(statistics, crashes)) },
                        colors = PillButtonColors.onHero(),
                        minHeight = TepalSizes.MinTouchTarget,
                    )
                }
            }
        }
    }
}

/** The whole row is the switch, for a large target and one TalkBack stop. */
@Composable
private fun Choice(@StringRes title: Int, @StringRes detail: Int, on: Boolean, onChange: (Boolean) -> Unit) {
    val palette = LocalTepalPalette.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(TepalSizes.Space14),
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(value = on, role = Role.Switch, onValueChange = onChange)
            .padding(vertical = TepalSizes.Space14),
    ) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(title), style = MaterialTheme.typography.labelLarge, color = palette.onHeroCard)
            Text(stringResource(detail), style = MaterialTheme.typography.bodySmall, color = palette.mutedOnHeroCard)
        }
        Switch(
            checked = on,
            onCheckedChange = null,
            colors = SwitchDefaults.colors(
                checkedThumbColor = TepalColors.Surface,
                checkedTrackColor = TepalColors.HeroGreen,
                uncheckedThumbColor = TepalColors.Surface,
                uncheckedTrackColor = palette.heroCardSwitchOff,
                uncheckedBorderColor = palette.heroCardSwitchOff,
            ),
        )
    }
}

private fun Context.openPrivacyPolicy() {
    try {
        startActivity(Intent(Intent.ACTION_VIEW, PRIVACY_POLICY_URL.toUri()))
    } catch (_: ActivityNotFoundException) {
        // No browser: show the address, so it can be read on another device.
        Toast.makeText(this, PRIVACY_POLICY_URL, Toast.LENGTH_LONG).show()
    }
}
