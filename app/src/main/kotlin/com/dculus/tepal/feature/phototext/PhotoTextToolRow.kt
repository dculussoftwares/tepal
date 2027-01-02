package com.dculus.tepal.feature.phototext

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.dculus.tepal.R
import com.dculus.tepal.core.ui.ToolRow

/** Text in photos on the Tools tab. */
@Composable
fun PhotoTextToolRow(onOpen: () -> Unit) = ToolRow(
    icon = R.drawable.ic_photo_text,
    title = stringResource(R.string.phototext_tool),
    hint = stringResource(R.string.phototext_tool_hint),
    onOpen = onOpen,
)
