package com.dculus.tepal.core.clearer

import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** Side of the square the model takes, in pixels of the photo. */
internal const val TILE = 192

/** How many times as wide and high the result is. */
internal const val TIMES = 2

/**
 * What is thrown away around each tile. The model cannot know what lies beyond the edge, and that reaches this far
 * inwards: with 16 pixels the difference to a photo done in one piece is 0.2 of 255 on average where the kept part ends,
 * and [FADE] hides the rest.
 */
internal const val MARGIN = 16

/** What is kept of each tile. */
internal const val CORE = TILE - 2 * MARGIN

/** Kept parts overlap this much, and one fades into the next there. */
internal const val FADE = 8

private const val STEP = CORE - FADE

/** The top left corner of the part that is kept, in pixels of the photo. */
internal data class Tile(val left: Int, val top: Int)

/** Tiles that cover [width] x [height], row by row: what a tile fades into is always there before it. */
internal fun tilesFor(width: Int, height: Int): List<Tile> {
    fun starts(length: Int) = List((max(0, length - CORE) + STEP - 1) / STEP + 1) { it * STEP }
    return starts(height).flatMap { top -> starts(width).map { Tile(it, top) } }
}

/** A face in pixels of the photo. */
internal class FaceArea(val x: Float, val y: Float, val width: Float, val height: Float) {
    val strength = strengthFor(max(width, height))
}

/** How much of the model is used where there is no face. The rest is plain enlarging. */
internal const val FULL_STRENGTH = 0.8f

/** For small faces, where the model would invent features. Here people stay as easy to recognise as in the photo. */
internal const val GENTLE_STRENGTH = 0.3f

private const val LARGE_FACE_STRENGTH = 0.65f
private const val SMALL_FACE = 56f
private const val LARGE_FACE = 96f

/** From this part of a face's width and height, measured from its middle, the strength rises back to full. */
private const val FACE_REACH = 0.7f
private const val FACE_END = 1f

/** The larger a face, the more of it is really in the photo and the more the model may do. */
internal fun strengthFor(faceSize: Float): Float {
    val part = ((faceSize - SMALL_FACE) / (LARGE_FACE - SMALL_FACE)).coerceIn(0f, 1f)
    return GENTLE_STRENGTH + part * (LARGE_FACE_STRENGTH - GENTLE_STRENGTH)
}

/** Fills [into] for the [TILE] square that starts at [left], [top]. Null [faces]: nobody could look, so be gentle. */
internal fun strengths(faces: List<FaceArea>?, left: Int, top: Int, into: FloatArray) {
    into.fill(if (faces == null) GENTLE_STRENGTH else FULL_STRENGTH)
    faces?.forEach { face ->
        val middleX = face.x + face.width / 2 - left
        val middleY = face.y + face.height / 2 - top
        val reachX = face.width * FACE_END
        val reachY = face.height * FACE_END
        for (row in max(0, (middleY - reachY).toInt())..min(TILE - 1, (middleY + reachY).toInt())) {
            val down = (row + 0.5f - middleY) / face.height
            for (column in max(0, (middleX - reachX).toInt())..min(TILE - 1, (middleX + reachX).toInt())) {
                val across = (column + 0.5f - middleX) / face.width
                val far = ((sqrt(across * across + down * down) - FACE_REACH) / (FACE_END - FACE_REACH)).coerceIn(0f, 1f)
                val smooth = far * far * (3 - 2 * far)
                val at = row * TILE + column
                into[at] = min(into[at], face.strength + smooth * (FULL_STRENGTH - face.strength))
            }
        }
    }
}
