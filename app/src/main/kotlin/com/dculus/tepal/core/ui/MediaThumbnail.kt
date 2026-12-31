package com.dculus.tepal.core.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import coil3.compose.AsyncImage
import com.dculus.tepal.R
import com.dculus.tepal.core.media.MediaItem

/**
 * A cropped thumbnail at the size it is drawn: a quiet tile while loading, and a broken-file mark if
 * Android cannot make one. The caller clips it and describes it.
 */
@Composable
fun MediaThumbnail(item: MediaItem, modifier: Modifier = Modifier) {
    val model = remember(item.uri, item.modifiedAtSeconds) { Thumbnail(item.uri, item.modifiedAtSeconds) }
    var broken by remember(model) { mutableStateOf(false) }
    Box(modifier.background(MaterialTheme.colorScheme.outlineVariant), Alignment.Center) {
        AsyncImage(
            model = model,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            onError = { broken = true },
            onSuccess = { broken = false },
            modifier = Modifier.fillMaxSize(),
        )
        if (broken) {
            Icon(
                painter = painterResource(R.drawable.ic_broken),
                contentDescription = stringResource(R.string.thumbnail_broken),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(TepalSizes.Icon),
            )
        }
    }
}
