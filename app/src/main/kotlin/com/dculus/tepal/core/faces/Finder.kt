package com.dculus.tepal.core.faces

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import androidx.core.graphics.createBitmap
import androidx.core.graphics.scale
import java.io.Closeable
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.max
import org.tensorflow.lite.Interpreter

/** The face finder model: where in a picture the faces are. One thread at a time. */
internal class Finder(model: ByteBuffer, threads: Int) : Closeable {
    private val interpreter = Interpreter(model, Interpreter.Options().setNumThreads(threads))
    private val input = floats(FINDER_SIZE * FINDER_SIZE * 3)
    private val output = floats(FINDER_ROWS * FINDER_COLUMNS)
    private val answer = FloatArray(FINDER_ROWS * FINDER_COLUMNS)
    private val square = createBitmap(FINDER_SIZE, FINDER_SIZE)
    private val squarePixels = IntArray(FINDER_SIZE * FINDER_SIZE)
    private val squareValues = FloatArray(FINDER_SIZE * FINDER_SIZE * 3)

    fun find(levels: Levels, atLeast: Float): List<FoundFace> {
        val picture = levels.first
        val longest = max(picture.width, picture.height)
        val whole = look(levels, 0, 0, longest, atLeast)
        val smallest = whole.minOfOrNull { it.size * FINDER_SIZE / longest }
            // A face that fills the picture is too large for the finder: step back and look again.
            ?: return look(levels, 0, 0, longest * 2, atLeast)
        // Where there are small faces there are often more that the first look missed.
        if (smallest >= SMALL_IN_FINDER || longest <= FINDER_SIZE * 5 / 4) return whole
        val side = max(FINDER_SIZE, longest / 2)
        return withoutRepeats(whole + inTiles(levels, side, atLeast))
    }

    /**
     * Looks every way there is, whatever it finds first. Slower, and for hiding faces, where a missed one matters more
     * than one too many.
     */
    fun findAll(levels: Levels, atLeast: Float): List<FoundFace> {
        val picture = levels.first
        val longest = max(picture.width, picture.height)
        val found = ArrayList(look(levels, 0, 0, longest, atLeast))
        found += look(levels, 0, 0, longest * 2, atLeast)
        if (longest > FINDER_SIZE * 5 / 4) {
            val half = max(FINDER_SIZE, longest / 2)
            found += inTiles(levels, half, atLeast)
            if (half > FINDER_SIZE * 5 / 4) found += inTiles(levels, FINDER_SIZE, atLeast)
        }
        return withoutRepeats(found)
    }

    private fun inTiles(levels: Levels, side: Int, atLeast: Float): List<FoundFace> =
        tiles(levels.first.width, levels.first.height, side)
            .flatMap { (left, top) -> look(levels, left, top, side, atLeast) }

    /** Looks at the square of [side] pixels from [left], [top], which may reach beyond the picture. */
    private fun look(levels: Levels, left: Int, top: Int, side: Int, atLeast: Float): List<FoundFace> {
        val scale = FINDER_SIZE.toFloat() / side
        draw(levels, Turn(scale, 0f, -left * scale, -top * scale), square)
        square.getPixels(squarePixels, 0, FINDER_SIZE, 0, 0, FINDER_SIZE, FINDER_SIZE)
        var at = 0
        for (pixel in squarePixels) {
            squareValues[at++] = Color.blue(pixel).toFloat()
            squareValues[at++] = Color.green(pixel).toFloat()
            squareValues[at++] = Color.red(pixel).toFloat()
        }
        run(interpreter, input, squareValues, output, answer)
        return facesIn(answer, atLeast).map { it.moved(1 / scale, left.toFloat(), top.toFloat()) }
    }

    override fun close() = interpreter.close()

    private companion object {
        /** Below this many pixels of the finder's picture, it is worth looking closer. */
        const val SMALL_IN_FINDER = 56f
    }
}

internal fun floats(count: Int): FloatBuffer =
    ByteBuffer.allocateDirect(count * Float.SIZE_BYTES).order(ByteOrder.nativeOrder()).asFloatBuffer()

internal fun run(model: Interpreter, input: FloatBuffer, values: FloatArray, output: FloatBuffer, into: FloatArray) {
    input.clear()
    input.put(values)
    input.rewind()
    output.clear()
    model.run(input, output)
    output.rewind()
    output.get(into)
}

private val smooth = Paint(Paint.FILTER_BITMAP_FLAG)

/** Draws the part of the picture that [turn] brings into [into]. */
internal fun draw(levels: Levels, turn: Turn, into: Bitmap) {
    val (bitmap, reduced) = levels.forScale(turn.scale)
    val matrix = Matrix().apply {
        setValues(
            floatArrayOf(
                turn.a * reduced.first, -turn.b * reduced.second, turn.left,
                turn.b * reduced.first, turn.a * reduced.second, turn.top,
                0f, 0f, 1f,
            ),
        )
    }
    into.eraseColor(Color.BLACK)
    Canvas(into).drawBitmap(bitmap, matrix, smooth)
}

/** A picture and its halves. Drawing from a much larger picture would skip pixels and make faces look rough. */
internal class Levels(val first: Bitmap) {
    private val halves = arrayListOf(first)

    /** The bitmap to draw at [scale], and how many pixels of [first] one of its pixels stands for. */
    fun forScale(scale: Float): Pair<Bitmap, Pair<Float, Float>> {
        var level = 0
        var left = scale
        while (left <= 0.5f && halves[level].width > 2 && halves[level].height > 2) {
            left *= 2
            level++
            if (level == halves.size) halves += halves[level - 1].let { it.scale(it.width / 2, it.height / 2) }
        }
        val bitmap = halves[level]
        return bitmap to (first.width.toFloat() / bitmap.width to first.height.toFloat() / bitmap.height)
    }
}
