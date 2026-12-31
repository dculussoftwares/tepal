package com.dculus.tepal.feature.people

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.zIndex
import com.dculus.tepal.R
import com.dculus.tepal.core.ui.LocalTepalPalette
import com.dculus.tepal.core.ui.PillButton
import com.dculus.tepal.core.ui.TepalPeopleSizes
import com.dculus.tepal.core.ui.TepalRadii
import com.dculus.tepal.core.ui.TepalSizes

/** Says what face groups are and asks before anything is read or downloaded. */
@Composable
internal fun IntroScreen(onTurnOn: () -> Unit, onBack: () -> Unit) {
    val palette = LocalTepalPalette.current
    Surface(Modifier.fillMaxSize(), color = palette.hero, contentColor = palette.onHero) {
        BoxWithConstraints(Modifier.safeDrawingPadding()) {
            val height = maxHeight
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
            ) {
                // At least a screen tall, so the card sits at the foot when there is room.
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth().heightIn(min = height),
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(start = TepalSizes.Space8, top = TepalSizes.TitlePaddingTop),
                        ) {
                            IconButton(onClick = onBack) {
                                Icon(painterResource(R.drawable.ic_back), stringResource(R.string.back))
                            }
                        }
                        Faces()
                        Text(
                            stringResource(R.string.people_intro_title),
                            style = MaterialTheme.typography.headlineMedium.copy(
                                fontSize = TepalPeopleSizes.IntroTitle,
                                lineHeight = TepalPeopleSizes.IntroTitleLineHeight,
                            ),
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .padding(top = TepalSizes.Space10, start = TepalSizes.Space28, end = TepalSizes.Space28)
                                .semantics { heading() },
                        )
                        Text(
                            stringResource(R.string.people_intro_body),
                            style = MaterialTheme.typography.bodyLarge,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(
                                top = TepalSizes.Space8,
                                start = TepalSizes.Space28,
                                end = TepalSizes.Space28,
                            ),
                        )
                    }
                    Card(onTurnOn, onBack)
                }
            }
        }
    }
}

@Composable
private fun Card(onTurnOn: () -> Unit, onBack: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(TepalRadii.Card),
        color = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier
            .padding(TepalSizes.ScreenPadding)
            .widthIn(max = TepalSizes.ContentMaxWidth)
            .fillMaxWidth(),
    ) {
        Column(
            Modifier.padding(
                start = TepalSizes.Space20,
                end = TepalSizes.Space20,
                top = TepalSizes.Space12,
                bottom = TepalSizes.Space14,
            ),
        ) {
            Point(R.drawable.ic_people_phone, R.string.people_intro_stays, R.string.people_intro_stays_hint)
            RowLine()
            Point(R.drawable.ic_viewer_delete, R.string.people_intro_delete, R.string.people_intro_delete_hint)
            RowLine()
            Point(R.drawable.ic_viewer_image, R.string.people_intro_unchanged, R.string.people_intro_unchanged_hint)
            RowLine()
            Point(R.drawable.ic_people_download, R.string.people_intro_download, R.string.people_intro_download_hint)
            PillButton(
                stringResource(R.string.people_turn_on),
                onTurnOn,
                Modifier.fillMaxWidth().padding(top = TepalSizes.Space10),
            )
            TextButton(
                onClick = onBack,
                modifier = Modifier.fillMaxWidth().heightIn(min = TepalSizes.MinTouchTarget),
            ) {
                Text(
                    stringResource(R.string.people_not_now),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.secondary,
                )
            }
        }
    }
}

@Composable
private fun Point(@DrawableRes icon: Int, title: Int, hint: Int) {
    PeopleRow(stringResource(title), hint = stringResource(hint), start = { IconCircle(icon) })
}

/** Three round stand-ins for faces: there are none to show before the person agrees. */
@Composable
private fun Faces() {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        modifier = Modifier
            .padding(top = TepalPeopleSizes.IntroTop)
            .fillMaxWidth()
            .height(TepalPeopleSizes.IntroFaces),
    ) {
        val side = TepalPeopleSizes.IntroSideFace
        Face(side, TepalPeopleSizes.IntroSideIcon, Modifier.offset(x = TepalPeopleSizes.IntroOverlap))
        Face(TepalPeopleSizes.IntroFace, TepalPeopleSizes.IntroIcon, Modifier.zIndex(1f))
        Face(side, TepalPeopleSizes.IntroSideIcon, Modifier.offset(x = -TepalPeopleSizes.IntroOverlap))
    }
}

@Composable
private fun Face(size: Dp, icon: Dp, modifier: Modifier) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(size)
            .background(MaterialTheme.colorScheme.surfaceContainer, CircleShape)
            .border(TepalPeopleSizes.IntroRing, LocalTepalPalette.current.hero, CircleShape),
    ) {
        Icon(
            painterResource(R.drawable.ic_people_person),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.size(icon),
        )
    }
}
