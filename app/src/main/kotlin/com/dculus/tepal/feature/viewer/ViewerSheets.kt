package com.dculus.tepal.feature.viewer

import android.text.format.Formatter
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.dculus.tepal.R
import com.dculus.tepal.core.media.MediaItem
import com.dculus.tepal.core.ui.ConfirmSheet

@Composable
fun ViewerSheets(
    model: ViewerViewModel,
    state: ViewerState,
    onAddToAlbum: ((MediaItem) -> Unit)?,
    video: VideoActions? = null,
    photoTools: List<PhotoTool> = emptyList(),
) {
    val context = LocalContext.current
    when (val sheet = state.sheet) {
        is ViewerSheet.Details -> DetailsSheet(model, sheet.item, state.saving)
        is ViewerSheet.More -> {
            val item = sheet.item
            MoreSheet(
                item = item,
                onDismiss = model::dismissSheet,
                onAlbum = onAddToAlbum?.let { add ->
                    {
                        model.dismissSheet()
                        add(item)
                    }
                },
                onPrint = {
                    model.dismissSheet()
                    if (!context.printPhoto(item)) model.showMessage(ViewerMessage.Failed)
                },
                onUseAs = {
                    model.dismissSheet()
                    if (!context.tryStart(useAsIntent(item))) model.showMessage(ViewerMessage.NoApp)
                },
                onRename = model::showRename,
                tools = if (item.isVideo) emptyList() else photoTools,
                onTool = {
                    model.dismissSheet()
                    it.onOpen(item)
                },
                onMakeSmaller = video?.takeIf { item.isVideo }?.let { actions ->
                    {
                        model.dismissSheet()
                        actions.onMakeSmaller(item)
                    }
                },
            )
        }
        is ViewerSheet.ConfirmBin -> ConfirmSheet(
            title = stringResource(
                if (sheet.item.isVideo) R.string.viewer_bin_title_video else R.string.viewer_bin_title_photo,
            ),
            message = stringResource(
                R.string.viewer_bin_message,
                Formatter.formatShortFileSize(context, sheet.item.sizeBytes),
            ),
            confirm = stringResource(R.string.viewer_bin_confirm),
            cancel = stringResource(R.string.viewer_cancel),
            onConfirm = model::confirmBin,
            onDismiss = model::dismissSheet,
            overMedia = true,
        )
        is ViewerSheet.Rename -> RenameDialog(
            name = sheet.item.name,
            siblings = model.siblingNames(sheet.item),
            onRename = model::rename,
            onDismiss = model::dismissSheet,
        )
        null -> Unit
    }
}
