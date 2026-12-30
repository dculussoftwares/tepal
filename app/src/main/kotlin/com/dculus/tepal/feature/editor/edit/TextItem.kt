package com.dculus.tepal.feature.editor.edit

import androidx.compose.ui.graphics.toArgb
import com.dculus.tepal.core.ui.TepalTextColors

/** The colours text can have. [key] is what is remembered. */
enum class TextColour(val key: String, val argb: Int) {
    White("white", TepalTextColors.White.toArgb()),
    Black("black", TepalTextColors.Black.toArgb()),
    Yellow("yellow", TepalTextColors.Yellow.toArgb()),
    Red("red", TepalTextColors.Red.toArgb()),
    Green("green", TepalTextColors.Green.toArgb()),
    Blue("blue", TepalTextColors.Blue.toArgb()),
    ;

    companion object {
        fun of(key: String) = entries.firstOrNull { it.key == key } ?: White
    }
}

/**
 * Words put on the photo. They are part of the picture, not of the screen: everything here is measured on the
 * upright photo as it was opened, before the person's rotation and crop. Turning the photo therefore turns the words
 * with it, and cropping can cut them, just as if they were painted on.
 *
 * [x] and [y] are the centre as fractions of the width and height, [size] is the letter size as a fraction of the
 * shorter side, and [angle] is in degrees clockwise.
 */
data class TextItem(
    val id: Int,
    val words: String,
    val x: Float,
    val y: Float,
    val size: Float,
    val angle: Float = 0f,
    val colour: TextColour = TextColour.White,
    val background: Boolean = false,
) {
    /** ([dx], [dy]) are fractions of the photo as it is seen after [turns] quarter turns clockwise. */
    fun movedBy(dx: Float, dy: Float, turns: Int): TextItem {
        val (across, down) = when (Math.floorMod(turns, 4)) {
            1 -> dy to -dx
            2 -> -dx to -dy
            3 -> -dy to dx
            else -> dx to dy
        }
        return copy(x = (x + across).coerceIn(0f, 1f), y = (y + down).coerceIn(0f, 1f))
    }

    fun scaled(factor: Float) = copy(size = (size * factor).coerceIn(MIN_SIZE, MAX_SIZE))

    fun turned(degrees: Float) = copy(angle = normal(angle + degrees))

    /** The words are what the person typed, so they stay out of anything that could end up in a log. */
    override fun toString() = "TextItem(id=$id, x=$x, y=$y, size=$size, angle=$angle, $colour, $background)"

    companion object {
        const val MIN_SIZE = 0.02f
        const val MAX_SIZE = 0.5f
        const val START_SIZE = 0.09f
        const val MAX_LENGTH = 100
        const val MAX_ITEMS = 10

        fun normal(degrees: Float) = ((degrees + 180f).mod(360f)) - 180f

        /** Cut to the longest allowed, never through the middle of an emoji. */
        fun limit(words: String): String {
            val cut = words.take(MAX_LENGTH)
            return if (cut.lastOrNull()?.isHighSurrogate() == true) cut.dropLast(1) else cut
        }
    }
}

/** Where a point of the upright photo, in fractions, is seen after [turns] quarter turns clockwise. */
fun turnedPoint(x: Float, y: Float, turns: Int): Pair<Float, Float> = when (Math.floorMod(turns, 4)) {
    1 -> 1 - y to x
    2 -> 1 - x to 1 - y
    3 -> y to 1 - x
    else -> x to y
}

/** The other way round from [turnedPoint]. */
fun uprightPoint(x: Float, y: Float, turns: Int) = turnedPoint(x, y, -turns)
