package com.dculus.tepal.feature.viewer

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.dculus.tepal.R

@Composable
fun RenameDialog(name: String, siblings: List<String>, onRename: (String) -> Unit, onDismiss: () -> Unit) {
    // Selected from the start, so typing replaces it.
    var field by rememberSaveable(name, stateSaver = TextFieldValue.Saver) {
        val base = FileNames.base(name)
        mutableStateOf(TextFieldValue(base, TextRange(0, base.length)))
    }
    val base = field.text
    val focus = remember { FocusRequester() }
    LaunchedEffect(focus) { focus.requestFocus() }
    val problem = FileNames.problem(name, base, siblings)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.viewer_rename)) },
        text = {
            OutlinedTextField(
                value = field,
                onValueChange = { field = it },
                label = { Text(stringResource(R.string.viewer_name_label)) },
                // Shown, but not editable: changing it would break how the file opens.
                suffix = { Text(FileNames.extension(name)) },
                isError = problem != null,
                supportingText = problem?.let { { Text(stringResource(it.text)) } },
                singleLine = true,
                modifier = Modifier.focusRequester(focus),
            )
        },
        confirmButton = {
            TextButton(enabled = problem == null, onClick = { onRename(FileNames.rename(name, base)) }) {
                Text(stringResource(R.string.viewer_rename))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.viewer_cancel)) }
        },
    )
}

private val NameProblem.text: Int
    get() = when (this) {
        NameProblem.Empty -> R.string.viewer_name_empty
        NameProblem.BadCharacter -> R.string.viewer_name_bad_character
        NameProblem.Hidden -> R.string.viewer_name_hidden
        NameProblem.TooLong -> R.string.viewer_name_too_long
        NameProblem.Taken -> R.string.viewer_name_taken
    }
