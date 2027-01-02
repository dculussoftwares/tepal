package com.dculus.tepal.feature.clearer

import android.net.Uri
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import kotlinx.serialization.Serializable

/** Makes the photo with this MediaStore id larger and sharper, as a copy. */
@Serializable
data class ClearerRoute(val id: Long)

/**
 * Fills the whole window, like the editor. After a copy is saved, [onSaved] gets its Uri and then [onClose] is called,
 * so only [onClose] should leave the screen.
 */
fun NavGraphBuilder.clearerScreen(onClose: () -> Unit, onSaved: (Uri) -> Unit) {
    composable<ClearerRoute> { ClearerScreen(hiltViewModel(), onClose = onClose, onSaved = onSaved) }
}
