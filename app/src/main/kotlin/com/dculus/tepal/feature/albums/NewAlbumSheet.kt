package com.dculus.tepal.feature.albums

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dculus.tepal.R
import com.dculus.tepal.core.media.AlbumKey
import com.dculus.tepal.core.media.changes.AlbumNameProblem
import com.dculus.tepal.core.media.changes.AlbumNames
import com.dculus.tepal.core.ui.PillButton
import com.dculus.tepal.core.ui.PillButtonColors
import com.dculus.tepal.core.ui.SideBySide
import com.dculus.tepal.core.ui.TepalAlbumSizes
import com.dculus.tepal.core.ui.TepalSheet
import com.dculus.tepal.core.ui.TepalSizes

@Composable
fun NewAlbumSheet(
    onDismiss: () -> Unit,
    onCreated: (AlbumKey) -> Unit,
    viewModel: NewAlbumViewModel = hiltViewModel(),
) {
    val albums by viewModel.albums.collectAsStateWithLifecycle()
    var name by rememberSaveable { mutableStateOf("") }
    val favourites = stringResource(R.string.albums_favourites)
    val problem = albums?.let { newAlbumProblem(name, it, favourites) }
    val usable = albums != null && problem == null
    TepalSheet(onDismiss) {
        NewAlbumForm(name, { name = it }, problem, usable, onDismiss) {
            viewModel.create(name, favourites, onCreated)
        }
    }
}

@Composable
internal fun NewAlbumForm(
    name: String,
    onName: (String) -> Unit,
    problem: NameProblem?,
    usable: Boolean,
    onCancel: () -> Unit,
    onCreate: () -> Unit,
) {
    val focus = remember { FocusRequester() }
    Text(
        stringResource(R.string.albums_new),
        style = MaterialTheme.typography.titleLarge,
        modifier = Modifier.padding(bottom = TepalSizes.Space14).semantics { heading() },
    )
    val label = stringResource(R.string.new_name)
    Text(
        label,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(bottom = TepalSizes.Space8),
    )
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
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.Sentences,
            imeAction = ImeAction.Done,
        ),
        keyboardActions = KeyboardActions(onDone = { if (usable) onCreate() }),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = TepalAlbumSizes.FieldHeight)
            .focusRequester(focus)
            .semantics { contentDescription = label },
    )
    LaunchedEffect(Unit) { focus.requestFocus() }
    // An untouched field is not a mistake yet.
    val shown = problem.takeUnless { it == NameProblem.Invalid(AlbumNameProblem.Empty) }
    Text(
        shown?.let { stringResource(it.message()) }
            ?: stringResource(R.string.new_saved_in, AlbumNames.relativePath(name.trim()).trimEnd('/')),
        style = MaterialTheme.typography.bodyMedium,
        color = if (shown != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier
            .padding(start = TepalSizes.Space4, top = TepalSizes.Space8, bottom = TepalSizes.Space14)
            .semantics { liveRegion = LiveRegionMode.Polite },
    )
    SideBySide {
        PillButton(stringResource(R.string.new_cancel), onCancel, colors = PillButtonColors.soft())
        PillButton(stringResource(R.string.new_create), onCreate, icon = R.drawable.ic_check, enabled = usable)
    }
}

private fun NameProblem.message(): Int = when (this) {
    NameProblem.Taken -> R.string.new_taken
    is NameProblem.Invalid -> when (problem) {
        AlbumNameProblem.Empty, AlbumNameProblem.DotsOrSpacesAtTheEnds -> R.string.new_dots
        AlbumNameProblem.TooLong -> R.string.new_too_long
        AlbumNameProblem.BadCharacter -> R.string.new_bad_character
    }
}
