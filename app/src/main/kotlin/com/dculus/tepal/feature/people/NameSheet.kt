package com.dculus.tepal.feature.people

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import com.dculus.tepal.R
import com.dculus.tepal.core.faces.Person
import com.dculus.tepal.core.ui.FaceImage
import com.dculus.tepal.core.ui.PillButton
import com.dculus.tepal.core.ui.PillButtonColors
import com.dculus.tepal.core.ui.SideBySide
import com.dculus.tepal.core.ui.TepalAlbumSizes
import com.dculus.tepal.core.ui.TepalPeopleSizes
import com.dculus.tepal.core.ui.TepalSheet
import com.dculus.tepal.core.ui.TepalSizes
import com.dculus.tepal.core.ui.TepalViewerSizes

private const val MAX_NAME = 60

/**
 * Gives a person a name, or changes it. A name someone else already has offers to join the two instead of making a
 * second person of that name. A blank name takes the name away.
 */
@Composable
internal fun NameSheet(
    person: Person,
    everyone: List<Person>,
    soFar: Boolean,
    onSave: (String) -> Unit,
    onJoin: (Person) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by rememberSaveable(person.id) { mutableStateOf(person.name.orEmpty()) }
    var asking by rememberSaveable(person.id) { mutableStateOf(false) }
    val other = if (asking) namesake(everyone, person.id, name) else null
    TepalSheet(onDismiss) {
        if (other != null) {
            Namesake(other, onChange = { asking = false }) {
                onJoin(other)
                onDismiss()
            }
        } else {
            val usable = name.trim() != person.name.orEmpty()
            Form(person, soFar, name, { name = it.take(MAX_NAME) }, usable, onDismiss) {
                if (namesake(everyone, person.id, name) != null) {
                    asking = true
                } else {
                    onSave(name.trim())
                    onDismiss()
                }
            }
        }
    }
}

@Composable
private fun SheetTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.titleLarge.copy(
            fontSize = TepalViewerSizes.SheetTitleText,
            lineHeight = TepalViewerSizes.SheetTitleLineHeight,
        ),
        modifier = modifier.semantics { heading() },
    )
}

@Composable
private fun Form(
    person: Person,
    soFar: Boolean,
    name: String,
    onName: (String) -> Unit,
    usable: Boolean,
    onCancel: () -> Unit,
    onSave: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(TepalSizes.Space14),
    ) {
        val face = stringResource(R.string.people_face_to_name)
        FaceImage(person.face, Modifier.size(TepalPeopleSizes.SheetFace).semantics { contentDescription = face })
        Column {
            SheetTitle(stringResource(R.string.people_who))
            val count = person.items.size
            Text(
                pluralStringResource(
                    if (soFar) R.plurals.people_who_in_so_far else R.plurals.people_who_in,
                    count,
                    count,
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    val label = stringResource(R.string.people_name)
    Text(
        label,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = TepalViewerSizes.SheetButtonGap, bottom = TepalViewerSizes.StripGap),
    )
    val focus = remember { FocusRequester() }
    TextField(
        value = name,
        onValueChange = onName,
        singleLine = true,
        shape = CircleShape,
        textStyle = MaterialTheme.typography.titleMedium,
        colors = TextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.background,
            unfocusedContainerColor = MaterialTheme.colorScheme.background,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
        ),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { if (usable) onSave() }),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = TepalAlbumSizes.FieldHeight)
            .focusRequester(focus)
            .semantics { contentDescription = label },
    )
    LaunchedEffect(Unit) { focus.requestFocus() }
    Text(
        stringResource(R.string.people_name_private),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(
            start = TepalSizes.Space4,
            top = TepalSizes.Space8,
            bottom = TepalViewerSizes.SheetButtonGap,
        ),
    )
    SideBySide {
        PillButton(stringResource(R.string.people_cancel), onCancel, colors = quiet())
        PillButton(stringResource(R.string.people_save), onSave, icon = R.drawable.ic_check, enabled = usable)
    }
}

@Composable
private fun Namesake(other: Person, onChange: () -> Unit, onJoin: () -> Unit) {
    val name = other.name.orEmpty()
    SheetTitle(stringResource(R.string.people_namesake_title, name))
    Text(
        stringResource(R.string.people_namesake_body, name),
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = TepalViewerSizes.StripGap, bottom = TepalViewerSizes.SheetButtonGap),
    )
    SideBySide {
        PillButton(stringResource(R.string.people_namesake_change), onChange, colors = quiet())
        PillButton(stringResource(R.string.people_namesake_join), onJoin)
    }
}

/** The second button of a sheet, on the page's background colour as in the design. */
@Composable
private fun quiet() =
    PillButtonColors.of(MaterialTheme.colorScheme.onBackground, container = MaterialTheme.colorScheme.background)
