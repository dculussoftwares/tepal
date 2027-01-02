package com.dculus.tepal.feature.clearer

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import com.dculus.tepal.core.ui.TepalClearerSizes
import com.dculus.tepal.core.ui.TepalColors
import com.dculus.tepal.core.ui.TepalTextColors
import kotlin.math.hypot
import kotlin.math.sin

/** For the card in the Tools tab: a small landscape, in coarse squares on the left and clear on the right. */
@Composable
fun ClearerPicture() {
    Canvas(Modifier.fillMaxSize()) {
        val middle = size.width / 2
        landscape(0f, middle, TepalClearerSizes.ArtCoarse.toPx())
        landscape(middle, size.width, TepalClearerSizes.ArtFine.toPx())
        val line = TepalClearerSizes.Line.toPx()
        drawRect(TepalColors.Surface, Offset(middle - line / 2, 0f), Size(line, size.height))
        drawCircle(TepalColors.Surface, TepalClearerSizes.ArtHandle.toPx() / 2, Offset(middle, size.height / 2))
    }
}

private fun DrawScope.landscape(from: Float, to: Float, square: Float) {
    var x = from
    while (x < to) {
        var y = 0f
        while (y < size.height) {
            // A little larger, so that no gaps show between them.
            val side = Size(minOf(square + 1, to - x), square + 1)
            drawRect(colourAt((x + square / 2) / size.height, (y + square / 2) / size.height), Offset(x, y), side)
            y += square
        }
        x += square
    }
}

/** Both numbers are in heights of the picture. */
private fun colourAt(x: Float, y: Float): Color = when {
    y > 0.78f + 0.07f * sin(x * 4f + 1f) -> TepalColors.Ink
    y > 0.56f + 0.13f * sin(x * 3.1f) -> TepalColors.HeroGreen
    hypot(x - 1.12f, y - 0.3f) < 0.17f -> TepalTextColors.Yellow
    else -> TepalColors.SoftGreen
}
