package com.dculus.tepal.feature.albums

import android.Manifest
import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dculus.tepal.R
import com.dculus.tepal.core.media.AlbumKey
import com.dculus.tepal.core.ui.PillButton
import com.dculus.tepal.core.ui.PillButtonColors
import com.dculus.tepal.core.ui.SideBySide
import com.dculus.tepal.core.ui.TepalAlbumSizes
import com.dculus.tepal.core.ui.TepalSheet
import com.dculus.tepal.core.ui.TepalSizes
import com.dculus.tepal.core.ui.openAppSettings

/** The destination picker of design 18. */
@Composable
fun CopyMoveSheet(onClose: () -> Unit, viewModel: CopyMoveViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var creating by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(state.closed) { if (state.closed) onClose() }
    if (state.closed) return

    val location = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        viewModel.onLocationAnswer()
    }
    TepalSheet(onClose) {
        CopyMoveContent(
            state = state,
            onMode = viewModel::setMove,
            onSelect = viewModel::select,
            onNewAlbum = { creating = true },
            onConfirm = viewModel::confirm,
        )
    }
    if (state.obstacle == Obstacle.LocationWouldBeLost) {
        val context = LocalContext.current
        PlaceWarning(
            refused = state.locationRefused,
            needed = state.copyNeedsLocation,
            onAllow = { location.launch(Manifest.permission.ACCESS_MEDIA_LOCATION) },
            onSettings = context::openAppSettings,
            onCopy = viewModel::copyInstead,
            onDismiss = viewModel::dismissObstacle,
        )
    }
    if (creating) {
        NewAlbumSheet(
            onDismiss = { creating = false },
            onCreated = {
                creating = false
                viewModel.select(it)
            },
        )
    }
}

@Composable
internal fun PlaceWarning(
    refused: Boolean,
    /** Nothing can be copied or moved without it, so there is no other way to offer. */
    needed: Boolean,
    onAllow: () -> Unit,
    onSettings: () -> Unit,
    onCopy: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        title = { Text(stringResource(if (needed) R.string.place_needed_title else R.string.place_title)) },
        text = {
            val body = when {
                needed -> if (refused) R.string.place_needed_refused else R.string.place_needed_body
                else -> if (refused) R.string.place_refused else R.string.place_body
            }
            Text(stringResource(body))
        },
        confirmButton = {
            Column(horizontalAlignment = Alignment.End) {
                TextButton(if (refused) onSettings else onAllow) {
                    Text(stringResource(if (refused) R.string.place_settings else R.string.place_allow))
                }
                if (!needed) TextButton(onCopy) { Text(stringResource(R.string.place_copy)) }
                TextButton(onDismiss) { Text(stringResource(R.string.new_cancel)) }
            }
        },
    )
}

@Composable
internal fun CopyMoveContent(
    state: CopyMoveState,
    onMode: (Boolean) -> Unit,
    onSelect: (AlbumKey) -> Unit,
    onNewAlbum: () -> Unit,
    onConfirm: () -> Unit,
) {
    val large = isLargeText()
    val screen = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() }
    Column {
        // The list has a height of its own, so the buttons stay in reach with many albums. At large
        // text they join the list, and the sheet scrolls to whatever does not fit.
        LazyColumn(Modifier.heightIn(max = screen * TepalAlbumSizes.PickerListShare)) {
            item(key = "head") {
                Text(
                    stringResource(R.string.picker_title),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(bottom = TepalSizes.Space12).semantics { heading() },
                )
                ModeSwitch(state.isMove, onMode)
                Why(state)
                if (state.destinations.isEmpty()) {
                    Text(stringResource(R.string.picker_none), style = MaterialTheme.typography.bodyMedium)
                }
            }
            items(state.destinations, key = { it.album.key!!.let { k -> k.volume + "/" + k.relativePath } }) {
                DestinationRow(it, it.album.key == state.selected && it.blocked == null) { onSelect(it.album.key!!) }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
            if (large) item(key = "buttons") { Buttons(state, onNewAlbum, onConfirm) }
        }
        if (!large) Buttons(state, onNewAlbum, onConfirm)
    }
}

@Composable
private fun Buttons(state: CopyMoveState, onNewAlbum: () -> Unit, onConfirm: () -> Unit) {
    Column(Modifier.padding(top = TepalSizes.Space14)) {
        if (state.obstacle == Obstacle.Busy) {
            Text(
                stringResource(R.string.picker_busy),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier
                    .padding(bottom = TepalSizes.Space8)
                    .semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
        SideBySide {
            PillButton(
                stringResource(R.string.albums_new),
                onNewAlbum,
                icon = R.drawable.ic_add,
                colors = PillButtonColors.soft(),
            )
            PillButton(
                stringResource(if (state.isMove) R.string.picker_move_here else R.string.picker_copy_here),
                onConfirm,
                enabled = state.target != null,
            )
        }
    }
}

@Composable
private fun ModeSwitch(isMove: Boolean, onMode: (Boolean) -> Unit) {
    val label = stringResource(R.string.picker_mode)
    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.background) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(TepalSizes.SwitchPadding),
            modifier = Modifier
                .padding(TepalSizes.SwitchPadding)
                .selectableGroup()
                .semantics { contentDescription = label },
        ) {
            listOf(false to R.string.picker_copy, true to R.string.picker_move).forEach { (move, text) ->
                val selected = move == isMove
                val colors = MaterialTheme.colorScheme
                Surface(
                    shape = CircleShape,
                    color = if (selected) colors.primary else colors.background,
                    contentColor = if (selected) colors.onPrimary else colors.onSurfaceVariant,
                    modifier = Modifier
                        .weight(1f)
                        .selectable(selected, role = Role.RadioButton) { onMode(move) },
                ) {
                    Box(Modifier.heightIn(min = TepalSizes.SwitchHeight), Alignment.Center) {
                        Text(stringResource(text), style = MaterialTheme.typography.titleSmall)
                    }
                }
            }
        }
    }
}

@Composable
private fun Why(state: CopyMoveState) {
    val facts = state.facts
    val count = facts.count
    val size = Formatter.formatShortFileSize(LocalContext.current, facts.bytes)
    val why = when {
        state.isMove -> pluralStringResource(R.plurals.picker_move_why, count, count)
        facts.folderName != null ->
            pluralStringResource(R.plurals.picker_copy_why_in, count, count, size, facts.folderName)
        else -> pluralStringResource(R.plurals.picker_copy_why, count, count, size)
    }
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Column(
        Modifier.padding(
            start = TepalSizes.Space4,
            end = TepalSizes.Space4,
            top = TepalSizes.Space10,
            bottom = TepalSizes.Space8,
        ),
    ) {
        Text(why, style = MaterialTheme.typography.bodyMedium, color = muted)
        if (!state.isMove && !state.keepsLocation && !state.copyNeedsLocation) {
            Text(stringResource(R.string.picker_copy_place), style = MaterialTheme.typography.bodyMedium, color = muted)
        }
    }
}

@Composable
private fun DestinationRow(destination: Destination, selected: Boolean, onSelect: () -> Unit) {
    val album = destination.album
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val enabled = destination.blocked == null
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(TepalSizes.Space12),
        modifier = Modifier
            .fillMaxWidth()
            .selectable(selected, enabled = enabled, role = Role.RadioButton, onClick = onSelect)
            .heightIn(min = TepalAlbumSizes.ListRowHeight)
            .padding(vertical = TepalSizes.Space8),
    ) {
        Cover(
            album.cover,
            TepalAlbumSizes.ListCoverRadius,
            Modifier.size(TepalAlbumSizes.ListCover).alpha(if (enabled) 1f else DIMMED),
        )
        Column(Modifier.weight(1f)) {
            Text(
                album.title(),
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
                color = if (enabled) MaterialTheme.colorScheme.onSurface else muted,
            )
            val note = when (destination.blocked) {
                Blocked.NotAllowed -> stringResource(R.string.picker_not_allowed)
                Blocked.AlreadyThere -> stringResource(R.string.picker_already_there)
                null -> album.countText()
            }
            Text(note, style = MaterialTheme.typography.bodySmall, color = muted)
            album.placeText()?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.labelSmall,
                    color = muted,
                    maxLines = 1,
                    overflow = TextOverflow.MiddleEllipsis,
                )
            }
        }
        if (enabled) {
            val green = MaterialTheme.colorScheme.tertiary
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(TepalAlbumSizes.RadioSize)
                    .background(if (selected) green else MaterialTheme.colorScheme.surfaceContainer, CircleShape)
                    .border(TepalAlbumSizes.RadioBorder, green, CircleShape),
            ) {
                if (selected) {
                    Icon(painterResource(R.drawable.ic_check), null, tint = MaterialTheme.colorScheme.onTertiary)
                }
            }
        }
    }
}

private const val DIMMED = 0.4f
