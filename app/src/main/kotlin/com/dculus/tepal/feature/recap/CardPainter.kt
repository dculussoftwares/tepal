package com.dculus.tepal.feature.recap

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.createBitmap
import androidx.core.graphics.withSave
import com.dculus.tepal.R
import com.dculus.tepal.core.ui.TepalColors
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** The saved picture, 9:16. */
internal const val PICTURE_WIDTH = 1080
internal const val PICTURE_HEIGHT = 1920

// The card is drawn in the design's own units, whatever size it is shown or saved at.
internal const val CARD_WIDTH = 326f
private const val CARD_HEIGHT = CARD_WIDTH * PICTURE_HEIGHT / PICTURE_WIDTH

internal const val TOP_HEIGHT = 214f
internal const val TOP_GAP = 3f
internal const val FACE = 50f
internal const val LINE_PICTURE = 60f
internal const val GRID_WIDTH = 278f
internal const val GRID_TALL = 250f
internal const val GRID_GAP = 3f

private const val SIDE = 24f
private const val TEXT_WIDTH = CARD_WIDTH - 2 * SIDE
private const val FACE_RING = 3f
private const val FACE_STEP = 38f
private const val LINE_GAP = 14f
private const val LINE_CORNER = 14f
private const val STAT_GAP = 12f
private const val STAT_GAP_WIDEST = 40f

/** Draws one card. The screen and the saved picture both use it, so what is seen is what is shared. */
internal class CardPainter(private val bold: Typeface, private val light: Typeface, private val medium: Typeface) {
    constructor(context: Context) : this(
        font(context, R.font.jakarta_bold),
        font(context, R.font.jakarta_extralight),
        font(context, R.font.jakarta_medium),
    )

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

    /** The card as a new picture of [PICTURE_WIDTH] x [PICTURE_HEIGHT]. */
    fun render(card: Card, bitmaps: Map<Picture, Bitmap>): Bitmap {
        val picture = createBitmap(PICTURE_WIDTH, PICTURE_HEIGHT)
        draw(Canvas(picture), PICTURE_WIDTH.toFloat(), card, bitmaps)
        return picture
    }

    /** Fills a canvas [width] pixels wide and 16/9 of that high. A picture that is missing leaves a dark space. */
    fun draw(canvas: Canvas, width: Float, card: Card, bitmaps: Map<Picture, Bitmap>) {
        canvas.withSave {
            scale(width / CARD_WIDTH, width / CARD_WIDTH)
            fill.color = TepalColors.ActionGreen.toArgb()
            drawRect(0f, 0f, CARD_WIDTH, CARD_HEIGHT, fill)
            var y = if (card.top.isEmpty()) 24f else drawTop(this, card.top, bitmaps) + 14f
            y = words(this, card.title, SIDE, y, 20f, 26f, bold)
            card.big?.let {
                val letters = if (card.kind == CardKind.BusiestMonth) 56f else 84f
                y = words(this, it, SIDE, y, letters, 90f, light)
            }
            card.bigLabel?.let { y = words(this, it, SIDE, y, 16f, 20f, bold) + 14f }
            if (card.stats.isNotEmpty()) {
                drawStats(this, card.stats, y)
                y += 58f + 16f
            }
            card.faces.forEachIndexed { i, face ->
                val x = SIDE + i * FACE_STEP
                fill.color = TepalColors.ActionGreen.toArgb()
                drawCircle(x + FACE / 2, y + FACE / 2, FACE / 2, fill)
                drawRound(this, bitmaps[face], RectF(x + FACE_RING, y + FACE_RING, x + FACE - FACE_RING, y + FACE - FACE_RING))
            }
            drawLines(this, card, y + 10f, bitmaps)
            drawGrid(this, card.grid, y, bitmaps)
            card.note?.let { words(this, it, SIDE, CARD_HEIGHT - 52f, 11f, 16f, medium) }
            card.madeWith?.let {
                val paint = text(13f, bold)
                drawText(it, CARD_WIDTH - SIDE - paint.measureText(it), CARD_HEIGHT - 24f, paint)
            }
        }
    }

    private fun drawTop(canvas: Canvas, top: List<Picture>, bitmaps: Map<Picture, Bitmap>): Float {
        top.forEachIndexed { i, picture ->
            val x = if (i == 0) 0f else CARD_WIDTH - picture.width
            val y = if (i == 2) TOP_HEIGHT - picture.height else 0f
            drawCropped(canvas, bitmaps[picture], RectF(x, y, x + picture.width, y + picture.height))
        }
        return TOP_HEIGHT
    }

    /** Beside each other, each as wide as its words need, and all smaller when they do not fit. */
    private fun drawStats(canvas: Canvas, stats: List<Pair<String, String>>, y: Float) {
        val wide = stats.map { (number, label) ->
            max(text(34f, light).measureText(number), text(13f, bold).measureText(label))
        }
        val gaps = STAT_GAP * (stats.size - 1)
        val scale = min(1f, (TEXT_WIDTH - gaps) / wide.sum())
        val gap = if (stats.size < 2) 0f else min((TEXT_WIDTH - wide.sum() * scale) / (stats.size - 1), STAT_GAP_WIDEST)
        var x = SIDE
        stats.forEachIndexed { i, (number, label) ->
            // A point to spare, so that rounding never ends a word in dots.
            val room = wide[i] * scale + 1f
            words(canvas, number, x, y, 34f * scale, 40f, light, room)
            words(canvas, label, x, y + 40f, 13f * scale, 18f, bold, room)
            x += wide[i] * scale + gap
        }
    }

    private fun drawLines(canvas: Canvas, card: Card, top: Float, bitmaps: Map<Picture, Bitmap>) {
        var y = top
        for (line in card.lines) {
            val picture = line.picture
            if (picture != null) {
                val space = RectF(SIDE, y, SIDE + LINE_PICTURE, y + LINE_PICTURE)
                if (picture.source is Source.Face) {
                    drawRound(canvas, bitmaps[picture], space)
                } else {
                    val corners = Path().apply { addRoundRect(space, LINE_CORNER, LINE_CORNER, Path.Direction.CW) }
                    canvas.withSave {
                        clipPath(corners)
                        drawCropped(this, bitmaps[picture], space)
                    }
                }
            }
            val x = SIDE + LINE_PICTURE + 14f
            val room = CARD_WIDTH - SIDE - x
            words(canvas, line.title, x, y + 9f, 17f, 22f, bold, room)
            words(canvas, line.detail, x, y + 32f, 13f, 18f, medium, room)
            y += LINE_PICTURE + LINE_GAP
        }
    }

    private fun drawGrid(canvas: Canvas, grid: List<Picture>, top: Float, bitmaps: Map<Picture, Bitmap>) {
        var x = SIDE
        var y = top
        for (picture in grid) {
            if (x + picture.width > SIDE + GRID_WIDTH + 1f) {
                x = SIDE
                y += picture.height + GRID_GAP
            }
            drawCropped(canvas, bitmaps[picture], RectF(x, y, x + picture.width, y + picture.height))
            x += picture.width + GRID_GAP
        }
    }

    /** The middle of [bitmap] that has the shape of [space]. */
    private fun drawCropped(canvas: Canvas, bitmap: Bitmap?, space: RectF) {
        if (bitmap == null) {
            fill.color = TepalColors.HeroTrack.toArgb()
            canvas.drawRect(space, fill)
            return
        }
        val scale = max(space.width() / bitmap.width, space.height() / bitmap.height)
        val width = (space.width() / scale).roundToInt().coerceIn(1, bitmap.width)
        val height = (space.height() / scale).roundToInt().coerceIn(1, bitmap.height)
        val left = (bitmap.width - width) / 2
        val top = (bitmap.height - height) / 2
        canvas.drawBitmap(bitmap, Rect(left, top, left + width, top + height), space, bitmapPaint)
    }

    private fun drawRound(canvas: Canvas, bitmap: Bitmap?, space: RectF) {
        canvas.withSave {
            clipPath(Path().apply { addOval(space, Path.Direction.CW) })
            drawCropped(this, bitmap, space)
        }
    }

    private fun text(size: Float, face: Typeface) = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.LINEAR_TEXT_FLAG).apply {
        typeface = face
        textSize = size
        color = TepalColors.OnDark.toArgb()
    }

    /**
     * One line of words in a space [line] high from [top]. Too wide a line gets smaller letters, and a very long name
     * ends in dots. Returns where the next line starts.
     */
    private fun words(
        canvas: Canvas,
        words: String,
        x: Float,
        top: Float,
        size: Float,
        line: Float,
        face: Typeface,
        room: Float = TEXT_WIDTH,
    ): Float {
        val paint = text(size, face)
        val wide = paint.measureText(words)
        if (wide > room) paint.textSize = size * max(room / wide, SMALLEST)
        val shown = TextUtils.ellipsize(words, paint, room, TextUtils.TruncateAt.END).toString()
        val metrics = paint.fontMetrics
        canvas.drawText(shown, x, top + (line - metrics.ascent - metrics.descent) / 2, paint)
        return top + line
    }

    private companion object {
        const val SMALLEST = 0.7f

        fun font(context: Context, id: Int): Typeface = ResourcesCompat.getFont(context, id) ?: Typeface.DEFAULT
    }
}
