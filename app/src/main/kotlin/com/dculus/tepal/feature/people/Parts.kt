package com.dculus.tepal.feature.people

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import com.dculus.tepal.R
import com.dculus.tepal.core.faces.Person
import com.dculus.tepal.core.ui.FaceImage
import com.dculus.tepal.core.ui.NoticeBar
import com.dculus.tepal.core.ui.TepalPeopleSizes
import com.dculus.tepal.core.ui.TepalRadii
import com.dculus.tepal.core.ui.TepalSizes

/** A full screen page: the background to the edges, the content clear of the system bars, a notice at its foot. */
@Composable
internal fun PeoplePage(
    notice: PeopleNotice? = null,
    onUndo: () -> Unit = {},
    onDismissNotice: () -> Unit = {},
    content: @Composable () -> Unit,
) {
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Box(Modifier.safeDrawingPadding()) {
            content()
            if (notice != null) {
                NoticeBar(
                    text = notice.message.text(),
                    onTimeout = onDismissNotice,
                    action = notice.undo?.let { stringResource(R.string.people_undo) },
                    onAction = onUndo,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .widthIn(max = TepalSizes.ContentMaxWidth)
                        .padding(horizontal = TepalSizes.Space16, vertical = TepalSizes.Space24),
                )
            }
        }
    }
}

@Composable
private fun PeopleMessage.text(): String = when (this) {
    is PeopleMessage.Joined ->
        name?.let { stringResource(R.string.people_joined, it) } ?: stringResource(R.string.people_joined_unnamed)
    is PeopleMessage.TakenOut ->
        if (name == null) {
            pluralStringResource(R.plurals.people_taken_out_unnamed, count, count)
        } else {
            pluralStringResource(R.plurals.people_taken_out, count, count, name)
        }
    PeopleMessage.SaveFailed -> stringResource(R.string.people_save_failed)
    PeopleMessage.DeleteFailed -> stringResource(R.string.people_delete_failed)
}

@Composable
internal fun photoCount(count: Int): String = pluralStringResource(R.plurals.people_photos, count, count)

@Composable
internal fun SettingsGear(onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.size(TepalSizes.MinTouchTarget)) {
        Icon(painterResource(R.drawable.ic_settings), stringResource(R.string.people_settings))
    }
}

/** A person in a grid: their face, their name or "Add name", and how many photos. */
@Composable
internal fun PersonTile(person: Person, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val count = photoCount(person.items.size)
    val name = person.name
    val description = if (name == null) {
        stringResource(R.string.people_tile_unnamed, count)
    } else {
        stringResource(R.string.people_tile_named, name, count)
    }
    val addName = stringResource(R.string.people_add_name)
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .clip(RoundedCornerShape(TepalRadii.LargeTile))
            .clickable(onClick = onClick)
            .clearAndSetSemantics {
                contentDescription = description
                role = Role.Button
                onClick(if (name == null) addName else null) {
                    onClick()
                    true
                }
            },
    ) {
        FaceImage(person.face, Modifier.widthIn(max = TepalPeopleSizes.Face).fillMaxWidth().aspectRatio(1f))
        Text(
            name ?: addName,
            style = MaterialTheme.typography.titleSmall.copy(
                fontSize = TepalPeopleSizes.TileText,
                lineHeight = TepalPeopleSizes.TileLineHeight,
            ),
            color = if (name == null) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = TepalSizes.Space8),
        )
        Text(
            count,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

/** The name of a part of a page, with a link at its end. */
@Composable
internal fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    /** Zero where what is above already leaves the room. */
    top: Dp = TepalPeopleSizes.SectionTop,
    trailing: @Composable RowScope.() -> Unit = {},
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(TepalSizes.Space12),
        modifier = modifier
            .fillMaxWidth()
            .padding(top = top, bottom = TepalPeopleSizes.SectionBottom),
    ) {
        Text(
            title,
            style = MaterialTheme.typography.titleMedium.copy(fontSize = TepalPeopleSizes.SectionText),
            modifier = Modifier.weight(1f).semantics { heading() },
        )
        trailing()
    }
}

/** A rounded card of rows. */
@Composable
internal fun PeopleCard(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Surface(
        shape = RoundedCornerShape(TepalRadii.Card),
        color = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = modifier.widthIn(max = TepalSizes.ContentMaxWidth).fillMaxWidth(),
    ) {
        Column(Modifier.padding(horizontal = TepalSizes.Space20, vertical = TepalSizes.Space4)) { content() }
    }
}

@Composable
internal fun RowLine() = HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

/** A row with an optional icon or picture, a title, a line under it, and something at its end. */
@Composable
internal fun PeopleRow(
    title: String,
    modifier: Modifier = Modifier,
    hint: String? = null,
    onClick: (() -> Unit)? = null,
    start: (@Composable () -> Unit)? = null,
    end: (@Composable () -> Unit)? = null,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(TepalSizes.Space12),
        modifier = modifier
            .then(
                if (onClick == null) {
                    Modifier.semantics(mergeDescendants = true) {}
                } else {
                    Modifier.clickable(role = Role.Button, onClick = onClick)
                },
            )
            .fillMaxWidth()
            .heightIn(min = TepalPeopleSizes.RowHeight)
            .padding(vertical = TepalSizes.Space8),
    ) {
        start?.invoke()
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall.copy(fontSize = MaterialTheme.typography.bodyLarge.fontSize))
            if (hint != null) {
                Text(
                    hint,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        end?.invoke()
    }
}

@Composable
internal fun IconCircle(
    @DrawableRes icon: Int,
    container: Color = MaterialTheme.colorScheme.secondaryContainer,
    content: Color = MaterialTheme.colorScheme.onSecondaryContainer,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.size(TepalPeopleSizes.RowIconCircle).background(container, CircleShape),
    ) {
        Icon(
            painterResource(icon),
            contentDescription = null,
            tint = content,
            modifier = Modifier.size(TepalPeopleSizes.RowIcon),
        )
    }
}

/** Said where only some photos may be seen. */
@Composable
internal fun PartialNote(modifier: Modifier = Modifier) {
    Text(
        stringResource(R.string.people_partial),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.padding(horizontal = TepalSizes.Space4, vertical = TepalSizes.Space8),
    )
}
