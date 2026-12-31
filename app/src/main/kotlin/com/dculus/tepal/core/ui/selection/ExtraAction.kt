package com.dculus.tepal.core.ui.selection

import androidx.annotation.DrawableRes
import androidx.compose.runtime.Immutable
import com.dculus.tepal.R
import com.dculus.tepal.core.media.MediaItem

/** One more action on the selected items that only one page has, such as taking photos out of a person. */
@Immutable
data class ExtraAction(
    val label: String,
    val onClick: (List<MediaItem>) -> Unit,
    @DrawableRes val icon: Int = R.drawable.ic_select_not,
)
