package com.dculus.tepal.core.faces

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** Side of the square picture the finder looks at. */
internal const val FINDER_SIZE = 640

/** Numbers the finder gives for each place it looked at, and how many places there are. */
internal const val FINDER_COLUMNS = 16
internal const val FINDER_ROWS = 80 * 80 + 40 * 40 + 20 * 20

/** Side of the square picture a print is made from. */
internal const val FACE_SIZE = 112

/** A face in pixels. [points] are x and y of both eyes, the nose and both mouth corners. */
internal class FoundFace(
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float,
    val score: Float,
    val points: FloatArray,
) {
    val size: Float get() = max(width, height)

    /** The same face in a picture that is [scale] times as large and starts at [left], [top]. */
    fun moved(scale: Float, left: Float = 0f, top: Float = 0f) = FoundFace(
        x * scale + left, y * scale + top, width * scale, height * scale, score,
        FloatArray(points.size) { points[it] * scale + if (it % 2 == 0) left else top },
    )
}

/** Reads the finder's answer, which holds a guess for every cell of three grids over the picture. */
internal fun facesIn(output: FloatArray, atLeast: Float): List<FoundFace> {
    val faces = ArrayList<FoundFace>()
    var row = 0
    for (stride in intArrayOf(8, 16, 32)) {
        val side = FINDER_SIZE / stride
        for (cell in 0 until side * side) {
            val at = row++ * FINDER_COLUMNS
            val score = sqrt(output[at].coerceIn(0f, 1f) * output[at + 1].coerceIn(0f, 1f))
            // Written so that a broken number is left out too.
            if (!(score >= atLeast)) continue
            val column = cell % side
            val line = cell / side
            val width = exp(output[at + 4]) * stride
            val height = exp(output[at + 5]) * stride
            if (!width.isFinite() || !height.isFinite()) continue
            faces += FoundFace(
                x = (column + output[at + 2]) * stride - width / 2,
                y = (line + output[at + 3]) * stride - height / 2,
                width = width,
                height = height,
                score = score,
                points = FloatArray(10) { (output[at + 6 + it] + if (it % 2 == 0) column else line) * stride },
            )
        }
    }
    return withoutRepeats(faces)
}

/** Neighbouring cells report the same face. The surest report stays. */
internal fun withoutRepeats(faces: List<FoundFace>): List<FoundFace> {
    val kept = ArrayList<FoundFace>()
    for (face in faces.sortedByDescending { it.score }) if (kept.none { sameFace(it, face) }) kept += face
    return kept
}

private fun sameFace(a: FoundFace, b: FoundFace): Boolean {
    val across = min(a.x + a.width, b.x + b.width) - max(a.x, b.x)
    val down = min(a.y + a.height, b.y + b.height) - max(a.y, b.y)
    if (across <= 0 || down <= 0) return false
    val shared = across * down
    val areaA = a.width * a.height
    val areaB = b.width * b.height
    // The second test is for a face cut by the edge of a tile, seen whole in the next one.
    return shared / (areaA + areaB - shared) > SAME_OVERLAP || shared / min(areaA, areaB) > SAME_INSIDE
}

private const val SAME_OVERLAP = 0.3f
private const val SAME_INSIDE = 0.7f

/** Turn, scale and shift: x' = [a] x - [b] y + [left], y' = [b] x + [a] y + [top]. */
internal class Turn(val a: Float, val b: Float, val left: Float, val top: Float) {
    val scale: Float get() = hypot(a, b)
}

/** Where the print model expects both eyes, the nose and both mouth corners. */
private val EXPECTED = floatArrayOf(
    38.2946f, 51.6963f, 73.5318f, 51.5014f, 56.0252f, 71.7366f, 41.5493f, 92.3655f, 70.7299f, 92.2041f,
)

/** The turn that brings [points] closest to where the print model expects them, without mirroring. Null if they fall together. */
internal fun alignment(points: FloatArray): Turn? {
    val count = EXPECTED.size / 2
    var fromX = 0f
    var fromY = 0f
    var toX = 0f
    var toY = 0f
    for (i in 0 until count) {
        fromX += points[2 * i] / count
        fromY += points[2 * i + 1] / count
        toX += EXPECTED[2 * i] / count
        toY += EXPECTED[2 * i + 1] / count
    }
    var along = 0f
    var across = 0f
    var spread = 0f
    for (i in 0 until count) {
        val x = points[2 * i] - fromX
        val y = points[2 * i + 1] - fromY
        val u = EXPECTED[2 * i] - toX
        val v = EXPECTED[2 * i + 1] - toY
        along += x * u + y * v
        across += x * v - y * u
        spread += x * x + y * y
    }
    if (!(spread > 1e-3f)) return null
    val a = along / spread
    val b = across / spread
    return Turn(a, b, toX - a * fromX + b * fromY, toY - b * fromX - a * fromY)
}

/** How far the nose is from the middle of the eyes, in eye distances: about 0 from the front, 0.5 and more from the side. */
internal fun sideways(points: FloatArray): Float {
    val x = points[2] - points[0]
    val y = points[3] - points[1]
    val eyes = x * x + y * y
    if (!(eyes > 0f)) return Float.MAX_VALUE
    val noseX = points[4] - (points[0] + points[2]) / 2
    val noseY = points[5] - (points[1] + points[3]) / 2
    return abs(noseX * x + noseY * y) / eyes
}

/** Edges as parts of the picture, 0 to 1. */
internal data class Edges(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    /** Shared part of both areas together. */
    fun overlap(other: Edges): Float {
        val across = min(right, other.right) - max(left, other.left)
        val down = min(bottom, other.bottom) - max(top, other.top)
        if (across <= 0 || down <= 0) return 0f
        val shared = across * down
        return shared / ((right - left) * (bottom - top) + (other.right - other.left) * (other.bottom - other.top) - shared)
    }
}

/** A square around the face with room for hair and chin. It moves inwards at an edge of the picture rather than being cut. */
internal fun roomAround(face: FoundFace, width: Int, height: Int): Edges {
    val side = min(face.size * ROOM, min(width, height).toFloat())
    val left = (face.x + face.width / 2 - side / 2).coerceIn(0f, width - side)
    val top = (face.y + face.height / 2 - side / 2).coerceIn(0f, height - side)
    return Edges(left / width, top / height, (left + side) / width, (top + side) / height)
}

private const val ROOM = 1.6f

/** Squares of [side] pixels that cover the picture and overlap by a quarter, so that a small face is whole in one of them. */
internal fun tiles(width: Int, height: Int, side: Int): List<Pair<Int, Int>> {
    fun starts(length: Int): List<Int> {
        if (length <= side) return listOf(0)
        val count = (length - side + side * 3 / 4 - 1) / (side * 3 / 4) + 1
        return List(count) { (length - side) * it / (count - 1) }
    }
    return starts(height).flatMap { top -> starts(width).map { it to top } }
}
