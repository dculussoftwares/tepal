package com.dculus.tepal.feature.search

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import com.dculus.tepal.R
import com.dculus.tepal.core.faces.Person
import com.dculus.tepal.core.ui.FaceImage
import com.dculus.tepal.core.ui.PillButton
import com.dculus.tepal.core.ui.TepalRadii
import com.dculus.tepal.core.ui.TepalSizes

/** Says what face groups are for, while they are off. */
@Composable
internal fun OfferCard(onSee: () -> Unit, onClose: () -> Unit) {
    CardSurface(RoundedCornerShape(TepalRadii.Card)) {
        Column(
            verticalArrangement = Arrangement.spacedBy(TepalSizes.Space12),
            modifier = Modifier.padding(start = TepalSizes.Space20, bottom = TepalSizes.Space20),
        ) {
            // The close button brings its own space around the cross, so the top and end have none here.
            Row {
                Column(Modifier.weight(1f).padding(top = TepalSizes.Space20)) { PeopleCircle() }
                CloseButton(onClose)
            }
            Column(
                verticalArrangement = Arrangement.spacedBy(TepalSizes.Space4),
                modifier = Modifier.padding(end = TepalSizes.Space20),
            ) {
                Text(
                    stringResource(R.string.search_faces_title),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.semantics { heading() },
                )
                Text(
                    stringResource(R.string.search_faces_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            PillButton(
                stringResource(R.string.search_faces_see),
                onSee,
                Modifier.fillMaxWidth().padding(end = TepalSizes.Space20),
            )
        }
    }
}

/** A smaller reminder, while there are people and none has a name. */
@Composable
internal fun NameRow(onOpen: () -> Unit, onClose: () -> Unit) {
    CardSurface(RoundedCornerShape(TepalRadii.LargeTile)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(TepalSizes.Space12),
                modifier = Modifier
                    .weight(1f)
                    .clickable(role = Role.Button, onClick = onOpen)
                    .heightIn(min = TepalSizes.MinTouchTarget)
                    .padding(TepalSizes.Space8),
            ) {
                PeopleCircle()
                Text(stringResource(R.string.search_faces_name), style = MaterialTheme.typography.titleSmall)
            }
            CloseButton(onClose)
        }
    }
}

@Composable
private fun CardSurface(shape: RoundedCornerShape, content: @Composable () -> Unit) {
    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.fillMaxWidth(),
        content = content,
    )
}

@Composable
private fun PeopleCircle() {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(TepalSizes.MinTouchTarget)
            .background(MaterialTheme.colorScheme.secondaryContainer, CircleShape),
    ) {
        Icon(
            painterResource(R.drawable.ic_people),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSecondaryContainer,
        )
    }
}

@Composable
private fun CloseButton(onClose: () -> Unit) {
    IconButton(onClose, Modifier.size(TepalSizes.MinTouchTarget)) {
        Icon(painterResource(R.drawable.ic_select_close), stringResource(R.string.search_faces_close))
    }
}

/** The named people, to search for by a tap. */
@Composable
internal fun Faces(people: List<Person>, onQuery: (String) -> Unit) {
    if (people.isEmpty()) return
    val focus = LocalFocusManager.current
    Text(
        stringResource(R.string.search_people),
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.padding(top = TepalSizes.Space8).semantics { heading() },
    )
    LazyRow(horizontalArrangement = Arrangement.spacedBy(TepalSizes.Space8)) {
        items(people, key = { it.id }) { person ->
            val name = person.name.orEmpty()
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(TepalSizes.Space4),
                modifier = Modifier
                    .widthIn(min = TepalSizes.SuggestedFace, max = TepalSizes.SuggestedFaceName)
                    .clip(RoundedCornerShape(TepalRadii.SmallTile))
                    .clickable(role = Role.Button) {
                        focus.clearFocus()
                        onQuery(name)
                    },
            ) {
                FaceImage(person.face, Modifier.size(TepalSizes.SuggestedFace))
                Text(
                    name,
                    style = MaterialTheme.typography.labelLarge,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
