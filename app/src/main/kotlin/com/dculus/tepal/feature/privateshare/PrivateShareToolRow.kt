package com.dculus.tepal.feature.privateshare

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.dculus.tepal.R
import com.dculus.tepal.core.ui.ToolRow

/** The line under "More tools". */
@Composable
fun PrivateShareToolRow(onOpen: () -> Unit) {
    ToolRow(
        R.drawable.ic_private_share,
        stringResource(R.string.private_share),
        stringResource(R.string.private_share_hint),
        onOpen,
    )
}
