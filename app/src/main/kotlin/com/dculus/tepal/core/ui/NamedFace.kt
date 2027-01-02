package com.dculus.tepal.core.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import com.dculus.tepal.core.faces.FaceCrop

/**
 * A round face with the person's name under it, to tap. The name may make it wider than the face, up to [maxWidth].
 * With [minLines] 2, a row of these keeps its height when a long name scrolls into view.
 */
@Composable
fun NamedFace(
    face: FaceCrop,
    name: String,
    size: Dp,
    maxWidth: Dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.labelLarge,
    minLines: Int = 1,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(TepalSizes.Space4),
        modifier = modifier
            .widthIn(min = size, max = maxWidth)
            .clip(RoundedCornerShape(TepalRadii.SmallTile))
            .clickable(role = Role.Button, onClick = onClick),
    ) {
        FaceImage(face, Modifier.size(size))
        Text(
            name,
            style = style,
            textAlign = TextAlign.Center,
            minLines = minLines,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
