package com.dculus.tepal.core.describe

import com.dculus.tepal.core.media.MediaItem
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** How many numbers say what a photo or a few words mean. */
internal const val MEANING_SIZE = 512

/** For keeping: one byte a number, so 20,000 photos take 10 MB. Searches find the same photos as with whole numbers. */
internal fun packed(meaning: FloatArray): ByteArray {
    val largest = meaning.maxOf { abs(it) }
    require(largest > 0f && largest.isFinite()) { "Not a meaning" }
    return ByteArray(MEANING_SIZE) { (meaning[it] / largest * Byte.MAX_VALUE).roundToInt().toByte() }
}

/** Words after the model has read them. [limit] is the likeness from which a photo is among the best matches. */
internal class Wanted(val meaning: FloatArray, val limit: Float) {
    /** Whole numbers compare faster, and this many steps lose nothing. */
    val steps = IntArray(MEANING_SIZE) { (meaning[it] * STEPS).roundToInt() }

    companion object {
        const val STEPS = 4096f
    }
}

/**
 * Sets the limits. How alike a photo and words that fit are depends on the words: 0.30 is a good "cat", but for "cat at
 * the window" that is a cat without a window. So the likeness a good photo will have is foretold from the words' own
 * numbers, with the [weights] that `tools/describe/measure.py` learnt. What was measured is in docs/ARCHITECTURE.md.
 */
internal class Limits(private val weights: FloatArray) {
    init {
        require(weights.size == MEANING_SIZE + 1) { "Not the limits" }
    }

    fun of(meaning: FloatArray): Float {
        var likely = weights[MEANING_SIZE]
        for (i in meaning.indices) likely += meaning[i] * weights[i]
        return max(LOWEST, SHARE * (likely - USUAL) + START)
    }

    companion object {
        // The same numbers as in measure.py.
        private const val SHARE = 0.7f
        private const val USUAL = 0.28f
        private const val START = 0.285f
        private const val LOWEST = 0.285f

        /** Best matches are at most this much below the most alike photo. */
        const val NEAR = 0.04f

        const val MAYBE_BELOW = 0.03f
        const val MAYBE_LOWEST = 0.27f
        const val MAYBE_NEAR = 0.07f

        fun from(file: ByteBuffer): Limits {
            val numbers = file.duplicate().order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer()
            return Limits(FloatArray(numbers.remaining()).also(numbers::get))
        }
    }
}

/** Photos that fit a description, the most alike first. */
data class Described(val best: List<MediaItem> = emptyList(), val maybe: List<MediaItem> = emptyList()) {
    val isEmpty: Boolean get() = best.isEmpty() && maybe.isEmpty()
}

/** What is known about photos, side by side in memory so that going through all of them is quick. Never changed. */
internal class Table private constructor(
    private val rowOf: Map<FileVersion, Int>,
    private val numbers: ByteArray,
    /** One over the length of each row. */
    private val scales: FloatArray,
) {
    val size: Int get() = rowOf.size

    /** Rows for exactly [versions]: those already here are copied, and [read] gives the others, as far as it has them. */
    suspend fun becoming(versions: List<FileVersion>, read: suspend (List<FileVersion>) -> Map<FileVersion, ByteArray>): Table {
        val fresh = versions.filter { it !in rowOf }
        if (fresh.isEmpty() && versions.size == size) return this
        val found = HashMap<FileVersion, ByteArray>(fresh.size * 2)
        for (part in fresh.chunked(AT_ONCE)) found += read(part).filterValues { it.size == MEANING_SIZE }
        val kept = versions.filter { it in rowOf || it in found }
        val rows = HashMap<FileVersion, Int>(kept.size * 2)
        val all = ByteArray(kept.size * MEANING_SIZE)
        val lengths = FloatArray(kept.size)
        kept.forEachIndexed { row, version ->
            rows[version] = row
            val old = rowOf[version]
            if (old != null) {
                numbers.copyInto(all, row * MEANING_SIZE, old * MEANING_SIZE, (old + 1) * MEANING_SIZE)
                lengths[row] = scales[old]
            } else {
                val new = found.getValue(version)
                new.copyInto(all, row * MEANING_SIZE)
                lengths[row] = 1f / sqrt(new.sumOf { it * it }.coerceAtLeast(1).toFloat())
            }
        }
        return Table(rows, all, lengths)
    }

    /** Compares [wanted] with each of [items] that is known. */
    fun find(wanted: Wanted, items: List<MediaItem>): Described {
        val scores = FloatArray(items.size)
        var top = 0f
        items.forEachIndexed { i, item ->
            val row = if (item.isVideo) null else rowOf[item.version]
            if (row != null) {
                scores[i] = likeness(wanted.steps, row)
                top = max(top, scores[i])
            }
        }
        val best = max(wanted.limit, top - Limits.NEAR)
        if (top < Limits.MAYBE_LOWEST) return Described()
        val maybe = max(max(wanted.limit - Limits.MAYBE_BELOW, Limits.MAYBE_LOWEST), top - Limits.MAYBE_NEAR)
        val order = items.indices.filter { scores[it] >= minOf(best, maybe) }.sortedByDescending { scores[it] }
        val (sure, unsure) = order.partition { scores[it] >= best }
        return Described(sure.take(MOST).map(items::get), unsure.filter { scores[it] >= maybe }.take(MOST).map(items::get))
    }

    private fun likeness(steps: IntArray, row: Int): Float {
        var sum = 0
        val from = row * MEANING_SIZE
        for (i in 0 until MEANING_SIZE) sum += steps[i] * numbers[from + i]
        return sum * scales[row] / Wanted.STEPS
    }

    companion object {
        val Empty = Table(emptyMap(), ByteArray(0), FloatArray(0))

        /** More photos than this say little, and the viewer is handed all of them. */
        const val MOST = 200

        private const val AT_ONCE = 500
    }
}

/** A file as it was when it was read. */
internal data class FileVersion(val id: Long, val modifiedAtSeconds: Long)

internal val MediaItem.version get() = FileVersion(id, modifiedAtSeconds)
