package com.dculus.tepal.core.ui.selection

import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import com.dculus.tepal.R
import com.dculus.tepal.core.media.MediaItem
import com.dculus.tepal.core.ui.TepalSelectionSizes
import com.dculus.tepal.core.ui.TepalSizes

/** The header button that starts selecting. */
@Composable
fun SelectButton(onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.size(TepalSizes.MinTouchTarget)) {
        Icon(
            painterResource(R.drawable.ic_select),
            contentDescription = stringResource(R.string.select_photos),
            modifier = Modifier.size(TepalSelectionSizes.HeaderIcon),
        )
    }
}

/** What is selected of [items], the ones on this screen. */
@Composable
fun SelectionTopBar(items: List<MediaItem>, selection: SelectionState) {
    val bytes by remember(items, selection) {
        derivedStateOf {
            val ids = selection.ids
            if (ids.isEmpty()) 0L else items.sumOf { if (it.id in ids) it.sizeBytes else 0L }
        }
    }
    SelectionTopBar(
        count = selection.count,
        totalBytes = bytes,
        onClose = selection::stop,
        onSelectAll = { selection.add(items.map { it.id }) },
        onClear = selection::clear,
    )
}
