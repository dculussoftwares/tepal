package com.dculus.tepal.core.clearer

import android.content.Context
import java.io.Closeable
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.channels.FileChannel
import org.tensorflow.lite.Interpreter

/** Enlarges one square of a picture. One thread at a time. */
internal interface TileModel : Closeable {
    /**
     * [picture] is [TILE] x [TILE] x red, green, blue from 0 to 1, and [strength] one number from 0 to 1 for each
     * pixel. [into] gets [TIMES] as many rows and columns, and may hold values a little beyond 0 and 1.
     */
    fun run(picture: FloatArray, strength: FloatArray, into: FloatArray)
}

private const val MODEL = "clearer/clearer.tflite"

/** The model file, mapped and not copied. */
internal fun mapModel(context: Context): ByteBuffer = context.assets.openFd(MODEL).use { part ->
    // The stream only borrows the file, which [part] closes.
    FileInputStream(part.fileDescriptor).channel.map(FileChannel.MapMode.READ_ONLY, part.startOffset, part.declaredLength)
}

/** Made by tools/clearer/convert.py. */
internal class LiteRtTileModel(file: ByteBuffer, threads: Int) : TileModel {
    // LiteRT 2.5.0 runs XNNPACK on one thread whatever it is told. Without it, several threads share one model and its
    // memory (about 190 MB), and are faster from two threads up.
    private val interpreter = Interpreter(file, Interpreter.Options().setNumThreads(threads).setUseXNNPACK(false))
    private val pictureIn = floats(TILE * TILE * 3)
    private val strengthIn = floats(TILE * TILE)
    private val out = floats(TILE * TILE * 3 * TIMES * TIMES)
    private val inputs: Array<Any> = arrayOf(pictureIn, strengthIn)
    private val outputs = mapOf<Int, Any>(0 to out)

    override fun run(picture: FloatArray, strength: FloatArray, into: FloatArray) {
        pictureIn.fill(picture)
        strengthIn.fill(strength)
        out.clear()
        interpreter.runForMultipleInputsOutputs(inputs, outputs)
        out.rewind()
        out.get(into)
    }

    override fun close() = interpreter.close()

    private fun FloatBuffer.fill(values: FloatArray) {
        clear()
        put(values)
        rewind()
    }

    private fun floats(count: Int): FloatBuffer =
        ByteBuffer.allocateDirect(count * Float.SIZE_BYTES).order(ByteOrder.nativeOrder()).asFloatBuffer()
}
