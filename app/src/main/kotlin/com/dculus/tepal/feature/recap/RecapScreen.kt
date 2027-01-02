package com.dculus.tepal.feature.recap

import android.graphics.Bitmap
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.min
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dculus.tepal.R
import com.dculus.tepal.core.ui.LocalTepalPalette
import com.dculus.tepal.core.ui.MessageCard
import com.dculus.tepal.core.ui.MessagePage
import com.dculus.tepal.core.ui.PillButton
import com.dculus.tepal.core.ui.PillButtonColors
import com.dculus.tepal.core.ui.SubPageHeader
import com.dculus.tepal.core.ui.TepalColors
import com.dculus.tepal.core.ui.TepalRadii
import com.dculus.tepal.core.ui.TepalRecapSizes
import com.dculus.tepal.core.ui.TepalSizes

@Composable
internal fun RecapScreen(onBack: () -> Unit, viewModel: RecapViewModel = hiltViewModel()) {
    val context = LocalContext.current
    val state by viewModel.state.collectAsStateWithLifecycle()
    val madeWith by viewModel.madeWith.collectAsStateWithLifecycle(true)
    val showPeople by viewModel.showPeople.collectAsStateWithLifecycle()
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    val painter = remember { CardPainter(context) }
    LaunchedEffect(viewModel) {
        viewModel.messages.collect { message ->
            val words = when (message) {
                RecapMessage.Saved -> R.string.recap_saved
                RecapMessage.NotSaved -> R.string.recap_not_saved
                RecapMessage.NotShared -> R.string.recap_not_shared
                is RecapMessage.Share -> {
                    context.startActivity(shareCardIntent(context, message.file))
                    return@collect
                }
            }
            Toast.makeText(context, words, Toast.LENGTH_SHORT).show()
        }
    }
    RecapContent(
        state = state,
        choices = CardChoices(showPeople, madeWith),
        busy = busy,
        painter = painter,
        pictures = viewModel::pictures,
        actions = RecapActions(
            onBack = onBack,
            onRetry = viewModel::retry,
            onYear = viewModel::chooseYear,
            onMonth = viewModel::chooseMonth,
            onShowPeople = viewModel::setShowPeople,
            onMadeWith = viewModel::setMadeWith,
            onSave = { card, bitmaps, period -> viewModel.save(card, bitmaps, period, painter) },
            onShare = { card, bitmaps, period -> viewModel.share(card, bitmaps, period, painter) },
        ),
    )
}

internal class RecapActions(
    val onBack: () -> Unit = {},
    val onRetry: () -> Unit = {},
    val onYear: (Int) -> Unit = {},
    val onMonth: (Int?) -> Unit = {},
    val onShowPeople: (Boolean) -> Unit = {},
    val onMadeWith: (Boolean) -> Unit = {},
    val onSave: (Card, Map<Picture, Bitmap>, Period) -> Unit = { _, _, _ -> },
    val onShare: (Card, Map<Picture, Bitmap>, Period) -> Unit = { _, _, _ -> },
)

@Composable
internal fun RecapContent(
    state: RecapState,
    choices: CardChoices,
    busy: Boolean,
    painter: CardPainter,
    pictures: suspend (Card) -> Map<Picture, Bitmap>,
    actions: RecapActions,
) {
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        val title = (state as? RecapState.Content)?.let { stringResource(R.string.recap_title, periodName(it.recap.period)) }
        SubPageHeader(title ?: stringResource(R.string.recap_title_none), actions.onBack)
        when (state) {
            RecapState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                val loading = stringResource(R.string.loading)
                CircularProgressIndicator(Modifier.semantics { contentDescription = loading })
            }
            RecapState.NoAccess -> MessagePage {
                MessageCard(
                    R.drawable.ic_lock,
                    stringResource(R.string.photos_no_access_title),
                    stringResource(R.string.photos_no_access_ask),
                )
            }
            RecapState.Failed -> MessagePage {
                MessageCard(
                    R.drawable.ic_broken,
                    stringResource(R.string.recap_failed),
                    stringResource(R.string.recap_failed_hint),
                ) {
                    PillButton(stringResource(R.string.recap_try_again), actions.onRetry, Modifier.fillMaxWidth())
                }
            }
            RecapState.Empty -> MessagePage {
                MessageCard(
                    R.drawable.ic_photos,
                    stringResource(R.string.recap_nothing),
                    stringResource(R.string.recap_nothing_hint),
                )
            }
            is RecapState.Content -> Cards(state, choices, busy, painter, pictures, actions)
        }
    }
}

@Composable
private fun Cards(
    state: RecapState.Content,
    choices: CardChoices,
    busy: Boolean,
    painter: CardPainter,
    pictures: suspend (Card) -> Map<Picture, Bitmap>,
    actions: RecapActions,
) {
    val resources = LocalResources.current
    val language = LocalConfiguration.current.locales
    val shown = remember(state, choices, language) {
        cards(state.recap, choices.copy(partial = state.partial, soFar = state.soFar), resources)
    }
    // A new period starts at its first card.
    key(state.recap.period) {
        val pager = rememberPagerState { shown.size }
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val wide = maxWidth > maxHeight
            val cardHeight = if (wide) {
                min(maxHeight - TepalRecapSizes.CardMarginWide, TepalRecapSizes.CardHeight)
            } else {
                (maxHeight - TepalRecapSizes.Controls).coerceIn(TepalRecapSizes.CardLeast, TepalRecapSizes.CardHeight)
            }
            val cardWidth = min(cardHeight * PICTURE_WIDTH.toFloat() / PICTURE_HEIGHT.toFloat(), maxWidth)
            val card = shown[pager.currentPage.coerceIn(0, shown.lastIndex)]
            // Null while loading. Nothing is saved or shared that has not been drawn here first.
            val bitmaps by produceState<Pair<Card, Map<Picture, Bitmap>>?>(null, card) { value = card to pictures(card) }
            val ready = bitmaps?.takeIf { it.first == card }?.second
            val controls: @Composable () -> Unit = {
                Controls(state, card, ready, busy, choices, actions)
            }
            if (wide) {
                Row(Modifier.fillMaxSize()) {
                    Column(Modifier.width(cardWidth + TepalSizes.Space24 * 2).verticalScroll(rememberScrollState())) {
                        Pages(shown, pager, painter, pictures, cardWidth, cardHeight)
                    }
                    Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                        Periods(state, actions)
                        controls()
                    }
                }
            } else {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                ) {
                    Periods(state, actions)
                    Pages(shown, pager, painter, pictures, cardWidth, cardHeight)
                    controls()
                }
            }
        }
    }
}

@Composable
private fun Pages(
    cards: List<Card>,
    pager: PagerState,
    painter: CardPainter,
    pictures: suspend (Card) -> Map<Picture, Bitmap>,
    width: Dp,
    height: Dp,
) {
    HorizontalPager(pager, Modifier.fillMaxWidth().height(height)) { page ->
        val card = cards.getOrNull(page) ?: return@HorizontalPager
        val bitmaps by produceState(emptyMap<Picture, Bitmap>(), card) { value = pictures(card) }
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CardView(card, bitmaps, painter, Modifier.size(width, height))
        }
    }
    val place = stringResource(R.string.recap_card_of, pager.currentPage + 1, cards.size)
    if (cards.size > 1) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(TepalRecapSizes.DotGap, Alignment.CenterHorizontally),
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = TepalSizes.Space14)
                .semantics { contentDescription = place },
        ) {
            repeat(cards.size) { i ->
                val current = i == pager.currentPage
                Box(
                    Modifier
                        .size(if (current) TepalRecapSizes.DotWide else TepalRecapSizes.Dot, TepalRecapSizes.Dot)
                        .background(
                            if (current) TepalColors.HeroGreen else MaterialTheme.colorScheme.outlineVariant,
                            CircleShape,
                        ),
                )
            }
        }
    }
}

/** The card as it will be saved, with the design's round corners on screen. */
@Composable
internal fun CardView(card: Card, bitmaps: Map<Picture, Bitmap>, painter: CardPainter, modifier: Modifier = Modifier) {
    val spoken = card.spoken
    Canvas(
        modifier
            .clip(RoundedCornerShape(TepalRadii.Hero))
            .semantics { contentDescription = spoken },
    ) {
        drawIntoCanvas { painter.draw(it.nativeCanvas, size.width, card, bitmaps) }
    }
}

/** Which year, and the whole of it or one month. */
@Composable
private fun Periods(state: RecapState.Content, actions: RecapActions) {
    if (state.years.size < 2 && state.months.isEmpty()) return
    val period = state.recap.period
    val whole = stringResource(R.string.recap_whole_year)
    Row(
        horizontalArrangement = Arrangement.spacedBy(TepalSizes.Space8, Alignment.CenterHorizontally),
        modifier = Modifier.fillMaxWidth().padding(bottom = TepalSizes.Space10),
    ) {
        // With one year there is nothing to choose, and the title says which it is.
        if (state.years.size > 1) {
            Choice(
                stringResource(R.string.recap_year, period.year.toString()),
                period.year.toString(),
                state.years.map { it.toString() to { actions.onYear(it) } },
            )
        }
        if (state.months.isNotEmpty()) {
            val shown = period.month?.let(::monthName) ?: whole
            Choice(
                stringResource(R.string.recap_part, shown),
                shown,
                listOf(whole to { actions.onMonth(null) }) +
                    state.months.map { monthName(it) to { actions.onMonth(it) } },
            )
        }
    }
}

@Composable
private fun Choice(spoken: String, value: String, options: List<Pair<String, () -> Unit>>) {
    var open by remember { mutableStateOf(false) }
    Box {
        PillButton(
            value,
            onClick = { open = true },
            colors = PillButtonColors.soft(),
            enabled = options.size > 1,
            minHeight = TepalSizes.MinTouchTarget,
            modifier = Modifier.semantics { contentDescription = spoken },
        )
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEach { (name, choose) ->
                DropdownMenuItem(
                    text = { Text(name) },
                    onClick = {
                        open = false
                        choose()
                    },
                )
            }
        }
    }
}

@Composable
private fun Controls(
    state: RecapState.Content,
    card: Card,
    bitmaps: Map<Picture, Bitmap>?,
    busy: Boolean,
    choices: CardChoices,
    actions: RecapActions,
) {
    // A card of nothing but people has nothing to share without them.
    val empty = card.kind == CardKind.People && !choices.showPeople
    Column(
        modifier = Modifier
            .widthIn(max = TepalSizes.ContentMaxWidth)
            .fillMaxWidth()
            .padding(horizontal = TepalSizes.Space28, vertical = TepalSizes.Space4),
    ) {
        if (card.hasPeople) {
            Toggle(
                stringResource(R.string.recap_show_people),
                stringResource(R.string.recap_shows_people),
                choices.showPeople,
                actions.onShowPeople,
            )
        }
        Toggle(stringResource(R.string.recap_show_made_with), null, choices.madeWith, actions.onMadeWith)
        val enabled = bitmaps != null && !busy && !empty
        Row(
            horizontalArrangement = Arrangement.spacedBy(TepalSizes.Space10),
            modifier = Modifier.fillMaxWidth().padding(top = TepalSizes.Space8),
        ) {
            PillButton(
                stringResource(R.string.recap_save),
                onClick = { bitmaps?.let { actions.onSave(card, it, state.recap.period) } },
                modifier = Modifier.weight(1f),
                colors = PillButtonColors.of(
                    MaterialTheme.colorScheme.onSurface,
                    MaterialTheme.colorScheme.surfaceContainer,
                ),
                enabled = enabled,
            )
            PillButton(
                stringResource(R.string.recap_share),
                onClick = { bitmaps?.let { actions.onShare(card, it, state.recap.period) } },
                modifier = Modifier.weight(2f),
                icon = R.drawable.ic_viewer_share,
                enabled = enabled,
            )
        }
        if (state.partial) Note(stringResource(R.string.recap_partial))
        if (state.whatsAppLeftOut) Note(stringResource(R.string.recap_no_whatsapp))
    }
}

@Composable
private fun Note(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(top = TepalSizes.Space10),
    )
}

@Composable
private fun Toggle(title: String, hint: String?, checked: Boolean, onToggle: (Boolean) -> Unit) {
    val switchOff = LocalTepalPalette.current.switchOff
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(TepalSizes.Space12),
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(checked, role = Role.Switch, onValueChange = onToggle)
            .heightIn(min = TepalSizes.SwitchHeight),
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.labelLarge)
            if (hint != null) {
                Text(hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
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
