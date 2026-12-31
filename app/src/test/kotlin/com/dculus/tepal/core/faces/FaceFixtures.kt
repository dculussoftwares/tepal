package com.dculus.tepal.core.faces

import java.util.Random
import kotlin.math.sqrt

/** Made-up people: everyone has a direction of their own, and each photo of them strays from it a little. */
class Lookalikes(seed: Long = 7) {
    private val random = Random(seed)

    fun someone(): FloatArray = unit(FloatArray(PRINT_SIZE) { random.nextGaussian().toFloat() })

    /** Someone who is [likeness] alike to [other]. */
    fun like(other: FloatArray, likeness: Float): FloatArray {
        val away = someone()
        var along = 0f
        for (i in away.indices) along += away[i] * other[i]
        val across = unit(FloatArray(PRINT_SIZE) { away[it] - along * other[it] })
        val rest = sqrt(1 - likeness * likeness)
        return FloatArray(PRINT_SIZE) { likeness * other[it] + rest * across[it] }
    }

    /** One picture of [who]. Two of them are about [likeness] alike. */
    internal fun picture(who: FloatArray, likeness: Float = 0.7f): Print = checkNotNull(Print.of(like(who, sqrt(likeness))))

    private fun unit(values: FloatArray): FloatArray {
        val length = sqrt(values.sumOf { (it * it).toDouble() }).toFloat()
        return FloatArray(values.size) { values[it] / length }
    }
}

internal fun readFace(print: Print, left: Float = 0.1f, good: Boolean = true, quality: Float = 20f) =
    ReadFace(Edges(left, 0.1f, left + 0.2f, 0.3f), 0.9f, quality, good, print)
