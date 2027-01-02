package com.dculus.tepal.feature.privateshare

import com.dculus.tepal.core.faces.FaceBox
import kotlin.math.min

/** The four switches of the sheet. */
data class ShareOptions(
    val removePlace: Boolean = true,
    val removeCamera: Boolean = true,
    val renameFiles: Boolean = true,
    val blurFaces: Boolean = false,
)

/** An oval to blur. The centre and the radius across are parts of the width, the others of the height. */
data class Oval(val centreX: Float, val centreY: Float, val radiusX: Float, val radiusY: Float) {
    fun holds(x: Float, y: Float): Boolean {
        val across = (x - centreX) / radiusX
        val down = (y - centreY) / radiusY
        return across * across + down * down <= 1f
    }
}

/** A place the person tapped, as parts of the picture. */
data class Spot(val x: Float, val y: Float)

/** What the person changed on one photo: found faces to leave clear, and spots to blur as well. */
data class Marks(val clear: Set<Int> = emptySet(), val spots: List<Spot> = emptyList())

/** The finder boxes the face from forehead to chin. The oval takes the hair, ears and chin too. */
private const val FACE_ROOM = 0.75f

/** The radius of a tapped spot, as a part of the shorter side. */
private const val SPOT = 0.09f

fun ovalOf(face: FaceBox) = Oval(
    centreX = (face.left + face.right) / 2,
    centreY = (face.top + face.bottom) / 2,
    radiusX = (face.right - face.left) * FACE_ROOM,
    radiusY = (face.bottom - face.top) * FACE_ROOM,
)

fun ovalOf(spot: Spot, width: Int, height: Int): Oval {
    val radius = min(width, height) * SPOT
    return Oval(spot.x, spot.y, radius / width, radius / height)
}

/** Everything to blur on a photo of [width] x [height]. The preview and the copy both use this. */
fun ovals(faces: List<FaceBox>, marks: Marks, width: Int, height: Int): List<Oval> =
    faces.filterIndexed { i, _ -> i !in marks.clear }.map(::ovalOf) + marks.spots.map { ovalOf(it, width, height) }

/**
 * What a tap at [x], [y] changes: a tapped spot goes away, a tapped face is left clear or blurred again, and
 * anywhere else gets a spot.
 */
fun tap(faces: List<FaceBox>, marks: Marks, x: Float, y: Float, width: Int, height: Int): Marks {
    val spot = marks.spots.indexOfLast { ovalOf(it, width, height).holds(x, y) }
    if (spot >= 0) return marks.copy(spots = marks.spots.filterIndexed { i, _ -> i != spot })
    // Of faces that lie over each other, the smallest is the one meant.
    val face = faces.indices.filter { ovalOf(faces[it]).holds(x, y) }
        .minByOrNull { ovalOf(faces[it]).let { oval -> oval.radiusX * oval.radiusY } }
    return when {
        face == null -> marks.copy(spots = marks.spots + Spot(x, y))
        face in marks.clear -> marks.copy(clear = marks.clear - face)
        else -> marks.copy(clear = marks.clear + face)
    }
}

/**
 * The name a copy is shared under: `photo-1.jpg`, or with [original] kept, that name with the copy's own ending.
 * [taken] holds the names already used, in lower case.
 */
fun shareName(original: String?, number: Int, extension: String, taken: Set<String>): String {
    if (original == null) return "photo-$number.$extension"
    val base = original.substringBeforeLast('.')
        .filterNot { it == '/' || it == '\\' || it.isISOControl() }
        .trim('.', ' ')
        .take(MOST_LETTERS)
        .ifEmpty { "photo" }
    var name = "$base.$extension"
    var again = 2
    while (name.lowercase() in taken) name = "$base-${again++}.$extension"
    return name
}

private const val MOST_LETTERS = 80
