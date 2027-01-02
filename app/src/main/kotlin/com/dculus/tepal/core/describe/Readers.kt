package com.dculus.tepal.core.describe

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.ColorSpace
import android.graphics.ImageDecoder
import com.dculus.tepal.core.media.MediaItem
import com.dculus.tepal.core.models.ModelPack
import java.io.Closeable
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import org.tensorflow.lite.Interpreter

internal const val SEE = "describe/see.tflite"
internal const val READ = "describe/read.tflite"
internal const val PIECES = "describe/pieces.txt"
internal const val LIMITS = "describe/limits.bin"

/** What became of trying to read a photo. */
internal sealed interface Seen {
    class Meaning(val numbers: ByteArray) : Seen

    /** The file is damaged or of a kind Android does not know: it stays so until it is changed. */
    data object Damaged : Seen

    /** It would not open now, which may be different later. */
    data object NotOpened : Seen
}

/** Looks at photos. Holds a lot of memory until it is closed. One thread at a time. */
internal interface PhotoReader : Closeable {
    fun read(item: MediaItem): Seen
}

/** Reads words. Holds a lot of memory until it is closed. One thread at a time. */
internal interface WordReader : Closeable {
    fun read(words: String): Wanted
}

internal class LiteRtPhotoReader(private val resolver: ContentResolver, model: ByteBuffer) : PhotoReader {
    // LiteRT 2.5.0 runs XNNPACK on one thread whatever it is told, and without XNNPACK this model takes many times longer.
    private val lite = Interpreter(model, Interpreter.Options().setNumThreads(1))
    private val input = ByteBuffer.allocateDirect(SIDE * SIDE * 3 * Float.SIZE_BYTES).order(ByteOrder.nativeOrder()).asFloatBuffer()
    private val output = floats()

    override fun read(item: MediaItem): Seen = try {
        Seen.Meaning(packed(meaning(decode(item))))
    } catch (e: ImageDecoder.DecodeException) {
        // Which photo it was is nobody's business, not even the log's.
        if (e.error == ImageDecoder.DecodeException.SOURCE_EXCEPTION) Seen.NotOpened else Seen.Damaged
    } catch (_: Exception) {
        Seen.NotOpened
    } catch (_: OutOfMemoryError) {
        Seen.NotOpened
    }

    private fun meaning(picture: Bitmap): FloatArray {
        val pixels = IntArray(picture.width * picture.height)
        picture.getPixels(pixels, 0, picture.width, 0, 0, picture.width, picture.height)
        input.clear()
        input.put(pressed(pixels, picture.width, picture.height, SIDE))
        picture.recycle()
        return lite.answer(input.rewind(), output)
    }

    /** Large enough that making it smaller here decides how it looks, and small enough for memory. */
    private fun decode(item: MediaItem): Bitmap =
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver, item.uri)) { decoder, info, _ ->
            val (width, height) = info.size.width to info.size.height
            var sample = max(1, min(width, height) / (SIDE * 2))
            while (width.toLong() * height / (sample.toLong() * sample) > MOST_PIXELS) sample++
            decoder.setTargetSampleSize(sample)
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            decoder.setTargetColorSpace(ColorSpace.get(ColorSpace.Named.SRGB))
        }

    override fun close() = lite.close()

    private companion object {
        const val SIDE = 384

        /** 16 MB. */
        const val MOST_PIXELS = 4_000_000L
    }
}

internal class LiteRtWordReader(model: ByteBuffer, private val pieces: Pieces, private val limits: Limits) : WordReader {
    private val lite = Interpreter(model, Interpreter.Options().setNumThreads(1))
    private val input = ByteBuffer.allocateDirect(Pieces.LENGTH * Int.SIZE_BYTES).order(ByteOrder.nativeOrder()).asIntBuffer()
    private val output = floats()

    override fun read(words: String): Wanted {
        input.clear()
        input.put(pieces.of(words))
        val meaning = lite.answer(input.rewind(), output)
        return Wanted(meaning, limits.of(meaning))
    }

    override fun close() = lite.close()
}

internal fun photoReader(resolver: ContentResolver, pack: ModelPack): PhotoReader? =
    pack.open(SEE)?.let { LiteRtPhotoReader(resolver, it) }

internal fun wordReader(pack: ModelPack): WordReader? {
    val model = pack.open(READ) ?: return null
    val pieces = pack.open(PIECES) ?: return null
    val limits = pack.open(LIMITS) ?: return null
    return LiteRtWordReader(model, Pieces.from(pieces), Limits.from(limits))
}

private fun floats(): FloatBuffer =
    ByteBuffer.allocateDirect(MEANING_SIZE * Float.SIZE_BYTES).order(ByteOrder.nativeOrder()).asFloatBuffer()

private fun Interpreter.answer(input: Any, output: FloatBuffer): FloatArray {
    output.clear()
    run(input, output)
    output.rewind()
    return FloatArray(MEANING_SIZE).also(output::get)
}

/**
 * The whole picture pressed into a square of [side] pixels, as red, green and blue from 0 to 255. Each new pixel is a
 * mean of all it covers, as in the pictures the model learnt from. Skipping some would make it see worse.
 */
internal fun pressed(pixels: IntArray, width: Int, height: Int, side: Int): FloatArray {
    val across = Shares(width, side)
    val rows = FloatArray(height * side * 3)
    for (y in 0 until height) {
        for (x in 0 until side) {
            var red = 0f
            var green = 0f
            var blue = 0f
            var i = across.from[x] + y * width
            for (share in across.shares[x]) {
                val pixel = pixels[i++]
                red += share * (pixel shr 16 and 0xFF)
                green += share * (pixel shr 8 and 0xFF)
                blue += share * (pixel and 0xFF)
            }
            val at = (y * side + x) * 3
            rows[at] = red
            rows[at + 1] = green
            rows[at + 2] = blue
        }
    }
    val down = Shares(height, side)
    val square = FloatArray(side * side * 3)
    val line = side * 3
    for (y in 0 until side) {
        down.shares[y].forEachIndexed { i, share ->
            val from = (down.from[y] + i) * line
            for (x in 0 until line) square[y * line + x] += share * rows[from + x]
        }
    }
    return square
}

/** Which old pixels a new one is made of, and how much of each: most from the middle, less to the sides. */
private class Shares(old: Int, new: Int) {
    val from = IntArray(new)
    val shares: Array<FloatArray>

    init {
        val step = old.toFloat() / new
        val reach = max(1f, step)
        shares = Array(new) { i ->
            val middle = (i + 0.5f) * step
            val first = max(0, (middle - reach + 0.5f).toInt())
            val last = min(old, (middle + reach + 0.5f).toInt())
            from[i] = first
            val weights = FloatArray(last - first) { max(0f, 1f - abs((first + it + 0.5f - middle) / reach)) }
            val sum = weights.sum()
            FloatArray(weights.size) { weights[it] / sum }
        }
    }
}
