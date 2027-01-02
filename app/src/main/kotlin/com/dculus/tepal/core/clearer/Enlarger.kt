package com.dculus.tepal.core.clearer

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.ColorSpace
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Shader
import androidx.core.graphics.createBitmap
import java.io.Closeable
import java.nio.ByteBuffer
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/** How far it is. [tileMillis] is what one tile usually takes, and 0 as long as that is not known. */
internal class TilesDone(val done: Int, val total: Int, val tileMillis: Long)

/**
 * Makes pictures twice as wide and high, a tile at a time. The colours stay in the photo's own colour space. Cancelling
 * takes effect between tiles, and then nothing is left open.
 */
internal class Enlarger(
    private val open: () -> TileModel,
    private val work: CoroutineDispatcher,
    private val now: () -> Long,
) {
    /**
     * The [area] of [photo], which is opaque and ARGB_8888.
     *
     * @param faces in pixels of [photo], or null when they could not be looked for.
     * @param cool waits while the phone is too hot.
     */
    suspend fun enlarge(
        photo: Bitmap,
        area: Rect,
        faces: List<FaceArea>?,
        cool: suspend () -> Unit = {},
        onTile: (TilesDone) -> Unit = {},
    ): Bitmap = withContext(work) {
        val space = photo.colorSpace ?: ColorSpace.get(ColorSpace.Named.SRGB)
        val tiles = tilesFor(area.width(), area.height())
        val result = createBitmap(
            area.width() * TIMES, area.height() * TIMES, Bitmap.Config.ARGB_8888, hasAlpha = false, colorSpace = space,
        )
        result.density = Bitmap.DENSITY_NONE
        val canvas = Canvas(result)
        val times = ArrayList<Long>()
        Desk(open(), photo, space, area, faces).use { desk ->
            for (tile in tiles) {
                ensureActive()
                cool()
                val started = now()
                val made = desk.make(tile)
                canvas.drawBitmap(made, tile.left * TIMES.toFloat(), tile.top * TIMES.toFloat(), null)
                times += now() - started
                onTile(TilesDone(times.size, tiles.size, times.sorted()[times.size / 2]))
            }
        }
        result
    }

    /** The model with the memory it needs for one tile. */
    private class Desk(
        private val model: TileModel,
        photo: Bitmap,
        space: ColorSpace,
        private val area: Rect,
        private val faces: List<FaceArea>?,
    ) : Closeable {
        private val square = createBitmap(TILE, TILE, Bitmap.Config.ARGB_8888, hasAlpha = false, colorSpace = space)
        private val squareBytes = ByteBuffer.allocate(TILE * TILE * 4)
        // Beyond the edge of the photo its last pixels are repeated.
        private val shader = BitmapShader(photo, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        private val paint = Paint().apply { isFilterBitmap = false }
        private val move = Matrix()
        private val picture = FloatArray(TILE * TILE * 3)
        private val strength = FloatArray(TILE * TILE)
        private val large = FloatArray(picture.size * TIMES * TIMES)
        private val kept = ByteBuffer.allocate(KEPT * KEPT * 4)
        private val done = createBitmap(KEPT, KEPT, Bitmap.Config.ARGB_8888, hasAlpha = true, colorSpace = space)
            .apply { density = Bitmap.DENSITY_NONE }

        /** The same bitmap each time. */
        fun make(tile: Tile): Bitmap {
            val left = area.left + tile.left - MARGIN
            val top = area.top + tile.top - MARGIN
            move.setTranslate(-left.toFloat(), -top.toFloat())
            shader.setLocalMatrix(move)
            paint.shader = shader
            Canvas(square).drawPaint(paint)
            squareBytes.clear()
            square.copyPixelsToBuffer(squareBytes)
            val bytes = squareBytes.array()
            for (pixel in 0 until TILE * TILE) {
                for (colour in 0..2) picture[pixel * 3 + colour] = (bytes[pixel * 4 + colour].toInt() and 0xFF) / 255f
            }
            strengths(faces, left, top, strength)
            model.run(picture, strength, large)

            val out = kept.array()
            var at = 0
            for (row in 0 until KEPT) {
                val down = fade(row, tile.top)
                var from = ((row + MARGIN * TIMES) * TILE * TIMES + MARGIN * TIMES) * 3
                for (column in 0 until KEPT) {
                    val cover = down * fade(column, tile.left)
                    // Android wants colours that are already multiplied with how much they cover.
                    repeat(3) { out[at++] = (large[from++].coerceIn(0f, 1f) * cover * 255f).roundToInt().toByte() }
                    out[at++] = (cover * 255f).roundToInt().toByte()
                }
            }
            kept.clear()
            return done.apply { copyPixelsFromBuffer(kept) }
        }

        /** Grows from 0 to 1 over the part that lies on an earlier tile. */
        private fun fade(at: Int, start: Int): Float =
            if (start == 0 || at >= FADE * TIMES) 1f else (at + 0.5f) / (FADE * TIMES)

        override fun close() = model.close()
    }

    private companion object {
        const val KEPT = CORE * TIMES
    }
}
