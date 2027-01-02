package com.dculus.tepal.feature.privateshare

import android.content.ActivityNotFoundException
import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.withResumed
import com.dculus.tepal.R
import com.dculus.tepal.core.ui.LibraryFailedPage
import com.dculus.tepal.core.ui.LoadingPage
import com.dculus.tepal.core.ui.LocalTepalPalette
import com.dculus.tepal.core.ui.PillButton
import com.dculus.tepal.core.ui.PillButtonColors
import com.dculus.tepal.core.ui.SubPageHeader
import com.dculus.tepal.core.ui.SystemBarIcons
import com.dculus.tepal.core.ui.TepalColors
import com.dculus.tepal.core.ui.TepalRadii
import com.dculus.tepal.core.ui.TepalShareSizes
import com.dculus.tepal.core.ui.TepalSizes

@Composable
internal fun PrivateShareScreen(model: PrivateShareViewModel, onBack: () -> Unit) {
    val ui by model.ui.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current
    val stage = ui.stage
    // With nothing to tell the person the chooser opens by itself, once Tepal is in front.
    if (stage is Stage.Ready && stage.failed.isEmpty() && stage.smaller == 0 && stage.files.isNotEmpty()) {
        LaunchedEffect(stage) {
            lifecycle.lifecycle.withResumed {
                try {
                    context.startActivity(context.cleanShareIntent(stage.files))
                    model.opened(stage.files.size)
                } catch (_: ActivityNotFoundException) {
                    model.noApp()
                }
            }
        }
    }
    BackHandler(enabled = stage is Stage.Working, onBack = model::cancel)
    PrivateShareContent(
        ui = ui,
        onBack = onBack,
        onOptions = model::setOptions,
        onMarks = model::setMarks,
        preview = model::preview,
        onShare = model::share,
        onCancel = model::cancel,
        onShareRest = { files ->
            try {
                context.startActivity(context.cleanShareIntent(files))
                model.opened(files.size)
            } catch (_: ActivityNotFoundException) {
                model.noApp()
            }
        },
    )
}

@Composable
internal fun PrivateShareContent(
    ui: ShareUi,
    onBack: () -> Unit,
    onOptions: (ShareOptions) -> Unit,
    onMarks: (Long, Marks) -> Unit,
    preview: PreviewOf,
    onShare: () -> Unit,
    onCancel: () -> Unit,
    onShareRest: (List<java.io.File>) -> Unit,
) {
    val palette = LocalTepalPalette.current
    // Dark above in every theme; the sheet below follows the theme.
    SystemBarIcons(
        darkStatus = false,
        darkNavigation = MaterialTheme.colorScheme.surfaceContainer.luminance() > 0.5f,
    )
    BoxWithConstraints(Modifier.fillMaxSize().background(palette.media)) {
        val wide = maxWidth > maxHeight
        val most = maxHeight * TepalShareSizes.PANEL_SHARE
        val photos: @Composable (Modifier) -> Unit = { modifier ->
            Surface(color = palette.media, contentColor = palette.onMedia, modifier = modifier) {
                Column(
                    Modifier.windowInsetsPadding(
                        WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Start),
                    ),
                ) {
                    SubPageHeader(
                        title = if (ui.loading) {
                            stringResource(R.string.private_share)
                        } else {
                            pluralStringResource(R.plurals.private_share_title, ui.photos.size, ui.photos.size)
                        },
                        onBack = onBack,
                    )
                    Previews(ui, preview, onMarks, Modifier.weight(1f).fillMaxWidth())
                }
            }
        }
        val panel: @Composable (Modifier) -> Unit = { modifier ->
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                contentColor = MaterialTheme.colorScheme.onSurface,
                shape = RoundedCornerShape(topStart = TepalRadii.Card, topEnd = TepalRadii.Card),
                modifier = modifier,
            ) {
                Panel(ui, onOptions, onShare, onCancel, onShareRest)
            }
        }
        if (wide) {
            Row(Modifier.fillMaxSize()) {
                photos(Modifier.weight(1f).fillMaxHeight())
                panel(Modifier.width(TepalShareSizes.SidePanelWidth).fillMaxHeight())
            }
        } else {
            Column(Modifier.fillMaxSize()) {
                photos(Modifier.weight(1f).fillMaxWidth())
                panel(Modifier.fillMaxWidth().heightIn(max = most))
            }
        }
    }
}

@Composable
private fun Panel(
    ui: ShareUi,
    onOptions: (ShareOptions) -> Unit,
    onShare: () -> Unit,
    onCancel: () -> Unit,
    onShareRest: (List<java.io.File>) -> Unit,
) {
    if (ui.loading) {
        Box(Modifier.fillMaxWidth().heightIn(min = TepalShareSizes.MinPreview)) {
            if (ui.libraryFailed) LibraryFailedPage() else LoadingPage()
        }
        return
    }
    Column(
        Modifier
            .windowInsetsPadding(
                WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.End),
            )
            .padding(horizontal = TepalSizes.ScreenPadding)
            .padding(top = TepalSizes.Space16, bottom = TepalSizes.Space12),
    ) {
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
            Text(
                stringResource(R.string.private_share),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.semantics { heading() },
            )
            when (val stage = ui.stage) {
                Stage.Choosing -> Choices(ui, onOptions)
                is Stage.Working -> {
                    Words(stringResource(R.string.private_share_making, stage.done + 1, stage.total), live = true)
                    LinearProgressIndicator(
                        progress = { stage.done.toFloat() / stage.total },
                        modifier = Modifier.fillMaxWidth().padding(vertical = TepalSizes.Space8),
                    )
                }
                is Stage.Ready -> Report(stage)
                Stage.NoSpace -> Words(stringResource(R.string.private_share_no_space), live = true)
                Stage.NoApp -> Words(stringResource(R.string.private_share_no_app), live = true)
            }
        }
        if (ui.stage == Stage.Choosing && ui.options.blurFaces && ui.photos.isNotEmpty()) {
            Words(
                stringResource(
                    if (ui.finderFailed) R.string.private_share_no_finder else R.string.private_share_check,
                ),
                live = true,
            )
        }
        val button = Modifier.fillMaxWidth().padding(top = TepalSizes.Space8)
        when (val stage = ui.stage) {
            Stage.Choosing -> if (ui.photos.isNotEmpty()) {
                PillButton(
                    text = pluralStringResource(R.plurals.private_share_button, ui.photos.size, ui.photos.size),
                    onClick = onShare,
                    enabled = ui.canShare,
                    icon = R.drawable.ic_viewer_share,
                    modifier = button,
                )
            }
            is Stage.Working ->
                PillButton(stringResource(R.string.private_share_cancel), onCancel, button, colors = PillButtonColors.soft())
            is Stage.Ready -> {
                // Without anything to report the chooser opens by itself.
                val told = stage.failed.isNotEmpty() || stage.smaller > 0 || stage.files.isEmpty()
                if (told) {
                    if (stage.files.isNotEmpty()) {
                        PillButton(
                            pluralStringResource(R.plurals.private_share_button, stage.files.size, stage.files.size),
                            { onShareRest(stage.files) },
                            button,
                        )
                    }
                    PillButton(stringResource(R.string.private_share_cancel), onCancel, button, colors = PillButtonColors.soft())
                }
            }
            Stage.NoSpace, Stage.NoApp ->
                PillButton(stringResource(R.string.private_share_ok), onCancel, button)
        }
    }
}

@Composable
private fun Report(stage: Stage.Ready) {
    if (stage.failed.isNotEmpty()) {
        Text(
            stringResource(R.string.private_share_not_shared),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(top = TepalSizes.Space12).semantics { heading() },
        )
        stage.failed.forEach { failure ->
            val why = when (failure.why) {
                NotShared.Gone -> R.string.private_share_failed_gone
                NotShared.NoMemory -> R.string.private_share_failed_memory
                NotShared.NotClean -> R.string.private_share_failed_check
                NotShared.Faces -> R.string.private_share_failed_faces
                NotShared.Unreadable -> R.string.private_share_failed_open
            }
            Words(stringResource(why, failure.item.name))
        }
    }
    if (stage.smaller > 0) {
        Words(pluralStringResource(R.plurals.private_share_smaller, stage.smaller, stage.smaller))
    }
}

@Composable
private fun Choices(ui: ShareUi, onOptions: (ShareOptions) -> Unit) {
    val options = ui.options
    val cleaned = options.removePlace || options.removeCamera
    Words(
        stringResource(
            if (cleaned) R.string.private_share_promise else R.string.private_share_promise_kept,
        ),
    )
    if (ui.photos.isEmpty()) {
        Words(stringResource(R.string.private_share_nothing))
    } else {
        Choice(
            R.drawable.ic_viewer_location,
            stringResource(R.string.private_share_place),
            placeHint(ui.details, options.removePlace),
            options.removePlace,
        ) { onOptions(options.copy(removePlace = it)) }
        Line()
        Choice(
            R.drawable.ic_camera,
            stringResource(R.string.private_share_camera),
            cameraHint(ui.details, options.removeCamera),
            options.removeCamera,
        ) { onOptions(options.copy(removeCamera = it)) }
        Line()
        Choice(
            R.drawable.ic_share_names,
            stringResource(R.string.private_share_names),
            namesHint(ui.photos.size, options.renameFiles),
            options.renameFiles,
        ) { onOptions(options.copy(renameFiles = it)) }
        Line()
        Choice(
            R.drawable.ic_share_blur,
            stringResource(R.string.private_share_blur),
            blurHint(ui),
            options.blurFaces,
        ) { onOptions(options.copy(blurFaces = it)) }
        if (options.blurFaces && ui.notLooked > 0) {
            Words(pluralStringResource(R.plurals.private_share_not_looked, ui.notLooked, ui.notLooked))
        }
        if (cleaned || options.blurFaces || !ui.details.seesPlace) Words(stringResource(R.string.private_share_still))
    }
    if (ui.videos > 0) Words(stringResource(R.string.private_share_no_video))
    if (ui.unusable > 0) Words(stringResource(R.string.private_share_no_kind))
    if (ui.gone > 0) Words(pluralStringResource(R.plurals.private_share_gone, ui.gone, ui.gone))
}

@Composable
private fun placeHint(details: Details, remove: Boolean): String = when {
    !details.seesPlace -> stringResource(R.string.private_share_place_hidden)
    !details.known -> stringResource(
        if (remove) R.string.private_share_place_unknown else R.string.private_share_place_kept,
    )
    !details.hasPoint -> stringResource(
        if (remove) R.string.private_share_place_none else R.string.private_share_place_none_kept,
    )
    !remove -> stringResource(R.string.private_share_place_kept)
    details.towns.size == 1 -> stringResource(R.string.private_share_place_one, details.towns.single())
    details.towns.size > 1 ->
        pluralStringResource(R.plurals.private_share_place_many, details.towns.size, details.towns.size)
    else -> stringResource(R.string.private_share_place_map)
}

@Composable
private fun cameraHint(details: Details, remove: Boolean): String = when {
    !remove -> stringResource(R.string.private_share_camera_kept)
    details.models.size == 1 -> stringResource(R.string.private_share_camera_model, details.models.single())
    else -> stringResource(R.string.private_share_camera_what)
}

@Composable
private fun namesHint(count: Int, rename: Boolean): String = when {
    !rename -> stringResource(R.string.private_share_names_kept)
    count == 1 -> stringResource(R.string.private_share_names_one)
    count == 2 -> stringResource(R.string.private_share_names_two)
    count == 3 -> stringResource(R.string.private_share_names_three)
    else -> stringResource(R.string.private_share_names_many, count)
}

@Composable
private fun blurHint(ui: ShareUi): String = when {
    !ui.options.blurFaces || ui.finderFailed -> stringResource(R.string.private_share_blur_off)
    ui.looked < ui.photos.size ->
        stringResource(R.string.private_share_looking, ui.looked + 1, ui.photos.size)
    else -> pluralStringResource(R.plurals.private_share_found, ui.found, ui.found)
}

@Composable
private fun Words(text: String, live: Boolean = false) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier
            .padding(top = TepalSizes.Space8)
            .then(if (live) Modifier.semantics { liveRegion = LiveRegionMode.Polite } else Modifier),
    )
}

@Composable
private fun Line() = HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

@Composable
private fun Choice(
    @DrawableRes icon: Int,
    title: String,
    hint: String,
    checked: Boolean,
    onToggle: (Boolean) -> Unit,
) {
    val switchOff = LocalTepalPalette.current.switchOff
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(TepalSizes.Space12),
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(checked, role = Role.Switch, onValueChange = onToggle)
            .heightIn(min = TepalShareSizes.RowHeight)
            .padding(vertical = TepalSizes.Space8),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(TepalShareSizes.RowCircle)
                .background(MaterialTheme.colorScheme.secondaryContainer, CircleShape),
        ) {
            Icon(
                painterResource(icon),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.size(TepalShareSizes.RowIcon),
            )
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        // The row is the control, so the switch takes no clicks or focus of its own.
        Switch(
            checked = checked,
            onCheckedChange = null,
            colors = SwitchDefaults.colors(
                checkedThumbColor = TepalColors.Surface,
                checkedTrackColor = TepalColors.HeroGreen,
                checkedBorderColor = TepalColors.HeroGreen,
                uncheckedThumbColor = TepalColors.Surface,
                uncheckedTrackColor = switchOff,
                uncheckedBorderColor = switchOff,
            ),
        )
    }
}
