package com.dculus.tepal.feature.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import com.dculus.tepal.R
import com.dculus.tepal.core.ui.PillButton
import com.dculus.tepal.core.ui.PillButtonColors
import com.dculus.tepal.core.ui.TepalEditorSizes
import com.dculus.tepal.core.ui.TepalRadii
import com.dculus.tepal.core.ui.TepalSheet
import com.dculus.tepal.core.ui.TepalSizes
import com.dculus.tepal.feature.editor.edit.TextColour
import com.dculus.tepal.feature.editor.edit.TextItem
import com.dculus.tepal.feature.editor.edit.turnedPoint
import kotlin.math.roundToInt

private const val SIZE_STEP = 1.15f
private const val TURN_STEP = 15f
private const val MOVE_STEP = 0.04f

private fun TextColour.label() = when (this) {
    TextColour.White -> R.string.editor_colour_white
    TextColour.Black -> R.string.editor_colour_black
    TextColour.Yellow -> R.string.editor_colour_yellow
    TextColour.Red -> R.string.editor_colour_red
    TextColour.Green -> R.string.editor_colour_green
    TextColour.Blue -> R.string.editor_colour_blue
}

/** Everything the finger can do with words, as buttons, so none of it needs a gesture. */
@Composable
internal fun TextTools(state: EditorState, viewModel: EditorViewModel) {
    val colors = MaterialTheme.colorScheme
    val texts = state.params.texts
    val selected = state.selectedText
    FlowRow(
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.Center,
        itemVerticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().heightIn(min = TepalEditorSizes.PanelHeaderHeight),
    ) {
        Heading(stringResource(R.string.editor_text))
        PillButton(
            text = stringResource(R.string.editor_text_add),
            onClick = { viewModel.write(NEW_TEXT) },
            enabled = texts.size < TextItem.MAX_ITEMS && state.saving == null,
            colors = PillButtonColors.of(colors.onPrimary, colors.primary),
            minHeight = TepalSizes.MinTouchTarget,
        )
    }
    if (texts.isEmpty()) {
        Note(stringResource(R.string.editor_text_hint))
        return
    }
    if (texts.size >= TextItem.MAX_ITEMS) {
        Note(pluralStringResource(R.plurals.editor_text_limit, TextItem.MAX_ITEMS, TextItem.MAX_ITEMS))
    }
    Row(
        horizontalArrangement = Arrangement.spacedBy(TepalEditorSizes.ChipGap),
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).selectableGroup(),
    ) {
        texts.forEach { item ->
            val chosen = item.id == selected?.id
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .background(if (chosen) colors.primary else colors.background, CircleShape)
                    .selectable(chosen, onClick = { viewModel.selectText(item.id) }, role = Role.RadioButton)
                    .heightIn(min = TepalSizes.MinTouchTarget)
                    .widthIn(min = TepalSizes.MinTouchTarget, max = TepalEditorSizes.SidePanelWidth / 2),
            ) {
                Text(
                    text = item.words,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (chosen) colors.onPrimary else colors.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = TepalSizes.Space12),
                )
            }
        }
    }
    if (selected == null) return
    if (!state.params.shows(selected)) {
        Note(stringResource(R.string.editor_text_hidden))
        Choices { Choice(R.string.editor_text_bring, onClick = viewModel::bringTextIntoView) }
    }
    Choices {
        Choice(R.string.editor_text_edit) { viewModel.write(selected.id) }
        Choice(R.string.editor_text_delete, onClick = viewModel::deleteText)
        BackgroundChoice(selected.background) { viewModel.changeText { copy(background = !background) } }
    }
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).selectableGroup(),
    ) {
        TextColour.entries.forEach { colour ->
            Swatch(colour, colour == selected.colour) { viewModel.changeText { copy(colour = colour) } }
        }
    }
    Choices {
        Choice(R.string.editor_text_smaller) { viewModel.changeText { scaled(1 / SIZE_STEP) } }
        Choice(R.string.editor_text_bigger) { viewModel.changeText { scaled(SIZE_STEP) } }
    }
    Choices {
        Choice(R.string.editor_text_turn_left) { viewModel.changeText { turned(-TURN_STEP) } }
        Choice(R.string.editor_text_turn_right) { viewModel.changeText { turned(TURN_STEP) } }
    }
    Choices {
        Choice(R.string.editor_text_left, R.string.editor_text_move_left) { viewModel.moveText(-MOVE_STEP, 0f) }
        Choice(R.string.editor_text_right, R.string.editor_text_move_right) { viewModel.moveText(MOVE_STEP, 0f) }
        Choice(R.string.editor_text_up, R.string.editor_text_move_up) { viewModel.moveText(0f, -MOVE_STEP) }
        Choice(R.string.editor_text_down, R.string.editor_text_move_down) { viewModel.moveText(0f, MOVE_STEP) }
    }
    val seen = turnedPoint(selected.x, selected.y, state.params.turns)
    val crop = state.params.crop
    Note(
        stringResource(
            R.string.editor_text_place,
            ((seen.first - crop.left) / crop.width * 100).roundToInt(),
            ((seen.second - crop.top) / crop.height * 100).roundToInt(),
            (selected.size * 100).roundToInt(),
            TextItem.normal(selected.angle + 90f * state.params.turns).roundToInt(),
        ),
        Modifier.semantics { liveRegion = LiveRegionMode.Polite },
    )
}

@Composable
private fun Note(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier,
    )
}

@Composable
private fun Choices(content: @Composable () -> Unit) {
    ChipRow(
        gap = TepalEditorSizes.ChipGap,
        modifier = Modifier.fillMaxWidth().padding(top = TepalEditorSizes.ChipGap),
        content = content,
    )
}

@Composable
private fun Choice(label: Int, description: Int = label, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val spoken = stringResource(description)
    PillButton(
        text = stringResource(label),
        onClick = onClick,
        colors = PillButtonColors.of(colors.onSurface, colors.background),
        minHeight = TepalSizes.MinTouchTarget,
        modifier = Modifier.semantics { contentDescription = spoken },
    )
}

@Composable
private fun BackgroundChoice(on: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .background(if (on) colors.primary else colors.background, CircleShape)
            .toggleable(on, role = Role.Switch, onValueChange = { onClick() })
            .heightIn(min = TepalSizes.MinTouchTarget)
            .padding(horizontal = TepalSizes.ButtonPadding),
    ) {
        Text(
            text = stringResource(R.string.editor_text_background),
            style = MaterialTheme.typography.labelLarge,
            color = if (on) colors.onPrimary else colors.onSurface,
        )
    }
}

@Composable
private fun Swatch(colour: TextColour, selected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val name = stringResource(colour.label())
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(TepalSizes.MinTouchTarget)
            .border(TepalEditorSizes.SwatchRing, if (selected) colors.tertiary else Color.Transparent, CircleShape)
            .selectable(selected, onClick = onClick, role = Role.RadioButton)
            .semantics { contentDescription = name },
    ) {
        Box(
            Modifier
                .size(TepalEditorSizes.Swatch)
                .background(Color(colour.argb), CircleShape)
                .border(TepalEditorSizes.SwatchEdge, colors.outline, CircleShape),
        )
    }
}

/** Where words are typed. They are kept through rotation and the app being killed until Done or Cancel. */
@Composable
internal fun WritingSheet(existing: String, isNew: Boolean, onCancel: () -> Unit, onDone: (String) -> Unit) {
    val colors = MaterialTheme.colorScheme
    var words by rememberSaveable { mutableStateOf(existing) }
    val focus = remember { FocusRequester() }
    val label = stringResource(R.string.editor_text_field)
    TepalSheet(onCancel, overMedia = true) {
        Column(verticalArrangement = Arrangement.spacedBy(TepalEditorSizes.SheetGap)) {
            Text(
                text = stringResource(
                    if (isNew) R.string.editor_text_new_title else R.string.editor_text_change_title,
                ),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.semantics { heading() },
            )
            OutlinedTextField(
                value = words,
                onValueChange = { words = TextItem.limit(it) },
                label = { Text(label) },
                maxLines = 4,
                shape = RoundedCornerShape(TepalRadii.Cover),
                textStyle = MaterialTheme.typography.bodyLarge,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(TepalEditorSizes.SheetButtonGap),
                verticalArrangement = Arrangement.spacedBy(TepalEditorSizes.SheetButtonGap),
                modifier = Modifier.fillMaxWidth(),
            ) {
                PillButton(
                    stringResource(R.string.editor_cancel), onCancel, Modifier.weight(1f),
                    colors = PillButtonColors.of(colors.onSurface, colors.background),
                )
                PillButton(
                    stringResource(R.string.editor_text_done), { onDone(words) }, Modifier.weight(1f),
                    enabled = words.isNotBlank(),
                    colors = PillButtonColors.of(colors.onPrimary, colors.primary),
                )
            }
        }
    }
    LaunchedEffect(Unit) { focus.requestFocus() }
}
