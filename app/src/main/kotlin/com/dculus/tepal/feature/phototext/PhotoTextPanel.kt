package com.dculus.tepal.feature.phototext

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.text.format.Formatter
import android.widget.Toast
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.core.net.toUri
import com.dculus.tepal.R
import com.dculus.tepal.core.models.PackState
import com.dculus.tepal.core.models.PackState.Failed.Reason
import com.dculus.tepal.core.models.PackState.Getting.Wait
import com.dculus.tepal.core.text.TEXT_MODELS_BYTES
import com.dculus.tepal.core.ui.PillButton
import com.dculus.tepal.core.ui.PillButtonColors
import com.dculus.tepal.core.ui.SideBySide
import com.dculus.tepal.core.ui.TepalPhotoTextSizes
import com.dculus.tepal.core.ui.TepalRadii
import com.dculus.tepal.core.ui.TepalSelectionSizes
import com.dculus.tepal.core.ui.TepalSizes
import com.dculus.tepal.core.ui.TepalToolSizes

/** What is below the photo, or beside it on a phone held [sideways]: the question, the progress or the text. */
@Composable
internal fun PhotoTextPanel(ui: PhotoTextUi, actions: PhotoTextActions, modifier: Modifier, sideways: Boolean) {
    val step = ui.step
    val shape = if (sideways) {
        RoundedCornerShape(topStart = TepalRadii.Card, bottomStart = TepalRadii.Card)
    } else {
        RoundedCornerShape(topStart = TepalRadii.Card, topEnd = TepalRadii.Card)
    }
    Surface(
        modifier,
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Column(
            Modifier
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom))
                .padding(TepalPhotoTextSizes.PanelPadding),
        ) {
            when (step) {
                PhotoTextStep.Loading, PhotoTextStep.Reading -> Message(stringResource(R.string.phototext_reading)) { Bar(null) }
                PhotoTextStep.Ask -> Ask(actions)
                is PhotoTextStep.Getting -> Getting(step.pack, actions)
                is PhotoTextStep.GetFailed -> GetFailed(step.reason, actions)
                PhotoTextStep.NoText ->
                    Message(stringResource(R.string.phototext_none_title), stringResource(R.string.phototext_none_body))
                is PhotoTextStep.Problem -> Problem(step.kind, actions)
                is PhotoTextStep.Found ->
                    if (ui.chosen == null) Found(step.text, actions) else Choosing(step.text, ui.chosen, actions)
            }
        }
    }
}

@Composable
private fun Title(text: String, modifier: Modifier = Modifier) = Text(
    text,
    style = MaterialTheme.typography.titleMedium.copy(
        fontSize = TepalPhotoTextSizes.Title,
        lineHeight = TepalPhotoTextSizes.TitleLineHeight,
    ),
    modifier = modifier.semantics { heading() },
)

@Composable
private fun Muted(text: String, modifier: Modifier = Modifier) = Text(
    text,
    style = MaterialTheme.typography.bodySmall,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
    modifier = modifier,
)

/** The part that scrolls, above buttons that stay in view. */
@Composable
private fun ColumnScope.Scrolling(content: @Composable ColumnScope.() -> Unit) =
    Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), content = content)

/** TalkBack reads it out when it takes the place of something else. */
@Composable
private fun ColumnScope.Message(title: String, body: String? = null, below: @Composable () -> Unit = {}) {
    Scrolling {
        Column(Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }) {
            Title(title)
            if (body != null) {
                Text(
                    body,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = TepalSizes.Space4),
                )
            }
        }
    }
    Column(Modifier.padding(top = TepalSizes.Space14)) { below() }
}

/** A null [fraction] only says that something is happening. */
@Composable
private fun Bar(fraction: Float?) {
    val modifier = Modifier.fillMaxWidth().height(TepalPhotoTextSizes.ProgressHeight).clip(CircleShape)
    val colour = MaterialTheme.colorScheme.secondary
    val track = MaterialTheme.colorScheme.outlineVariant
    val name = stringResource(R.string.loading)
    if (fraction == null) {
        LinearProgressIndicator(modifier.semantics { contentDescription = name }, colour, track)
    } else {
        LinearProgressIndicator({ fraction }, modifier.semantics { contentDescription = name }, colour, track, drawStopIndicator = {})
    }
}

@Composable
private fun ColumnScope.Ask(actions: PhotoTextActions) {
    Scrolling {
        Title(stringResource(R.string.phototext_ask_title))
        Muted(stringResource(R.string.phototext_ask_body), Modifier.padding(top = TepalSizes.Space4))
        Point(
            R.drawable.ic_people_phone,
            stringResource(R.string.phototext_ask_stays),
            stringResource(R.string.phototext_ask_stays_hint),
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Point(
            R.drawable.ic_people_download,
            stringResource(R.string.phototext_ask_size, size(TEXT_MODELS_BYTES)),
            stringResource(R.string.phototext_ask_size_hint),
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Point(
            R.drawable.ic_photo_text,
            stringResource(R.string.phototext_ask_languages),
            stringResource(R.string.phototext_languages),
        )
    }
    SideBySide(Modifier.fillMaxWidth().padding(top = TepalSizes.Space14)) {
        PillButton(stringResource(R.string.phototext_not_now), actions.onBack, colors = quiet())
        PillButton(stringResource(R.string.phototext_download), actions.onDownload)
    }
}

@Composable
private fun Point(@DrawableRes icon: Int, title: String, hint: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(TepalSizes.Space12),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = TepalToolSizes.RowHeight)
            .padding(vertical = TepalSizes.Space8)
            .semantics(mergeDescendants = true) {},
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(TepalToolSizes.RowCircle)
                .background(MaterialTheme.colorScheme.secondaryContainer, CircleShape),
        ) {
            Icon(
                painterResource(icon),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.size(TepalToolSizes.RowIcon),
            )
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.labelLarge)
            Muted(hint)
        }
    }
}

@Composable
private fun ColumnScope.Getting(pack: PackState.Getting, actions: PhotoTextActions) {
    val (title, body) = when (pack.wait) {
        Wait.Wifi -> R.string.phototext_wait_wifi to stringResource(R.string.phototext_wait_wifi_body)
        Wait.Confirmation -> R.string.phototext_wait_confirm to stringResource(R.string.phototext_wait_confirm_body)
        Wait.None -> R.string.phototext_getting to null
    }
    Message(stringResource(title), body) {
        if (pack.wait == Wait.Confirmation) {
            PillButton(stringResource(R.string.phototext_confirm), actions.onConfirm, Modifier.fillMaxWidth())
        } else {
            val known = pack.totalBytes > 0
            Bar(if (known) (pack.downloadedBytes.toFloat() / pack.totalBytes).coerceIn(0f, 1f) else null)
            if (known) {
                Muted(
                    stringResource(R.string.phototext_getting_of, size(pack.downloadedBytes), size(pack.totalBytes)),
                    Modifier.padding(top = TepalSizes.Space8),
                )
            }
        }
    }
}

@Composable
private fun ColumnScope.GetFailed(reason: Reason, actions: PhotoTextActions) {
    val (title, body) = when (reason) {
        Reason.NoSpace -> R.string.phototext_failed_space_title to R.string.phototext_failed_space_body
        Reason.NoNetwork -> R.string.phototext_failed_network_title to R.string.phototext_failed_network_body
        Reason.NotFromPlay -> R.string.phototext_failed_play_title to R.string.phototext_failed_play_body
        Reason.Other -> R.string.phototext_failed_other_title to R.string.phototext_failed_other_body
    }
    Message(stringResource(title), stringResource(body)) {
        // Trying again cannot change where this copy came from.
        if (reason != Reason.NotFromPlay) TryAgain(actions)
    }
}

@Composable
private fun ColumnScope.Problem(kind: PhotoTextProblem, actions: PhotoTextActions) {
    val (title, body) = when (kind) {
        PhotoTextProblem.Gone -> R.string.phototext_gone_title to R.string.phototext_gone_body
        PhotoTextProblem.Video -> R.string.phototext_video_title to R.string.phototext_video_body
        PhotoTextProblem.Unreadable -> R.string.phototext_unreadable_title to R.string.phototext_unreadable_body
        PhotoTextProblem.NoMemory -> R.string.phototext_memory_title to R.string.phototext_memory_body
        PhotoTextProblem.LibraryFailed -> R.string.photos_failed_title to R.string.photos_failed_body
    }
    Message(stringResource(title), stringResource(body)) {
        if (kind == PhotoTextProblem.NoMemory || kind == PhotoTextProblem.LibraryFailed) TryAgain(actions)
    }
}

@Composable
private fun TryAgain(actions: PhotoTextActions) =
    PillButton(stringResource(R.string.phototext_try_again), actions.onRetry, Modifier.fillMaxWidth())

@Composable
private fun ColumnScope.Found(text: FoundText, actions: PhotoTextActions) {
    Scrolling {
        Title(stringResource(R.string.phototext_found), Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        for (find in text.finds) {
            FindRow(find) { actions.onCopy(find.text) }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }
        if (text.finds.isNotEmpty()) {
            Text(
                stringResource(R.string.phototext_whole),
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.padding(top = TepalSizes.Space14).semantics { heading() },
            )
        }
        SelectionContainer(Modifier.padding(top = TepalSizes.Space4)) {
            Text(text.whole, style = MaterialTheme.typography.bodyLarge)
        }
        Muted(stringResource(R.string.phototext_check), Modifier.padding(top = TepalSizes.Space12))
    }
    SideBySide(Modifier.fillMaxWidth().padding(top = TepalSizes.Space14)) {
        PillButton(
            stringResource(R.string.phototext_select),
            { actions.onChoose(null) },
            icon = R.drawable.ic_photo_text,
            colors = quiet(),
        )
        PillButton(stringResource(R.string.phototext_copy_all), { actions.onCopy(text.whole) }, icon = R.drawable.ic_copy)
    }
}

private val FindKind.label: Int
    @StringRes get() = when (this) {
        FindKind.Total -> R.string.phototext_total
        FindKind.Amount -> R.string.phototext_amount
        FindKind.Phone -> R.string.phototext_phone
        FindKind.Date -> R.string.phototext_date
        FindKind.Email -> R.string.phototext_email
        FindKind.Web -> R.string.phototext_web
    }

@Composable
private fun FindRow(find: Find, onCopy: () -> Unit) {
    val context = LocalContext.current
    val open = find.opening()
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(TepalSizes.Space8),
            modifier = Modifier
                .weight(1f)
                .then(
                    if (open == null) {
                        Modifier.semantics(mergeDescendants = true) {}
                    } else {
                        Modifier.clickable(role = Role.Button, onClickLabel = stringResource(open.first)) { context.open(open.second) }
                    },
                )
                .heightIn(min = TepalSizes.MinTouchTarget),
        ) {
            Text(
                find.text,
                style = MaterialTheme.typography.labelLarge,
                color = if (open == null) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.secondary,
                modifier = Modifier.weight(1f),
            )
            Text(
                stringResource(find.kind.label),
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = TepalPhotoTextSizes.Label),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        IconButton(onClick = onCopy, modifier = Modifier.size(TepalSizes.MinTouchTarget)) {
            Icon(painterResource(R.drawable.ic_copy), stringResource(R.string.phototext_copy_this, find.text))
        }
    }
}

/** What a tap opens, for finds that another app can do something with. Nothing is called or sent by it. */
internal fun Find.opening(): Pair<Int, Intent>? = when (kind) {
    FindKind.Phone -> R.string.phototext_dial to
        Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", text.filter { it.isDigit() || it == '+' }, null))
    FindKind.Email -> R.string.phototext_write to Intent(Intent.ACTION_SENDTO, Uri.fromParts("mailto", text, null))
    FindKind.Web -> R.string.phototext_open to
        Intent(Intent.ACTION_VIEW, (if (text.startsWith("http", ignoreCase = true)) text else "https://$text").toUri())
    FindKind.Total, FindKind.Amount, FindKind.Date -> null
}

private fun Context.open(intent: Intent) {
    try {
        startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(this, R.string.phototext_no_app, Toast.LENGTH_SHORT).show()
    }
}

@Composable
private fun ColumnScope.Choosing(text: FoundText, chosen: Set<Int>, actions: PhotoTextActions) {
    Scrolling {
        Title(stringResource(R.string.phototext_choose))
        Muted(stringResource(R.string.phototext_choose_hint))
        text.lines.forEachIndexed { index, line ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(TepalSizes.Space12),
                modifier = Modifier
                    .fillMaxWidth()
                    .toggleable(index in chosen, role = Role.Checkbox) { actions.onToggle(index) }
                    .heightIn(min = TepalSizes.MinTouchTarget),
            ) {
                Text(line.text, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                Box(Modifier.size(TepalSelectionSizes.Check), contentAlignment = Alignment.Center) {
                    if (index in chosen) {
                        Icon(
                            painterResource(R.drawable.ic_select_check),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                        )
                    }
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }
    }
    SideBySide(Modifier.fillMaxWidth().padding(top = TepalSizes.Space14)) {
        PillButton(stringResource(R.string.phototext_cancel), actions.onStopChoosing, colors = quiet())
        PillButton(
            if (chosen.isEmpty()) {
                stringResource(R.string.phototext_copy_none)
            } else {
                pluralStringResource(R.plurals.phototext_copy_lines, chosen.size, chosen.size)
            },
            { actions.onCopy(text.only(chosen)) },
            enabled = chosen.isNotEmpty(),
            icon = R.drawable.ic_copy,
        )
    }
}

@Composable
private fun quiet() =
    PillButtonColors.of(MaterialTheme.colorScheme.onBackground, container = MaterialTheme.colorScheme.background)

@Composable
private fun size(bytes: Long): String = Formatter.formatShortFileSize(LocalContext.current, bytes)
