package com.dculus.tepal.feature.editor

import android.graphics.Bitmap
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.core.graphics.scale
import androidx.core.graphics.withSave
import com.dculus.tepal.R
import com.dculus.tepal.core.ui.TepalEditorSizes
import com.dculus.tepal.core.ui.TepalRadii
import com.dculus.tepal.core.ui.TepalSizes
import com.dculus.tepal.feature.editor.edit.EditParams
import com.dculus.tepal.feature.editor.edit.Filter
import com.dculus.tepal.feature.editor.edit.Orientation
import com.dculus.tepal.feature.editor.edit.TextPainter
import com.dculus.tepal.feature.editor.edit.drawEdited
import kotlin.math.max
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private fun Filter.label() = when (this) {
    Filter.None -> R.string.editor_filter_none
    Filter.Vivid -> R.string.editor_filter_vivid
    Filter.Warm -> R.string.editor_filter_warm
    Filter.Cool -> R.string.editor_filter_cool
    Filter.Soft -> R.string.editor_filter_soft
    Filter.Fade -> R.string.editor_filter_fade
    Filter.Mono -> R.string.editor_filter_mono
    Filter.Silver -> R.string.editor_filter_silver
    Filter.Noir -> R.string.editor_filter_noir
    Filter.Sepia -> R.string.editor_filter_sepia
}

private fun smaller(source: Bitmap): Bitmap {
    val share = TepalEditorSizes.FILTER_SOURCE_PIXELS / max(source.width, source.height).toFloat()
    if (share >= 1f) return source
    return source.scale(max(1, (source.width * share).toInt()), max(1, (source.height * share).toInt()))
}

@Composable
internal fun FilterTools(state: EditorState, viewModel: EditorViewModel) {
    val preview = state.photo?.preview ?: return
    val params = state.params
    val small by produceState<Bitmap?>(null, preview) { value = withContext(Dispatchers.Default) { smaller(preview) } }

    if (params.filter == Filter.None) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().heightIn(min = TepalEditorSizes.PanelHeaderHeight),
        ) {
            Heading(stringResource(R.string.editor_filters))
        }
    }
    Row(
        horizontalArrangement = Arrangement.spacedBy(TepalEditorSizes.ChipGap),
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).selectableGroup(),
    ) {
        Filter.entries.forEach { filter ->
            // Each tile shows its look at full strength, over the crop and sliders as they are.
            val shown = params.copy(filter = filter, strength = Filter.MAX_STRENGTH, texts = emptyList())
            FilterTile(filter, small, shown, filter == params.filter) { viewModel.pickFilter(filter) }
        }
    }
    if (params.filter != Filter.None) {
        ValueSlider(
            name = stringResource(R.string.editor_filter_strength),
            value = params.strength,
            range = 0..Filter.MAX_STRENGTH,
            enabled = state.saving == null,
            key = params.filter,
            onChange = viewModel::setStrength,
            onChangeFinished = viewModel::endChange,
            onReset = viewModel::resetStrength,
        )
    }
}

@Composable
private fun FilterTile(filter: Filter, source: Bitmap?, params: EditParams, selected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(TepalRadii.PhotoTile)
    val resources = LocalResources.current
    val painter = remember(resources) { TextPainter(resources.getFont(R.font.jakarta_bold)) }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(TepalSizes.Space4),
        modifier = Modifier
            .widthIn(min = TepalEditorSizes.FilterTile)
            .selectable(selected, onClick = onClick, role = Role.RadioButton),
    ) {
        Canvas(
            Modifier
                .size(TepalEditorSizes.FilterTile)
                .border(TepalEditorSizes.FilterRing, if (selected) colors.tertiary else Color.Transparent, shape)
                .clip(shape),
        ) {
            if (source == null) return@Canvas
            val (width, height) = Orientation(turns = params.turns).size(source.width, source.height)
            val kept = params.crop.toPixels(width, height)
            // The middle of the kept picture fills the square tile.
            val zoom = max(size.width / kept.width(), size.height / kept.height())
            val paint = Paint(Paint.FILTER_BITMAP_FLAG)
            params.colorMatrix()?.let { paint.colorFilter = ColorMatrixColorFilter(it) }
            drawIntoCanvas {
                it.nativeCanvas.withSave {
                    translate(size.width / 2, size.height / 2)
                    scale(zoom, zoom)
                    translate(-kept.exactCenterX(), -kept.exactCenterY())
                    drawEdited(this, source, params, paint, painter)
                }
            }
        }
        Text(
            text = stringResource(filter.label()),
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) colors.onSurface else colors.onSurfaceVariant,
        )
    }
}
