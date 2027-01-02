package com.dculus.tepal.core.clearer

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorSpace
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import androidx.core.graphics.createBitmap
import java.nio.ByteBuffer
import java.util.concurrent.atomic.AtomicInteger

/**
 * In place of the model: copies each pixel four times and mixes in what lies up to 20 pixels to its left and above, so
 * that a tile cut wrongly, or used right up to its edge, shows.
 */
internal class FakeModel : TileModel {
    override fun run(picture: FloatArray, strength: FloatArray, into: FloatArray) {
        running.incrementAndGet().let { now -> most.updateAndGet { maxOf(it, now) } }
        runs.incrementAndGet()
        onRun()
        val side = TILE * TIMES
        for (y in 0 until side) for (x in 0 until side) for (colour in 0..2) {
            fun value(px: Int, py: Int) = if (px < 0 || py < 0) 5f else picture[(py * TILE + px) * 3 + colour]
            into[(y * side + x) * 3 + colour] =
                value(x / 2, y / 2) * 0.5f + value(x / 2 - 20, y / 2) * 0.25f + value(x / 2, y / 2 - 20) * 0.25f
        }
        running.decrementAndGet()
    }

    override fun close() {
        closed.incrementAndGet()
    }

    companion object {
        val runs = AtomicInteger()
        val running = AtomicInteger()
        val most = AtomicInteger()
        val opened = AtomicInteger()
        val closed = AtomicInteger()
        var onRun: () -> Unit = {}

        fun open(): TileModel = FakeModel().also { opened.incrementAndGet() }

        fun reset() {
            listOf(runs, running, most, opened, closed).forEach { it.set(0) }
            onRun = {}
            // Robolectric's native code looks up classes at the first use, and aborts when that is on a pool thread.
            createBitmap(1, 1).copyPixelsToBuffer(ByteBuffer.allocate(4))
        }
    }
}

/** Every place looks different, and there are hard edges. */
internal fun scene(width: Int, height: Int, space: ColorSpace.Named = ColorSpace.Named.SRGB): Bitmap {
    val bitmap = createBitmap(width, height, Bitmap.Config.ARGB_8888, false, ColorSpace.get(space))
    val canvas = Canvas(bitmap)
    val paint = Paint()
    paint.shader = LinearGradient(
        0f, 0f, width.toFloat(), height.toFloat(), intArrayOf(Color.RED, Color.YELLOW, Color.BLUE, Color.GREEN), null,
        Shader.TileMode.CLAMP,
    )
    canvas.drawPaint(paint)
    paint.shader = null
    for (at in 0 until maxOf(width, height) step 37) {
        paint.color = if (at % 2 == 0) Color.WHITE else Color.BLACK
        canvas.drawRect(at.toFloat(), 0f, at + 5f, height.toFloat(), paint)
        canvas.drawRect(0f, at + 11f, width.toFloat(), at + 14f, paint)
    }
    return bitmap
}
