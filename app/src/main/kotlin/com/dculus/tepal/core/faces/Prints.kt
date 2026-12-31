package com.dculus.tepal.core.faces

import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Numbers in one face print. */
internal const val PRINT_SIZE = 512

/**
 * What a face looks like, as the model describes it: 512 numbers in one byte each. Two prints are compared by the
 * angle between them, so their length is worked out once and left out of the comparison.
 */
internal class Print(val bytes: ByteArray) {
    private val scale = scaleOf(PRINT_SIZE)
    private val roughScale = scaleOf(ROUGH_SIZE)

    private fun scaleOf(size: Int): Float {
        var sum = 0
        for (i in 0 until size) sum += bytes[i] * bytes[i]
        return if (sum == 0) 0f else (1.0 / sqrt(sum.toDouble())).toFloat()
    }

    /**
     * Cosine similarity: 1 for the same print, about 0 for two unrelated faces. A quarter of the numbers is enough to
     * see that two faces are nothing alike, which most are; the answer is then only that rough one.
     */
    infix fun likeness(other: Print): Float {
        val a = bytes
        val b = other.bytes
        var sum = 0
        // Plain loops on purpose: Android turns this shape into vector instructions.
        for (i in 0 until ROUGH_SIZE) sum += a[i] * b[i]
        val rough = sum * roughScale * other.roughScale
        if (rough < NOTHING_ALIKE) return rough
        for (i in ROUGH_SIZE until PRINT_SIZE) sum += a[i] * b[i]
        return sum * scale * other.scale
    }

    companion object {
        private const val ROUGH_SIZE = PRINT_SIZE / 4

        /** Two faces that are really 0.4 alike or more come out above this practically always. */
        private const val NOTHING_ALIKE = 0.1f

        /** Null when the model gave nothing usable. */
        fun of(values: FloatArray): Print? {
            val top = values.maxOfOrNull { abs(it) } ?: return null
            if (!top.isFinite() || top == 0f || values.size != PRINT_SIZE || values.any { it.isNaN() }) return null
            return Print(ByteArray(PRINT_SIZE) { (values[it] / top * Byte.MAX_VALUE).roundToInt().toByte() })
        }
    }
}
