package com.dculus.tepal.core.text

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Shader
import androidx.core.graphics.createBitmap
import androidx.core.graphics.scale
import com.dculus.tepal.core.media.MediaItem
import java.io.Closeable
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.ceil
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt
import org.tensorflow.lite.Interpreter

/** The models, mapped into memory, and the letters each reader knows. */
internal class TextModels(val finder: ByteBuffer, val readers: Map<Script, Pair<ByteBuffer, List<String>>>)

/** The list of letters in the order of a reader's answer: first none, then those of the file, last a space. */
internal fun lettersIn(file: ByteBuffer): List<String> {
    val bytes = ByteArray(file.remaining())
    file.duplicate().get(bytes)
    return listOf("") + String(bytes, Charsets.UTF_8).removeSuffix("\n").split("\n") + " "
}

/** Reads one photo with LiteRT. Holds a lot of memory until it is closed. One thread. */
internal class PhotoTextReader(
    private val resolver: ContentResolver,
    private val models: TextModels,
    private val threads: Int,
) : Closeable {
    // XNNPACK stays on one thread in LiteRT 2.5.0, so the plain kernels are the faster choice for this one.
    private val finder = Interpreter(models.finder, Interpreter.Options().setNumThreads(threads).setUseXNNPACK(false))
    private val readers = HashMap<Script, LineReader>()

    /** Null when the photo cannot be opened. May throw what [check] throws, and [OutOfMemoryError]. */
    fun read(item: MediaItem, check: () -> Unit): PhotoText? {
        val picture = try {
            decode(item)
        } catch (_: Exception) {
            // Gone, damaged, or of a kind Android cannot open. Which photo it was is nobody's business, not even the log's.
            return null
        }
        try {
            check()
            val page = Bitmaps(picture)
            val across = 1f / picture.width
            val down = 1f / picture.height
            return PhotoText(
                PageReader(page, check).read().map { row ->
                    row.map { TextLine(it.text, it.quad.scaled(across, down), it.confidence) }
                },
            )
        } finally {
            picture.recycle()
        }
    }

    /** Android turns the picture upright itself. */
    private fun decode(item: MediaItem): Bitmap =
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver, item.uri)) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val size = info.size
            val scale = sqrt(MOST_PIXELS / (size.width.toFloat() * size.height))
            if (scale < 1) {
                decoder.setTargetSize(
                    (size.width * scale).roundToInt().coerceAtLeast(1),
                    (size.height * scale).roundToInt().coerceAtLeast(1),
                )
            }
        }

    private inner class Bitmaps(private val picture: Bitmap) : Page {
        override val width = picture.width
        override val height = picture.height

        private val halves = arrayListOf(picture)
        private val square = createBitmap(FINDER_SIZE, FINDER_SIZE)
        private val pixels = IntArray(FINDER_SIZE * FINDER_SIZE)
        private val input = floats(FINDER_SIZE * FINDER_SIZE * 3)
        private val output = floats(FINDER_SIZE * FINDER_SIZE)
        private val answer = FloatArray(FINDER_SIZE * FINDER_SIZE)

        override fun look(left: Float, top: Float, side: Float): FloatArray {
            val scale = FINDER_SIZE / side
            square.eraseColor(Color.BLACK)
            val matrix = Matrix().apply {
                setTranslate(-left, -top)
                postScale(scale, scale)
            }
            val (bitmap, toBitmap) = level(scale)
            Canvas(square).drawBitmap(bitmap, toBitmap.apply { postConcat(matrix) }, Paint(Paint.FILTER_BITMAP_FLAG))
            square.getPixels(pixels, 0, FINDER_SIZE, 0, 0, FINDER_SIZE, FINDER_SIZE)
            input.clear()
            for (pixel in pixels) {
                // Blue first, with the numbers the finder was taught with.
                input.put((Color.blue(pixel) / 255f - 0.485f) / 0.229f)
                input.put((Color.green(pixel) / 255f - 0.456f) / 0.224f)
                input.put((Color.red(pixel) / 255f - 0.406f) / 0.225f)
            }
            input.rewind()
            output.clear()
            finder.run(input, output)
            output.rewind()
            output.get(answer)
            return answer
        }

        override fun read(line: Quad, script: Script): Reading {
            val scale = LINE_HEIGHT / line.height
            val width = (line.length * scale).roundToInt().coerceIn(LINE_HEIGHT / 3, LONGEST_LINE)
            val strip = createBitmap(width, LINE_HEIGHT)
            val (bitmap, toBitmap) = level(scale)
            val matrix = Matrix().apply {
                setPolyToPoly(
                    with(line) { floatArrayOf(topLeft.x, topLeft.y, topRight.x, topRight.y, bottomLeft.x, bottomLeft.y) }, 0,
                    floatArrayOf(0f, 0f, width.toFloat(), 0f, 0f, LINE_HEIGHT.toFloat()), 0, 3,
                )
            }
            // Beyond the edge of the photo its last pixels go on, because a black bar there would be read as a letter.
            val paint = Paint(Paint.FILTER_BITMAP_FLAG).apply {
                shader = BitmapShader(bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
                    setLocalMatrix(toBitmap.apply { postConcat(matrix) })
                }
            }
            Canvas(strip).drawPaint(paint)
            val reader = readers.getOrPut(script) {
                val (model, letters) = models.readers.getValue(script)
                LineReader(model, letters, threads)
            }
            return reader.read(strip).also { strip.recycle() }
        }

        /**
         * The bitmap to draw at [scale] and where its pixels belong in the picture. Drawing from a much larger picture
         * would skip pixels and break up thin letters, so there are halves of it, made when needed.
         */
        private fun level(scale: Float): Pair<Bitmap, Matrix> {
            var level = 0
            var left = scale
            while (left <= 0.5f && halves[level].width > 2 && halves[level].height > 2) {
                left *= 2
                level++
                if (level == halves.size) halves += halves[level - 1].let { it.scale(it.width / 2, it.height / 2) }
            }
            val bitmap = halves[level]
            return bitmap to Matrix().apply {
                setScale(picture.width.toFloat() / bitmap.width, picture.height.toFloat() / bitmap.height)
            }
        }
    }

    override fun close() {
        finder.close()
        readers.values.forEach(LineReader::close)
        readers.clear()
    }

    private class LineReader(model: ByteBuffer, private val letters: List<String>, threads: Int) : Closeable {
        private val interpreter = Interpreter(model, Interpreter.Options().setNumThreads(threads))
        private var width = 0
        private var input = floats(0)
        private var output = floats(0)
        private var steps = 0

        fun read(strip: Bitmap): Reading {
            // In steps, because each new width costs the interpreter a new plan of its memory.
            val needed = (ceil(strip.width / WIDTH_STEP.toFloat()).toInt() * WIDTH_STEP).coerceAtLeast(SHORTEST_INPUT)
            if (needed != width) {
                interpreter.resizeInput(0, intArrayOf(1, LINE_HEIGHT, needed, 3))
                interpreter.allocateTensors()
                width = needed
                input = floats(LINE_HEIGHT * needed * 3)
                steps = interpreter.getOutputTensor(0).shape()[1]
                output = floats(steps * letters.size)
            }
            val pixels = IntArray(strip.width * LINE_HEIGHT)
            strip.getPixels(pixels, 0, strip.width, 0, 0, strip.width, LINE_HEIGHT)
            input.clear()
            for (y in 0 until LINE_HEIGHT) {
                for (x in 0 until width) {
                    if (x < strip.width) {
                        val pixel = pixels[y * strip.width + x]
                        input.put(Color.blue(pixel) / 127.5f - 1)
                        input.put(Color.green(pixel) / 127.5f - 1)
                        input.put(Color.red(pixel) / 127.5f - 1)
                    } else {
                        repeat(3) { input.put(0f) }
                    }
                }
            }
            input.rewind()
            output.clear()
            interpreter.run(input, output)
            output.rewind()
            val answer = FloatArray(steps * letters.size)
            output.get(answer)
            return spell(answer, steps, letters)
        }

        override fun close() = interpreter.close()
    }

    private companion object {
        fun floats(count: Int): FloatBuffer =
            ByteBuffer.allocateDirect(count * Float.SIZE_BYTES).order(ByteOrder.nativeOrder()).asFloatBuffer()

        /** Memory for the picture: 33 MB, and a third of that for its halves. */
        const val MOST_PIXELS = 8_300_000f

        /** What the readers were made for. */
        const val LINE_HEIGHT = 48
        const val SHORTEST_INPUT = 320
        const val WIDTH_STEP = 160

        /** Longer lines are pressed together. This is about 100 letters. */
        const val LONGEST_LINE = 1920
    }
}
