package com.dculus.tepal.core.ui.selection

import com.dculus.tepal.core.media.MediaItem

/** One more thing a screen offers for its selected items, beside the usual actions. */
data class ExtraAction(val label: String, val onClick: (List<MediaItem>) -> Unit)
