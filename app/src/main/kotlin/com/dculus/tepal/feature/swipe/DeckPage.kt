package com.dculus.tepal.feature.swipe

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.animate
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.imageLoader
import com.dculus.tepal.R
import com.dculus.tepal.core.media.MediaItem
import com.dculus.tepal.core.ui.PillButton
import com.dculus.tepal.core.ui.TepalColors
import com.dculus.tepal.core.ui.TepalRadii
import com.dculus.tepal.core.ui.TepalSizes
import com.dculus.tepal.core.ui.TepalSwipeSizes
import com.dculus.tepal.core.ui.thumbnailRequest
import kotlinx.coroutines.delay

@Composable
internal fun DeckPage(pile: PileView, asking: Boolean, actions: SwipeActions) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val landscape = maxWidth > maxHeight
        Column(Modifier.fillMaxSize()) {
            Header(pile, actions.onBack)
            if (landscape) {
                Row(Modifier.weight(1f)) {
                    Cards(pile, asking, actions, Modifier.weight(1f).fillMaxHeight())
                    Column(
                        Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Controls(pile, asking, actions)
                    }
                }
            } else {
                Cards(pile, asking, actions, Modifier.weight(1f).fillMaxWidth())
                Controls(pile, asking, actions)
            }
        }
    }
}

@Composable
private fun Header(pile: PileView, onClose: () -> Unit) {
    Column {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = TepalSizes.Space4,
                    top = TepalSizes.Space8,
                    end = TepalSizes.ScreenPadding,
                    bottom = TepalSizes.Space8,
                ),
        ) {
            IconButton(onClick = onClose) {
                Icon(painterResource(R.drawable.ic_select_close), stringResource(R.string.swipe_close))
            }
            Text(
                pileName(pile.key),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.weight(1f).semantics { heading() },
            )
            if (pile.cards.isNotEmpty()) {
                Text(
                    stringResource(R.string.swipe_position, pile.decided + 1, pile.total),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        LinearProgressIndicator(
            progress = { if (pile.total == 0) 1f else pile.decided.toFloat() / pile.total },
            color = MaterialTheme.colorScheme.tertiary,
            trackColor = MaterialTheme.colorScheme.outlineVariant,
            gapSize = 0.dp,
            drawStopIndicator = {},
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = TepalSizes.ScreenPadding)
                .height(TepalSwipeSizes.ProgressHeight),
        )
    }
}

/** The card on top, the next one behind it, and the picture of the one after already asked for. */
@Composable
private fun Cards(pile: PileView, asking: Boolean, actions: SwipeActions, modifier: Modifier = Modifier) {
    BoxWithConstraints(
        modifier.padding(horizontal = TepalSwipeSizes.CardSide, vertical = TepalSizes.Space16),
        contentAlignment = Alignment.Center,
    ) {
        val top = pile.cards.firstOrNull()
        if (top == null) {
            Text(
                stringResource(R.string.swipe_through),
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
            )
            return@BoxWithConstraints
        }
        val width = minOf(maxWidth, TepalSwipeSizes.CardMaxWidth, maxHeight * TepalSwipeSizes.CARD_SHAPE)
        val height = minOf(maxHeight, width / TepalSwipeSizes.CARD_SHAPE)
        val pixels = with(LocalDensity.current) { maxOf(width, height).roundToPx() }.coerceAtLeast(1)
        val context = LocalContext.current
        val soon = pile.cards.getOrNull(2)
        LaunchedEffect(soon, pixels) {
            if (soon != null) context.imageLoader.enqueue(thumbnailRequest(context, soon, pixels))
        }

        val shape = RoundedCornerShape(TepalRadii.LargePhoto)
        val size = Modifier.size(width, height)
        pile.cards.getOrNull(1)?.let { next ->
            key(next.id) {
                Picture(
                    next,
                    pixels,
                    size
                        .graphicsLayer {
                            translationY = TepalSwipeSizes.NextCardDrop.toPx()
                            scaleX = TepalSwipeSizes.NEXT_CARD_SCALE
                            scaleY = TepalSwipeSizes.NEXT_CARD_SCALE
                        }
                        .alpha(TepalSwipeSizes.NEXT_CARD_ALPHA)
                        .clip(shape)
                        .clearAndSetSemantics {},
                )
            }
        }
        TopCard(top, pile, pixels, asking, actions, size)
    }
}

@Composable
private fun TopCard(
    item: MediaItem,
    pile: PileView,
    pixels: Int,
    asking: Boolean,
    actions: SwipeActions,
    modifier: Modifier,
) {
    val labels = rememberLabels()
    val date = labels.dateOf(item)
    val size = size(item.sizeBytes)
    val position = pile.decided + 1
    val plain = if (item.isVideo) {
        stringResource(
            R.string.swipe_card_video,
            date, size, position, pile.total, labels.length(item.durationMillis),
        )
    } else {
        stringResource(R.string.swipe_card_photo, date, size, position, pile.total)
    }
    val description = if (item.isFavourite) stringResource(R.string.swipe_card_favourite, plain) else plain
    val bin = stringResource(R.string.swipe_bin_label)
    val keep = stringResource(R.string.swipe_keep_label)
    val favourite = stringResource(R.string.swipe_favourite_label)
    val open = stringResource(R.string.swipe_open)
    // This box stays while the cards in it change, so a screen reader says each new one.
    Box(
        modifier.clearAndSetSemantics {
            contentDescription = description
            liveRegion = LiveRegionMode.Polite
            role = Role.Button
            onClick(open) {
                actions.onView(item)
                true
            }
            if (!asking) {
                customActions = listOf(
                    CustomAccessibilityAction(keep) {
                        actions.onDecide(item, true)
                        true
                    },
                    CustomAccessibilityAction(bin) {
                        actions.onDecide(item, false)
                        true
                    },
                    CustomAccessibilityAction(favourite) {
                        actions.onFavourite(item)
                        true
                    },
                )
            }
        },
    ) {
        key(item.id) { Draggable(item, pixels, asking, actions, date, size) }
    }
}

@Composable
private fun Draggable(
    item: MediaItem,
    pixels: Int,
    asking: Boolean,
    actions: SwipeActions,
    date: String,
    size: String,
) {
    var offset by remember { mutableFloatStateOf(0f) }
    var width by remember { mutableFloatStateOf(1f) }
    val fling = with(LocalDensity.current) { TepalSwipeSizes.Fling.toPx() }
    val current by rememberUpdatedState(actions)
    // Where the finger is. Read while drawing only, so dragging never lays the page out again.
    val drag = rememberDraggableState { offset += it }
    val shape = RoundedCornerShape(TepalRadii.LargePhoto)
    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer {
                width = this.size.width
                translationX = offset
                rotationZ = offset / this.size.width * TepalSwipeSizes.TILT_DEGREES
            }
            .shadow(TepalSizes.Space8, shape)
            .clip(shape)
            .draggable(
                state = drag,
                orientation = Orientation.Horizontal,
                enabled = !asking,
                onDragStopped = { velocity ->
                    suspend fun slideTo(target: Float) = animate(offset, target) { value, _ -> offset = value }
                    val keep = swipeDecision(offset, velocity, width, fling)
                    if (keep == null) {
                        slideTo(0f)
                    } else {
                        slideTo(if (keep) width * OFF_CARD else -width * OFF_CARD)
                        current.onDecide(item, keep)
                        // Still here after a moment means the note could not be saved: come back.
                        delay(COME_BACK_MILLIS)
                        slideTo(0f)
                    }
                },
            )
            .clickable { current.onView(item) },
    ) {
        Picture(item, pixels, Modifier.fillMaxSize())
        Box(
            Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, Color.Black.copy(alpha = TepalSwipeSizes.SHADE_ALPHA)),
                    ),
                )
                .padding(
                    start = TepalSizes.ScreenPadding,
                    end = TepalSizes.ScreenPadding,
                    top = TepalSwipeSizes.ShadeHeight,
                    bottom = TepalSizes.Space16,
                ),
        ) {
            val info = stringResource(R.string.swipe_info, date, size)
            Text(
                if (item.isVideo) "${rememberLabels().length(item.durationMillis)}  $info" else info,
                style = MaterialTheme.typography.labelLarge,
                color = TepalColors.OnDark,
            )
        }
        if (item.isVideo) {
            Icon(
                painterResource(R.drawable.ic_play),
                contentDescription = null,
                tint = TepalColors.OnDark,
                modifier = Modifier
                    .align(Alignment.Center)
                    .background(Color.Black.copy(alpha = TepalSwipeSizes.NEXT_CARD_ALPHA), CircleShape)
                    .padding(TepalSizes.Space16)
                    .size(TepalSizes.Icon),
            )
        }
        if (item.isFavourite) {
            Icon(
                painterResource(R.drawable.ic_viewer_heart_filled),
                contentDescription = null,
                tint = TepalColors.OnDark,
                modifier = Modifier.align(Alignment.TopCenter).padding(TepalSizes.Space20).size(TepalSizes.Icon),
            )
        }
        // Which of the two it will be, while dragging.
        SwipeLabel(
            stringResource(R.string.swipe_bin),
            R.drawable.ic_bin,
            TepalColors.AlertRed,
            Modifier.align(Alignment.TopEnd).graphicsLayer {
                alpha = (-offset / (width * TepalSwipeSizes.LABEL_FULL_AT)).coerceIn(0f, 1f)
            },
        )
        SwipeLabel(
            stringResource(R.string.swipe_keep),
            R.drawable.ic_check,
            TepalColors.ActionGreen,
            Modifier.align(Alignment.TopStart).graphicsLayer {
                alpha = (offset / (width * TepalSwipeSizes.LABEL_FULL_AT)).coerceIn(0f, 1f)
            },
        )
    }
}

private const val COME_BACK_MILLIS = 1_000L

/** How far a decided card flies, in card widths: far enough to be out of sight while tilted. */
private const val OFF_CARD = 1.5f

@Composable
private fun Picture(item: MediaItem, pixels: Int, modifier: Modifier) {
    val context = LocalContext.current
    val request = remember(item.uri, item.modifiedAtSeconds, pixels) { thumbnailRequest(context, item, pixels) }
    var broken by remember(request) { mutableStateOf(false) }
    Box(modifier.background(MaterialTheme.colorScheme.outlineVariant), Alignment.Center) {
        AsyncImage(
            model = request,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            onError = { broken = true },
            onSuccess = { broken = false },
            modifier = Modifier.fillMaxSize(),
        )
        if (broken) {
            Icon(
                painterResource(R.drawable.ic_broken),
                contentDescription = stringResource(R.string.thumbnail_broken),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(TepalSizes.Icon),
            )
        }
    }
}

@Composable
private fun SwipeLabel(text: String, @DrawableRes icon: Int, color: Color, modifier: Modifier) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(TepalSwipeSizes.ButtonGap),
        modifier = modifier
            .padding(TepalSizes.Space20)
            .background(color, CircleShape)
            .heightIn(min = TepalSwipeSizes.LabelHeight)
            .padding(horizontal = TepalSizes.Space16),
    ) {
        Icon(painterResource(icon), null, tint = TepalColors.OnDark, modifier = Modifier.size(TepalSizes.ButtonIcon))
        Text(text, style = MaterialTheme.typography.titleMedium, color = TepalColors.OnDark)
    }
}

/** The four buttons, then how many are marked and the way to the list. */
@Composable
private fun ColumnScope.Controls(pile: PileView, asking: Boolean, actions: SwipeActions) {
    val top = pile.cards.firstOrNull()
    val ready = top != null && !asking
    Row(
        verticalAlignment = Alignment.Bottom,
        modifier = Modifier.fillMaxWidth().padding(horizontal = TepalSizes.Space8),
    ) {
        Choice(
            R.drawable.ic_bin,
            stringResource(R.string.swipe_bin),
            stringResource(R.string.swipe_bin_label),
            TepalColors.AlertRed,
            TepalColors.OnDark,
            big = true,
            enabled = ready,
        ) { top?.let { actions.onDecide(it, false) } }
        Choice(
            R.drawable.ic_undo,
            stringResource(R.string.swipe_undo),
            stringResource(R.string.swipe_undo),
            MaterialTheme.colorScheme.surfaceContainer,
            MaterialTheme.colorScheme.onSurface,
            enabled = pile.canUndo && !asking,
            onClick = actions.onUndo,
        )
        Choice(
            R.drawable.ic_viewer_heart,
            stringResource(R.string.swipe_favourite),
            stringResource(R.string.swipe_favourite_label),
            MaterialTheme.colorScheme.surfaceContainer,
            MaterialTheme.colorScheme.onSurface,
            enabled = ready,
        ) { top?.let(actions.onFavourite) }
        Choice(
            R.drawable.ic_check,
            stringResource(R.string.swipe_keep),
            stringResource(R.string.swipe_keep_label),
            TepalColors.ActionGreen,
            TepalColors.OnDark,
            big = true,
            enabled = ready,
        ) { top?.let { actions.onDecide(it, true) } }
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(TepalSizes.Space12),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = TepalSizes.ScreenPadding, vertical = TepalSizes.Space14)
            // As high without the button as with it, so that the card and its buttons do not move when it comes.
            .heightIn(min = TepalSizes.MinTouchTarget),
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                pluralStringResource(R.plurals.swipe_to_bin, pile.marked.size, pile.marked.size),
                style = MaterialTheme.typography.titleSmall,
            )
            Text(
                stringResource(R.string.swipe_not_removed),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (pile.marked.isNotEmpty()) {
            PillButton(stringResource(R.string.swipe_check_list), actions.onCheck)
        } else if (top == null) {
            PillButton(stringResource(R.string.swipe_back_to_list), actions.onBack)
        }
    }
}

@Composable
private fun RowScope.Choice(
    @DrawableRes icon: Int,
    label: String,
    description: String,
    container: Color,
    content: Color,
    enabled: Boolean,
    big: Boolean = false,
    onClick: () -> Unit,
) {
    val diameter = if (big) TepalSwipeSizes.BigButton else TepalSwipeSizes.SmallButton
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(TepalSwipeSizes.ButtonGap),
        modifier = Modifier.weight(1f),
    ) {
        Surface(
            onClick = onClick,
            enabled = enabled,
            shape = CircleShape,
            color = container,
            contentColor = content,
            modifier = Modifier
                .alpha(if (enabled) 1f else TepalSwipeSizes.NEXT_CARD_ALPHA)
                .semantics {
                    contentDescription = description
                    role = Role.Button
                },
        ) {
            Box(Modifier.size(diameter), Alignment.Center) {
                Icon(
                    painterResource(icon),
                    contentDescription = null,
                    modifier = Modifier.size(if (big) TepalSwipeSizes.BigButtonIcon else TepalSizes.Icon),
                )
            }
        }
        // The button says it already.
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            textAlign = TextAlign.Center,
            // One word under a button must not break in the middle, however large the text is set.
            maxLines = 1,
            autoSize = TextAutoSize.StepBased(
                minFontSize = TepalSwipeSizes.ButtonTextMin,
                maxFontSize = MaterialTheme.typography.labelMedium.fontSize,
            ),
            modifier = Modifier.clearAndSetSemantics {},
        )
    }
}
