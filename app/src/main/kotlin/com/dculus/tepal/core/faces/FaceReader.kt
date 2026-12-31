package com.dculus.tepal.core.faces

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.util.Size
import androidx.core.graphics.createBitmap
import androidx.core.graphics.scale
import com.dculus.tepal.core.media.MediaItem
import java.io.Closeable
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import org.tensorflow.lite.Interpreter

/** A face as it is kept: where it is, what it looks like, and how well it can be seen. */
internal class ReadFace(val edges: Edges, val score: Float, val quality: Float, val good: Boolean, val print: Print)

/** Looks for faces in photos. Holds a lot of memory until it is closed. One thread at a time. */
internal interface FaceReader : Closeable {
    /** Null when the photo cannot be opened. */
    fun read(item: MediaItem): List<ReadFace>?
}

/** The two models, mapped into memory. */
internal class ModelFiles(val finder: ByteBuffer, val print: ByteBuffer)

internal class LiteRtFaceReader(private val resolver: ContentResolver, files: ModelFiles, threads: Int) : FaceReader {
    private val finder = Interpreter(files.finder, Interpreter.Options().setNumThreads(threads))

    // Without XNNPACK, which in LiteRT 2.5.0 stays on one thread whatever it is told. With four threads the plain kernels
    // take half the time and give the same prints (0.999 alike).
    private val printer = try {
        Interpreter(files.print, Interpreter.Options().setNumThreads(threads).setUseXNNPACK(false))
    } catch (e: Throwable) {
        finder.close()
        throw e
    }

    private val finderIn = floats(FINDER_SIZE * FINDER_SIZE * 3)
    private val finderOut = floats(FINDER_ROWS * FINDER_COLUMNS)
    private val printIn = floats(FACE_SIZE * FACE_SIZE * 3)
    private val printOut = floats(PRINT_SIZE)
    private val answer = FloatArray(FINDER_ROWS * FINDER_COLUMNS)

    private val square = createBitmap(FINDER_SIZE, FINDER_SIZE)
    private val squarePixels = IntArray(FINDER_SIZE * FINDER_SIZE)
    private val squareValues = FloatArray(FINDER_SIZE * FINDER_SIZE * 3)
    private val aligned = createBitmap(FACE_SIZE, FACE_SIZE)
    private val alignedPixels = IntArray(FACE_SIZE * FACE_SIZE)
    private val alignedValues = FloatArray(FACE_SIZE * FACE_SIZE * 3)
    private val smooth = Paint(Paint.FILTER_BITMAP_FLAG)

    override fun read(item: MediaItem): List<ReadFace>? = try {
        look(item)
    } catch (_: Exception) {
        // Gone, damaged, or of a kind Android cannot open. Which photo it was is nobody's business, not even the log's.
        null
    } catch (_: OutOfMemoryError) {
        null
    }

    private fun look(item: MediaItem): List<ReadFace> {
        var full = Size(0, 0)
        val picture = decode(item) { size, decoder ->
            full = size
            // Large enough for the faces of a group, small enough for memory.
            decoder.setTargetSampleSize(max(1, max(size.width, size.height) / PICTURE_SIZE))
        }
        // From here on one unit is one pixel of [picture].
        val toFull = full.width.toFloat() / picture.width
        val levels = Levels(picture)
        val faces = find(levels)
            .filter { it.size * toFull >= SMALLEST }
            .sortedByDescending { it.size }
            .take(MOST_FACES)
        if (faces.isEmpty()) return emptyList()

        // Faces with too few pixels here are cut from the file again, larger, if it has more to give.
        val small = if (toFull > 1.2f) faces.filter { it.size < FACE_SIZE }.toSet() else emptySet()
        val closer = if (small.isEmpty()) null else closer(item, full, small, toFull)
        return faces.mapNotNull { face ->
            if (closer != null && face in small) {
                print(face, face.moved(toFull * closer.scale, -closer.left, -closer.top), closer.levels, picture, toFull)
            } else {
                print(face, face, levels, picture, toFull)
            }
        }
    }

    private fun print(face: FoundFace, placed: FoundFace, levels: Levels, picture: Bitmap, toFull: Float): ReadFace? {
        val turn = alignment(placed.points) ?: return null
        draw(levels, turn, aligned)
        aligned.getPixels(alignedPixels, 0, FACE_SIZE, 0, 0, FACE_SIZE, FACE_SIZE)
        var at = 0
        for (pixel in alignedPixels) {
            alignedValues[at++] = (Color.red(pixel) - 127.5f) / 127.5f
            alignedValues[at++] = (Color.green(pixel) - 127.5f) / 127.5f
            alignedValues[at++] = (Color.blue(pixel) - 127.5f) / 127.5f
        }
        val values = FloatArray(PRINT_SIZE)
        run(printer, printIn, alignedValues, printOut, values)
        val print = Print.of(values) ?: return null
        // The model gives longer prints for faces it can see well, which tells more than any measure of sharpness.
        var length = 0f
        for (value in values) length += value * value
        length = kotlin.math.sqrt(length)
        val pixels = face.size * toFull
        return ReadFace(
            edges = roomAround(face, picture.width, picture.height),
            score = face.score,
            quality = length * min(1f, pixels / SHOWN_WELL),
            good = length >= CLEAR && face.score >= SURE && pixels >= LARGE && sideways(face.points) <= FRONT,
            print = print,
        )
    }

    private fun find(levels: Levels): List<FoundFace> {
        val picture = levels.first
        val longest = max(picture.width, picture.height)
        val whole = look(levels, 0, 0, longest)
        val smallest = whole.minOfOrNull { it.size * FINDER_SIZE / longest }
            // A face that fills the picture is too large for the finder: step back and look again.
            ?: return look(levels, 0, 0, longest * 2)
        // Where there are small faces there are often more that the first look missed.
        if (smallest >= SMALL_IN_FINDER || longest <= FINDER_SIZE * 5 / 4) return whole
        val side = max(FINDER_SIZE, longest / 2)
        val near = tiles(picture.width, picture.height, side).flatMap { (left, top) -> look(levels, left, top, side) }
        return withoutRepeats(whole + near)
    }

    /** Looks at the square of [side] pixels from [left], [top], which may reach beyond the picture. */
    private fun look(levels: Levels, left: Int, top: Int, side: Int): List<FoundFace> {
        val scale = FINDER_SIZE.toFloat() / side
        draw(levels, Turn(scale, 0f, -left * scale, -top * scale), square)
        square.getPixels(squarePixels, 0, FINDER_SIZE, 0, 0, FINDER_SIZE, FINDER_SIZE)
        var at = 0
        for (pixel in squarePixels) {
            squareValues[at++] = Color.blue(pixel).toFloat()
            squareValues[at++] = Color.green(pixel).toFloat()
            squareValues[at++] = Color.red(pixel).toFloat()
        }
        run(finder, finderIn, squareValues, finderOut, answer)
        return facesIn(answer, FOUND).map { it.moved(1 / scale, left.toFloat(), top.toFloat()) }
    }

    private fun run(model: Interpreter, input: FloatBuffer, values: FloatArray, output: FloatBuffer, into: FloatArray) {
        input.clear()
        input.put(values)
        input.rewind()
        output.clear()
        model.run(input, output)
        output.rewind()
        output.get(into)
    }

    private fun draw(levels: Levels, turn: Turn, into: Bitmap) {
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

    private class Closer(val levels: Levels, val scale: Float, val left: Float, val top: Float)

    /** One larger piece of the file with all of [faces] in it, or null when that does not work out. */
    private fun closer(item: MediaItem, full: Size, faces: Set<FoundFace>, toFull: Float): Closer? = try {
        val room = 0.5f
        val left = faces.minOf { it.x - it.size * room } * toFull
        val top = faces.minOf { it.y - it.size * room } * toFull
        val right = faces.maxOf { it.x + it.size * (1 + room) } * toFull
        val bottom = faces.maxOf { it.y + it.size * (1 + room) } * toFull
        // No larger than the print model can use, nor than memory allows.
        val wanted = FACE_SIZE * 2 / (faces.minOf { it.size } * toFull)
        val allowed = kotlin.math.sqrt(MOST_PIXELS / ((right - left) * (bottom - top)))
        val scale = minOf(1f, wanted, allowed)
        val width = (full.width * scale).roundToInt()
        val height = (full.height * scale).roundToInt()
        val crop = Rect(
            (left * scale).toInt().coerceIn(0, width - 1),
            (top * scale).toInt().coerceIn(0, height - 1),
            (right * scale).roundToInt().coerceIn(1, width),
            (bottom * scale).roundToInt().coerceIn(1, height),
        )
        if (scale * toFull < 1.2f || crop.isEmpty) null else {
            val piece = decode(item) { _, decoder ->
                decoder.setTargetSize(width, height)
                decoder.crop = crop
            }
            Closer(Levels(piece), scale, crop.left.toFloat(), crop.top.toFloat())
        }
    } catch (_: Exception) {
        null
    } catch (_: OutOfMemoryError) {
        null
    }

    /** Android turns the picture upright itself. */
    private fun decode(item: MediaItem, setUp: (Size, ImageDecoder) -> Unit): Bitmap =
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver, item.uri)) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            setUp(info.size, decoder)
        }

    override fun close() {
        finder.close()
        printer.close()
    }

    /** A picture and its halves. Drawing from a much larger picture would skip pixels and make faces look rough. */
    private class Levels(val first: Bitmap) {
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

    private companion object {
        fun floats(count: Int): FloatBuffer =
            ByteBuffer.allocateDirect(count * Float.SIZE_BYTES).order(ByteOrder.nativeOrder()).asFloatBuffer()

        /** The longer side of the picture faces are looked for in, at least. */
        const val PICTURE_SIZE = 1600

        /** Memory for the larger piece: 32 MB. */
        const val MOST_PIXELS = 8_000_000f

        /** The finder's score from which something counts as a face. */
        const val FOUND = 0.7f

        /** Below this many pixels of the finder's picture, it is worth looking closer. */
        const val SMALL_IN_FINDER = 56f

        /** In pixels of the file. Anything smaller has no features to compare. */
        const val SMALLEST = 32f

        /** The largest faces of a crowd are the people the photo is about. */
        const val MOST_FACES = 20

        // What makes a face good enough to start a group.
        const val CLEAR = 17.5f
        const val SURE = 0.75f
        const val LARGE = 48f
        const val FRONT = 0.4f

        /** From this many pixels a face makes a sharp round picture. */
        const val SHOWN_WELL = 240f
    }
}
