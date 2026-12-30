package com.dculus.tepal.feature.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.rememberSliderState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import com.dculus.tepal.R
import com.dculus.tepal.core.ui.TepalEditorSizes
import com.dculus.tepal.core.ui.TepalRadii
import com.dculus.tepal.core.ui.TepalSizes
import com.dculus.tepal.feature.editor.edit.AdjustTool
import com.dculus.tepal.feature.editor.edit.Adjustments
import com.dculus.tepal.feature.editor.edit.CropShape
import kotlin.math.roundToInt

@Composable
fun ToolsPanel(state: EditorState, viewModel: EditorViewModel, modifier: Modifier, sideways: Boolean) {
    val colors = MaterialTheme.colorScheme
    val radius = TepalRadii.BottomBarTop
    Surface(
        color = colors.surfaceContainer,
        contentColor = colors.onSurface,
        shape = if (sideways) {
            RoundedCornerShape(topStart = radius, bottomStart = radius)
        } else {
            RoundedCornerShape(topStart = radius, topEnd = radius)
        },
        modifier = modifier,
    ) {
        val sides = if (sideways) WindowInsetsSides.Bottom + WindowInsetsSides.End else WindowInsetsSides.Bottom
        Column(Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(sides))) {
            Column(
                Modifier
                    .weight(1f, fill = sideways)
                    .verticalScroll(rememberScrollState())
                    .heightIn(min = TepalEditorSizes.PanelContentHeight)
                    .padding(TepalEditorSizes.PanelPadding),
            ) {
                when (state.tab) {
                    EditorTab.Crop -> CropTools(state, viewModel)
                    EditorTab.Adjust -> AdjustTools(state, viewModel)
                }
            }
            HorizontalDivider(
                color = colors.outlineVariant,
                modifier = Modifier.padding(horizontal = TepalEditorSizes.TabsSide),
            )
            Row(Modifier.padding(TepalEditorSizes.TabsSide).selectableGroup()) {
                ToolTab(state.tab, EditorTab.Crop, R.drawable.ic_editor_crop, R.string.editor_crop, viewModel)
                ToolTab(state.tab, EditorTab.Adjust, R.drawable.ic_editor_adjust, R.string.editor_adjust, viewModel)
            }
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.ToolTab(
    selected: EditorTab,
    tab: EditorTab,
    icon: Int,
    label: Int,
    viewModel: EditorViewModel,
) {
    val colors = MaterialTheme.colorScheme
    val isSelected = selected == tab
    val content = if (isSelected) colors.onSecondaryContainer else colors.onSurfaceVariant
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(TepalSizes.TabLabelGap, Alignment.CenterVertically),
        modifier = Modifier
            .weight(1f)
            .selectable(isSelected, onClick = { viewModel.selectTab(tab) }, role = Role.Tab)
            .heightIn(min = TepalSizes.MinTouchTarget),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(TepalSizes.TabIndicatorWidth, TepalSizes.TabIndicatorHeight)
                .background(if (isSelected) colors.secondaryContainer else Color.Transparent, CircleShape),
        ) {
            Icon(painterResource(icon), null, tint = content, modifier = Modifier.size(TepalSizes.TabIcon))
        }
        Text(stringResource(label), style = MaterialTheme.typography.labelMedium, color = content)
    }
}

@Composable
private fun Heading(text: String, modifier: Modifier = Modifier) {
    Text(text, style = MaterialTheme.typography.titleMedium, modifier = modifier.semantics { heading() })
}

@Composable
private fun Chip(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .background(if (selected) colors.primary else colors.background, CircleShape)
            .selectable(selected, onClick = onClick, role = Role.RadioButton)
            .heightIn(min = TepalSizes.MinTouchTarget)
            .padding(horizontal = TepalEditorSizes.ChipPadding),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium.copy(fontSize = TepalEditorSizes.ChipText),
            color = if (selected) colors.onPrimary else colors.onSurfaceVariant,
            textAlign = TextAlign.Center,
            // A chip that does not fit moves to the next line rather than breaking its word.
            softWrap = false,
        )
    }
}

@Composable
private fun shapeName(shape: CropShape, turned: Boolean): String = when {
    shape == CropShape.Original -> stringResource(R.string.editor_shape_original)
    shape == CropShape.Free -> stringResource(R.string.editor_shape_free)
    turned -> stringResource(R.string.editor_shape_ratio, shape.ratioHeight, shape.ratioWidth)
    else -> stringResource(R.string.editor_shape_ratio, shape.ratioWidth, shape.ratioHeight)
}

@Composable
private fun CropTools(state: EditorState, viewModel: EditorViewModel) {
    val colors = MaterialTheme.colorScheme
    val params = state.params
    FlowRow(
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.Center,
        itemVerticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().heightIn(min = TepalEditorSizes.PanelHeaderHeight),
    ) {
        Heading(stringResource(R.string.editor_crop))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(TepalEditorSizes.ChipGap),
            modifier = Modifier
                .background(colors.background, CircleShape)
                .selectable(false, onClick = viewModel::rotate, role = Role.Button)
                .heightIn(min = TepalSizes.MinTouchTarget)
                .padding(horizontal = TepalEditorSizes.ButtonPadding),
        ) {
            Icon(painterResource(R.drawable.ic_editor_rotate), null, Modifier.size(TepalEditorSizes.ButtonIcon))
            Text(stringResource(R.string.editor_rotate), style = MaterialTheme.typography.labelLarge)
        }
    }
    ChipRow(
        gap = TepalEditorSizes.ChipGap,
        modifier = Modifier.fillMaxWidth().padding(top = TepalEditorSizes.ChipsTop).selectableGroup(),
    ) {
        CropShape.entries.forEach { shape ->
            val selected = shape == params.shape
            Chip(
                text = shapeName(shape, selected && params.shapeTurned),
                selected = selected,
                onClick = { viewModel.pickShape(shape) },
            )
        }
    }
    FlowRow(
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.Center,
        itemVerticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().heightIn(min = TepalSizes.MinTouchTarget),
    ) {
        Text(
            text = stringResource(R.string.editor_shape, shapeName(params.shape, params.shapeTurned)),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurfaceVariant,
        )
        if (params.turns != 0 || !params.crop.isFull) {
            TextButton(onClick = viewModel::resetCrop) {
                Text(stringResource(R.string.editor_reset), color = colors.secondary)
            }
        }
    }
}

private fun AdjustTool.label() = when (this) {
    AdjustTool.Brightness -> R.string.editor_brightness
    AdjustTool.Contrast -> R.string.editor_contrast
    AdjustTool.Warmth -> R.string.editor_warmth
    AdjustTool.Colour -> R.string.editor_colour
}

@OptIn(ExperimentalMaterial3Api::class) // The thumb and track slots.
@Composable
private fun AdjustTools(state: EditorState, viewModel: EditorViewModel) {
    val colors = MaterialTheme.colorScheme
    val tool = state.tool
    val value = state.params.adjustments[tool]
    val name = stringResource(tool.label())
    val reset = stringResource(R.string.editor_reset_named, name)
    FlowRow(
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.Center,
        itemVerticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = TepalEditorSizes.PanelHeaderHeight)
            .pointerInput(tool) { detectTapGestures(onDoubleTap = { viewModel.resetAdjustment(tool) }) },
    ) {
        Heading(name)
        Text(
            text = value.toString(),
            style = MaterialTheme.typography.displayMedium,
            // The slider already says it.
            modifier = Modifier.semantics { contentDescription = "" },
        )
    }
    val range = Adjustments.MIN.toFloat()..Adjustments.MAX.toFloat()
    val slider = rememberSliderState(value.toFloat(), 0, range)
    // Undo, reset and another tool change the value from outside.
    SideEffect { slider.value = value.toFloat() }
    Slider(
        state = slider,
        onValueChange = {
            slider.value = it
            viewModel.setAdjustment(tool, it.roundToInt())
        },
        onValueChangeFinished = viewModel::endChange,
        enabled = state.saving == null,
        thumb = {
            Box(Modifier.size(TepalEditorSizes.SliderThumb).background(colors.tertiary, CircleShape))
        },
        track = {
            val filled = it.coercedValueAsFraction
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(TepalEditorSizes.SliderTrack)
                    .background(colors.outlineVariant, CircleShape),
            ) {
                Box(
                    Modifier
                        .fillMaxWidth(filled)
                        .height(TepalEditorSizes.SliderTrack)
                        .background(colors.tertiary, CircleShape),
                )
            }
        },
        modifier = Modifier
            .heightIn(min = TepalSizes.MinTouchTarget)
            .semantics {
                contentDescription = name
                stateDescription = value.toString()
                customActions = listOf(
                    CustomAccessibilityAction(reset) {
                        viewModel.resetAdjustment(tool)
                        true
                    },
                )
            },
    )
    ChipRow(gap = TepalEditorSizes.ChipGap, modifier = Modifier.fillMaxWidth().selectableGroup()) {
        AdjustTool.entries.forEach {
            Chip(
                text = stringResource(it.label()),
                selected = it == tool,
                onClick = { viewModel.selectTool(it) },
            )
        }
    }
}
