package com.dculus.tepal.core.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import com.dculus.tepal.core.faces.FaceCrop

/** A round picture of one face, cut from its photo. The caller gives the size and says who it is. */
@Composable
fun FaceImage(face: FaceCrop, modifier: Modifier = Modifier) {
    // The engine work replaces this plain circle with the picture.
    Box(modifier.clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHigh))
}
