package com.dculus.tepal.feature.editor

import android.net.Uri
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import kotlinx.serialization.Serializable

/** Edits the photo with this MediaStore id. */
@Serializable
data class EditorRoute(val id: Long)

/**
 * The editor fills the whole window and draws behind the system bars, so the app's bottom bar must be hidden while
 * it shows. After a copy is saved, [onSaved] gets its Uri and then [onClose] is called, so only [onClose] should
 * leave the screen.
 */
fun NavGraphBuilder.editorScreen(onClose: () -> Unit, onSaved: (Uri) -> Unit) {
    composable<EditorRoute> {
        EditorScreen(hiltViewModel(), onClose = onClose, onSaved = onSaved)
    }
}
