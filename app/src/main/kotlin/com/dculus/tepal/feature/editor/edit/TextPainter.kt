package com.dculus.tepal.feature.editor.edit

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import androidx.core.graphics.withSave
import androidx.core.graphics.withTranslation
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/** Words are laid out once at this letter size and then scaled, so every resolution breaks and spaces them alike. */
private const val LETTER = 100f
private const val WIDEST = 14 * LETTER
private const val SIDE_ROOM = 0.35f * LETTER
private const val END_ROOM = 0.15f * LETTER
private const val CORNER = 0.3f * LETTER
private const val BOX_ALPHA = 200

/**
 * Draws words on a picture. The screen and the saved copy both use it. [typeface] falls back to the system's fonts
 * for letters it does not have, such as Tamil, Arabic and emoji.
 */
class TextPainter(private val typeface: Typeface) {
    private fun layout(item: TextItem): StaticLayout {
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG or Paint.LINEAR_TEXT_FLAG)
        paint.typeface = typeface
        paint.textSize = LETTER
        paint.hinting = Paint.HINTING_OFF
        paint.color = item.colour.argb
        val width = ceil(min(Layout.getDesiredWidth(item.words, paint), WIDEST)).toInt().coerceAtLeast(1)
        return StaticLayout.Builder.obtain(item.words, 0, item.words.length, paint, width)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setTextDirection(TextDirectionHeuristics.FIRSTSTRONG_LTR)
            .build()
    }

    /** Draws on a canvas whose coordinates are the pixels of the upright [width] x [height] photo. */
    fun draw(canvas: Canvas, items: List<TextItem>, width: Int, height: Int) {
        items.forEach { item ->
            val layout = layout(item)
            val scale = item.size * min(width, height) / LETTER
            canvas.withTranslation(item.x * width, item.y * height) {
                rotate(item.angle)
                scale(scale, scale)
                if (item.background) {
                    val halfWidth = layout.width / 2f + SIDE_ROOM
                    val halfHeight = layout.height / 2f + END_ROOM
                    drawRoundRect(RectF(-halfWidth, -halfHeight, halfWidth, halfHeight), CORNER, CORNER, box(item))
                }
                translate(-layout.width / 2f, -layout.height / 2f)
                layout.draw(this)
            }
        }
    }

    /** Black behind light words, white behind dark ones. */
    private fun box(item: TextItem) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        val light = Color.luminance(item.colour.argb) > 0.3f
        color = if (light) TextColour.Black.argb else TextColour.White.argb
        alpha = BOX_ALPHA
    }

    /** Half the width and height of the words and their room, before turning, in pixels of the upright photo. */
    fun halfSize(item: TextItem, width: Int, height: Int): Pair<Float, Float> {
        val layout = layout(item)
        val scale = item.size * min(width, height) / LETTER
        return (layout.width / 2f + SIDE_ROOM) * scale to (layout.height / 2f + END_ROOM) * scale
    }

    /** The topmost item within [slack] pixels of the point ([px], [py]) of the upright photo. */
    fun at(items: List<TextItem>, px: Float, py: Float, width: Int, height: Int, slack: Float): TextItem? =
        items.lastOrNull { item ->
            val (halfWidth, halfHeight) = halfSize(item, width, height)
            val radians = Math.toRadians(-item.angle.toDouble())
            val dx = px - item.x * width
            val dy = py - item.y * height
            val across = dx * cos(radians) - dy * sin(radians)
            val down = dx * sin(radians) + dy * cos(radians)
            Math.abs(across) <= halfWidth + slack && Math.abs(down) <= halfHeight + slack
        }
}

/**
 * The edited picture as the screen shows it, from a small upright [preview] onto a canvas in the pixels of that
 * picture after the person's turns. Cropping is left to the caller. [paint] carries the colours.
 */
fun drawEdited(canvas: Canvas, preview: Bitmap, params: EditParams, paint: Paint, painter: TextPainter) {
    val turn = Orientation(turns = params.turns).matrix(preview.width, preview.height)
    canvas.drawBitmap(preview, turn, paint)
    if (params.texts.isEmpty()) return
    canvas.withSave {
        concat(turn)
        painter.draw(this, params.texts, preview.width, preview.height)
    }
}
