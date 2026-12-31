package com.dculus.tepal.feature.photos

import android.os.Build
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import com.dculus.tepal.R
import com.dculus.tepal.core.media.PhotoPermissions
import com.dculus.tepal.core.ui.PillButton
import com.dculus.tepal.core.ui.PillButtonColors
import com.dculus.tepal.core.ui.rememberAccessRequest
import com.dculus.tepal.core.ui.TepalColors
import com.dculus.tepal.core.ui.LocalTepalPalette
import com.dculus.tepal.core.ui.TepalRadii
import com.dculus.tepal.core.ui.TepalSizes

/** The first screen, until the person has answered Android's question once. */
@Composable
fun WelcomeScreen(onAnswer: () -> Unit, modifier: Modifier = Modifier) {
    val request = rememberAccessRequest(onAnswer)
    WelcomeContent(
        canChooseSome = PhotoPermissions.canChooseSome(Build.VERSION.SDK_INT),
        onAsk = request.ask,
        modifier = modifier,
    )
}

@Composable
internal fun WelcomeContent(canChooseSome: Boolean, onAsk: () -> Unit, modifier: Modifier = Modifier) {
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
                    // The app icon. Its picture leaves a wide margin for Android to crop, which is not needed here.
                    Box(
                        Modifier
                            .padding(top = TepalSizes.Space24)
                            .size(TepalSizes.WelcomeMark)
                            .clip(RoundedCornerShape(TepalRadii.LargeTile))
                            .background(TepalColors.Ink),
                    ) {
                        Image(
                            painterResource(R.drawable.ic_launcher_foreground),
                            contentDescription = null,
                            modifier = Modifier.fillMaxSize().scale(ICON_ZOOM),
                        )
                    }
                    Text(
                        stringResource(R.string.welcome_title),
                        style = MaterialTheme.typography.displayLarge,
                        color = palette.onHero,
                        modifier = Modifier.padding(top = TepalSizes.Space24).semantics { heading() },
                    )
                    Text(
                        stringResource(R.string.welcome_body),
                        style = MaterialTheme.typography.bodyLarge,
                        color = palette.onHero,
                        modifier = Modifier.padding(top = TepalSizes.Space16),
                    )
                    Points(Modifier.padding(top = TepalSizes.Space28))
                }
                Column(
                    verticalArrangement = Arrangement.spacedBy(TepalSizes.Space8),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxWidth().padding(vertical = TepalSizes.Space24),
                ) {
                    PillButton(
                        stringResource(R.string.welcome_allow),
                        onAsk,
                        icon = R.drawable.ic_arrow_forward,
                        colors = PillButtonColors.onHero(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    // Android's one dialog offers both choices.
                    if (canChooseSome) {
                        TextButton(onClick = onAsk, colors = PillButtonColors.textOnHero()) {
                            Text(
                                stringResource(R.string.photos_choose_some),
                                style = MaterialTheme.typography.labelLarge,
                                textDecoration = TextDecoration.Underline,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Points(modifier: Modifier = Modifier) {
    val palette = LocalTepalPalette.current
    Column(
        modifier
            .fillMaxWidth()
            .background(palette.heroCard, RoundedCornerShape(TepalRadii.Card))
            .padding(horizontal = TepalSizes.Space20, vertical = TepalSizes.Space4),
    ) {
        Point(R.drawable.ic_lock, R.string.welcome_uploaded, R.string.welcome_uploaded_detail)
        HorizontalDivider(thickness = TepalSizes.Divider, color = palette.heroCardDivider)
        Point(R.drawable.ic_copy, R.string.welcome_originals, R.string.welcome_originals_detail)
        HorizontalDivider(thickness = TepalSizes.Divider, color = palette.heroCardDivider)
        Point(R.drawable.ic_undo, R.string.welcome_undo, R.string.welcome_undo_detail)
    }
}

@Composable
private fun Point(@DrawableRes icon: Int, @StringRes title: Int, @StringRes detail: Int) {
    val palette = LocalTepalPalette.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(TepalSizes.Space14),
        modifier = Modifier.padding(vertical = TepalSizes.Space12).semantics(mergeDescendants = true) {},
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(TepalSizes.WelcomePointIconBox).background(palette.heroCardIcon, CircleShape),
        ) {
            Icon(
                painterResource(icon),
                contentDescription = null,
                tint = palette.onHeroCardIcon,
                modifier = Modifier.size(TepalSizes.WelcomePointIcon),
            )
        }
        Column {
            Text(stringResource(title), style = MaterialTheme.typography.labelLarge, color = palette.onHeroCard)
            Text(stringResource(detail), style = MaterialTheme.typography.bodySmall, color = palette.mutedOnHeroCard)
        }
    }
}

private const val ICON_ZOOM = 1.35f
