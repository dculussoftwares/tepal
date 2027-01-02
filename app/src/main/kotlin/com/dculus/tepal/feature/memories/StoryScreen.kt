package com.dculus.tepal.feature.memories

import android.content.Context
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.TextUnit
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.currentStateAsState
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil3.compose.AsyncImage
import com.dculus.tepal.R
import com.dculus.tepal.core.media.MediaItem
import com.dculus.tepal.core.memories.HiddenThing
import com.dculus.tepal.core.ui.DateLabels
import com.dculus.tepal.core.ui.LoadingPage
import com.dculus.tepal.core.ui.LocalTepalPalette
import com.dculus.tepal.core.ui.MediaThumbnail
import com.dculus.tepal.core.ui.PillButton
import com.dculus.tepal.core.ui.PillButtonColors
import com.dculus.tepal.core.ui.SystemBarIcons
import com.dculus.tepal.core.ui.TepalColors
import com.dculus.tepal.core.ui.TepalMediaTheme
import com.dculus.tepal.core.ui.TepalMemorySizes
import com.dculus.tepal.core.ui.TepalSheet
import com.dculus.tepal.core.ui.TepalSizes
import com.dculus.tepal.core.ui.TepalToolSizes
import com.dculus.tepal.core.ui.TepalViewerSizes
import java.time.LocalDate

/** How long a photo stays before the story moves on by itself. */
internal const val STORY_MILLIS = 5_000L

internal class StoryActions(
    val onClose: () -> Unit = {},
    val onNext: () -> Unit = {},
    val onPrevious: () -> Unit = {},
    val onShare: (MediaItem) -> Unit = {},
    /** Shows the photo in the viewer, among all of [ids]. */
    val onView: (ids: List<Long>, id: Long) -> Unit = { _, _ -> },
    val onShowLess: () -> Unit = {},
    val onCloseSheet: () -> Unit = {},
    val onHide: (HiddenThing) -> Unit = {},
)

@Composable
internal fun StoryScreen(
    viewModel: StoryViewModel,
    onClose: () -> Unit,
    onShare: (MediaItem) -> Unit,
    onView: (List<Long>, Long) -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state == StoryState.Closed) {
        if (state == StoryState.Closed) onClose()
    }
    SystemBarIcons(darkStatus = false, darkNavigation = false)
    StoryContent(
        state,
        autoAdvance = rememberAutoAdvance(),
        actions = StoryActions(
            onClose = onClose,
            onNext = viewModel::next,
            onPrevious = viewModel::previous,
            onShare = onShare,
            onView = onView,
            onShowLess = viewModel::openSheet,
            onCloseSheet = viewModel::closeSheet,
            onHide = viewModel::hide,
        ),
    )
}

/** Not with TalkBack, which reads at its own pace, nor with animations switched off. */
@Composable
private fun rememberAutoAdvance(): Boolean {
    val context = LocalContext.current
    val accessibility = remember(context) {
        context.getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager
    }
    var reading by remember { mutableStateOf(accessibility.isTouchExplorationEnabled) }
    var still by remember { mutableStateOf(context.animationsOff()) }
    DisposableEffect(accessibility) {
        val listener = AccessibilityManager.TouchExplorationStateChangeListener { reading = it }
        accessibility.addTouchExplorationStateChangeListener(listener)
        onDispose { accessibility.removeTouchExplorationStateChangeListener(listener) }
    }
    LifecycleResumeEffect(accessibility) {
        reading = accessibility.isTouchExplorationEnabled
        still = context.animationsOff()
        onPauseOrDispose {}
    }
    return !reading && !still
}

private fun Context.animationsOff() =
    Settings.Global.getFloat(contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f

/** Dark in every theme, like the viewer. */
@Composable
internal fun StoryContent(state: StoryState, autoAdvance: Boolean, actions: StoryActions) {
    TepalMediaTheme {
        val palette = LocalTepalPalette.current
        CompositionLocalProvider(LocalContentColor provides palette.onMedia) {
            Box(Modifier.fillMaxSize().background(palette.media)) {
                if (state is StoryState.Showing) Story(state, autoAdvance, actions) else LoadingPage()
            }
        }
    }
    // The sheet follows the app's theme, like the viewer's.
    val showing = state as? StoryState.Showing ?: return
    showing.choices?.let { HideSheet(it, actions) }
}

@Composable
private fun Story(state: StoryState.Showing, autoAdvance: Boolean, actions: StoryActions) {
    val item = state.item
    var held by remember { mutableStateOf(false) }
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val running = autoAdvance && !held && state.choices == null && lifecycle.isAtLeast(Lifecycle.State.RESUMED)
    var progress by remember(item.id, state.memory.yearsAgo) { mutableFloatStateOf(0f) }
    val next by rememberUpdatedState(actions.onNext)
    LaunchedEffect(item.id, state.memory.yearsAgo, running) {
        if (!running) return@LaunchedEffect
        var last = withFrameMillis { it }
        while (progress < 1f) {
            val now = withFrameMillis { it }
            progress = (progress + (now - last).toFloat() / STORY_MILLIS).coerceAtMost(1f)
            last = now
        }
        next()
    }

    StoryPicture(item)
    TapZones(actions, onHeld = { held = it })
    Shades()
    BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding()) {
        val compact = maxHeight < TepalMemorySizes.CompactHeight
        Column(Modifier.fillMaxSize()) {
            Bars(state.memory.shown.size, state.index, progress = { if (autoAdvance) progress else 1f })
            Header(state, actions)
            if (state.couldNotSave) {
                Text(
                    stringResource(R.string.memories_not_saved),
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.padding(horizontal = TepalMemorySizes.TextSide),
                )
            }
            Spacer(Modifier.weight(1f))
            // Scrolls when large text or a short screen leaves no room.
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Words(state, compact)
                Buttons(item, actions)
            }
        }
        if (item.isVideo) {
            IconButton(
                onClick = { actions.onView(state.memory.items.map { it.id }, item.id) },
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(TepalMemorySizes.PlayButton)
                    .background(LocalTepalPalette.current.bar, CircleShape),
            ) {
                Icon(painterResource(R.drawable.ic_play), contentDescription = stringResource(R.string.memories_play))
            }
        }
    }
}

@Composable
private fun StoryPicture(item: MediaItem) {
    val window = LocalWindowInfo.current.containerSize
    // Fills the screen when photo and screen are the same way up; otherwise it would lose most of itself.
    val sameWay = (item.height >= item.width) == (window.height >= window.width)
    val scale = if (sameWay) ContentScale.Crop else ContentScale.Fit
    // The thumbnail is there at once; the photo itself covers it when it is read. A video stays a still picture.
    MediaThumbnail(item, Modifier.fillMaxSize())
    if (!item.isVideo) {
        var read by remember(item.id) { mutableStateOf(false) }
        AsyncImage(
            model = item.uri,
            contentDescription = null,
            contentScale = scale,
            onSuccess = { read = true },
            // Behind a photo that does not fill the screen, the media colour and not the cropped thumbnail.
            modifier = Modifier
                .fillMaxSize()
                .background(if (read) LocalTepalPalette.current.media else Color.Transparent),
        )
    }
}

/** Tap the left third for the photo before, the rest for the next; hold to pause; swipe either way. */
@Composable
private fun TapZones(actions: StoryActions, onHeld: (Boolean) -> Unit) {
    val current by rememberUpdatedState(actions)
    val previous = stringResource(R.string.memories_previous)
    val following = stringResource(R.string.memories_next)
    Row(
        Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectTapGestures(
                    onPress = {
                        onHeld(true)
                        tryAwaitRelease()
                        onHeld(false)
                    },
                    // A long press only pauses.
                    onLongPress = {},
                    onTap = { if (it.x < size.width / 3) current.onPrevious() else current.onNext() },
                )
            }
            .pointerInput(Unit) {
                var dragged = 0f
                detectHorizontalDragGestures(
                    onDragStart = { dragged = 0f },
                    onDragEnd = {
                        val far = TepalMemorySizes.Swipe.toPx()
                        if (dragged > far) current.onPrevious() else if (dragged < -far) current.onNext()
                    },
                ) { _, amount -> dragged += amount }
            },
    ) {
        // For TalkBack. They take no touches of their own.
        Box(
            Modifier.weight(1f).fillMaxHeight().semantics {
                contentDescription = previous
                role = Role.Button
                onClick {
                    current.onPrevious()
                    true
                }
            },
        )
        Box(
            Modifier.weight(2f).fillMaxHeight().semantics {
                contentDescription = following
                role = Role.Button
                onClick {
                    current.onNext()
                    true
                }
            },
        )
    }
}

@Composable
private fun Shades() {
    Column(Modifier.fillMaxSize()) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(TepalMemorySizes.TopShade)
                .background(Brush.verticalGradient(listOf(TepalMemorySizes.TopShadeColor, Color.Transparent))),
        )
        Spacer(Modifier.weight(1f))
        Box(
            Modifier
                .fillMaxWidth()
                .height(TepalMemorySizes.BottomShade)
                .background(Brush.verticalGradient(listOf(Color.Transparent, TepalMemorySizes.BottomShadeColor))),
        )
    }
}

@Composable
private fun Bars(count: Int, index: Int, progress: () -> Float) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(TepalMemorySizes.BarGap),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = TepalMemorySizes.BarsSide)
            .padding(top = TepalMemorySizes.BarsTop),
    ) {
        repeat(count) { i ->
            val shape = RoundedCornerShape(TepalMemorySizes.BarRadius)
            Box(
                Modifier
                    .weight(1f)
                    .height(TepalMemorySizes.BarHeight)
                    .background(TepalColors.OnDark.copy(alpha = TepalMemorySizes.BAR_TRACK_ALPHA), shape),
            ) {
                val part = when {
                    i < index -> 1f
                    i > index -> 0f
                    else -> progress()
                }
                if (part > 0f) {
                    Box(Modifier.fillMaxWidth(part).fillMaxHeight().background(TepalColors.OnDark, shape))
                }
            }
        }
    }
}

@Composable
private fun Header(state: StoryState.Showing, actions: StoryActions) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = TepalMemorySizes.HeaderStart, end = TepalMemorySizes.HeaderEnd, top = TepalSizes.Space8),
    ) {
        Text(
            stringResource(titleOf(state.week)),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.weight(1f).semantics { heading() },
        )
        IconButton(onClick = { actions.onView(state.memory.items.map { it.id }, state.item.id) }) {
            Icon(painterResource(R.drawable.ic_viewer_image), contentDescription = stringResource(R.string.memories_open))
        }
        IconButton(onClick = actions.onClose) {
            Icon(painterResource(R.drawable.ic_select_close), contentDescription = stringResource(R.string.memories_close))
        }
    }
}

@Composable
private fun Words(state: StoryState.Showing, compact: Boolean) {
    val memory = state.memory
    val locale = LocalConfiguration.current.locales[0]
    val number: TextUnit = if (compact) TepalMemorySizes.SmallNumber else TepalMemorySizes.BigNumber
    val count = memory.items.size
    val photos = pluralStringResource(
        if (memory.items.any { it.isVideo }) R.plurals.memories_items else R.plurals.memories_photos,
        count,
        count,
    )
    val years = pluralStringResource(R.plurals.memories_years_words, memory.yearsAgo)
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = TepalMemorySizes.TextSide)
            .semantics(mergeDescendants = true) {},
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(TepalSizes.Space10)) {
            Text(
                String.format(locale, "%d", memory.yearsAgo),
                style = MaterialTheme.typography.displayMedium,
                fontSize = number,
                lineHeight = number,
                modifier = Modifier.alignByBaseline(),
            )
            Text(
                years,
                style = MaterialTheme.typography.titleLarge,
                fontSize = TepalMemorySizes.YearsText,
                modifier = Modifier.alignByBaseline(),
            )
        }
        memory.place?.let {
            Text(
                it,
                style = MaterialTheme.typography.headlineMedium,
                fontSize = TepalMemorySizes.PlaceText,
                lineHeight = TepalMemorySizes.PlaceLineHeight,
            )
        }
        Text("${state.item.dateWords(locale)}, $photos", style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun Buttons(item: MediaItem, actions: StoryActions) {
    val palette = LocalTepalPalette.current
    // One line as designed; with large text, one below the other.
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(TepalSizes.Space10),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = TepalMemorySizes.ButtonsSide)
            .padding(top = TepalSizes.Space20, bottom = TepalMemorySizes.ButtonsBottom),
    ) {
        PillButton(
            stringResource(R.string.memories_show_less),
            actions.onShowLess,
            icon = R.drawable.ic_people_hide,
            colors = PillButtonColors.of(palette.onMedia),
            border = BorderStroke(TepalViewerSizes.ButtonStroke, palette.onMedia),
            modifier = Modifier.weight(1f),
        )
        PillButton(
            stringResource(R.string.memories_share),
            { actions.onShare(item) },
            icon = R.drawable.ic_viewer_share,
            colors = PillButtonColors.of(palette.onLightButton, palette.lightButton),
        )
    }
}

@Composable
private fun HideSheet(choices: List<HiddenThing>, actions: StoryActions) {
    val locale = LocalConfiguration.current.locales[0]
    TepalSheet(actions.onCloseSheet, overMedia = true) {
        Text(
            stringResource(R.string.memories_show_less),
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            stringResource(R.string.memories_show_less_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = TepalSizes.Space8),
        )
        choices.forEach { thing ->
            val (title, detail) = when (thing.kind) {
                HiddenThing.Kind.Day -> stringResource(R.string.memories_hide_day) to
                    DateLabels(locale).date(LocalDate.parse(thing.key))
                HiddenThing.Kind.Person -> stringResource(R.string.memories_hide_person, thing.label) to null
                HiddenThing.Kind.Place -> stringResource(R.string.memories_hide_place) to thing.label
                HiddenThing.Kind.Album -> stringResource(R.string.memories_hide_album) to thing.label
            }
            Column(
                verticalArrangement = Arrangement.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(role = Role.Button) { actions.onHide(thing) }
                    .heightIn(min = TepalToolSizes.RowHeight)
                    .padding(vertical = TepalSizes.Space8),
            ) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                detail?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}
