package com.dculus.tepal.feature.viewer

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import com.dculus.tepal.R

@Composable
fun RenameDialog(name: String, siblings: List<String>, onRename: (String) -> Unit, onDismiss: () -> Unit) {
    var base by rememberSaveable(name) { mutableStateOf(FileNames.base(name)) }
    val problem = FileNames.problem(name, base, siblings)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.viewer_rename)) },
        text = {
            OutlinedTextField(
                value = base,
                onValueChange = { base = it },
                label = { Text(stringResource(R.string.viewer_name_label)) },
                // Shown, but not editable: changing it would break how the file opens.
                suffix = { Text(FileNames.extension(name)) },
                isError = problem != null,
                supportingText = problem?.let { { Text(stringResource(it.text)) } },
                singleLine = true,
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
