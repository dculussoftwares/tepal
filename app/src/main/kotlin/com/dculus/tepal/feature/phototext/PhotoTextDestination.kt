package com.dculus.tepal.feature.phototext

import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import kotlinx.serialization.Serializable

/** Reads the text of the photo with this MediaStore id. */
@Serializable
data class PhotoTextRoute(val id: Long)

/** Fills the whole window and draws behind the system bars. [onCopied] is told that something was copied, not what. */
fun NavGraphBuilder.photoTextScreen(onBack: () -> Unit, onCopied: () -> Unit) {
    composable<PhotoTextRoute> { PhotoTextScreen(hiltViewModel(), onBack, onCopied) }
}
