package com.dculus.tepal.core.describe

import com.dculus.tepal.core.media.item
import kotlin.math.sqrt
import kotlin.random.Random
import kotlin.system.measureTimeMillis
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** A photo that is [likeness] like [aWish]. */
internal fun meaning(likeness: Float) = FloatArray(MEANING_SIZE).also {
    it[0] = likeness
    it[1] = sqrt(1 - likeness * likeness)
}

internal fun aWish(limit: Float = 0.30f) = Wanted(FloatArray(MEANING_SIZE).also { it[0] = 1f }, limit)

@RunWith(RobolectricTestRunner::class)
class MeaningsTest {
    private val items = (1L..8L).map { item(it, video = it == 8L) }

    private fun table(vararg likeness: Float) = runBlocking {
        val rows = likeness.mapIndexed { i, it -> items[i].version to packed(meaning(it)) }.toMap()
        Table.Empty.becoming(rows.keys.toList()) { asked -> rows.filterKeys(asked::contains) }
    }

    private fun Table.ids(wanted: Wanted) =
        find(wanted, items).let { found -> found.best.map { it.id } to found.maybe.map { it.id } }

    @Test
    fun `the most alike come first, and the less sure apart`() {
        assertEquals(listOf(3L, 1L) to listOf(2L), table(0.31f, 0.285f, 0.33f, 0.20f).ids(aWish()))
    }

    @Test
    fun `what is far below the most alike photo is less sure, and further still is left out`() {
        assertEquals(listOf(1L) to listOf(2L), table(0.40f, 0.34f, 0.32f).ids(aWish()))
    }

    @Test
    fun `nothing alike finds nothing`() {
        assertTrue(table(0.25f, 0.1f, -0.5f).find(aWish(), items).isEmpty)
        assertTrue(Table.Empty.find(aWish(), items).isEmpty)
    }

    @Test
    fun `videos, changed photos and photos that are gone are not found`() {
        val table = table(0.35f, 0.35f, 0.35f, 0.1f, 0.1f, 0.1f, 0.1f, 0.35f)
        val now = listOf(items[0].copy(modifiedAtSeconds = 99), items[1], items[7])
        assertEquals(listOf(2L), table.find(aWish(), now).best.map { it.id })
    }

    @Test
    fun `only new photos are read, and nothing is made when nothing changed`() = runBlocking {
        val before = table(0.35f, 0.34f)
        val third = packed(meaning(0.36f))
        val asked = mutableListOf<FileVersion>()
        val after = before.becoming(listOf(items[2].version, items[1].version, items[3].version)) {
            asked += it
            mapOf(items[2].version to third)
        }

        assertEquals(listOf(items[2].version, items[3].version), asked)
        assertEquals(2, after.size)
        assertEquals(listOf(3L, 2L), after.find(aWish(), items).best.map { it.id })
        assertSame(before, before.becoming(listOf(items[0].version, items[1].version)) { error("Asked for $it") })
    }

    @Test
    fun `limits follow the words and never go below the lowest`() {
        val weights = FloatArray(MEANING_SIZE + 1).also {
            it[0] = 0.1f
            it[MEANING_SIZE] = 0.28f
        }
        val limits = Limits(weights)
        assertEquals(0.355f, limits.of(meaning(1f)), 1e-4f)
        assertEquals(0.285f, limits.of(meaning(-1f)), 1e-4f)
    }

    @Test
    fun `20,000 photos are compared quickly`() = runBlocking {
        val random = Random(1)
        val many = (1L..20_000L).map { item(it) }
        val table = Table.Empty.becoming(many.map { it.version }) { part -> part.associateWith { random.nextBytes(MEANING_SIZE) } }
        table.find(aWish(), many)
        val millis = (1..5).minOf { measureTimeMillis { table.find(aWish(), many) } }
        println("20,000 photos compared in $millis ms")
        // Far more than it takes, so that a busy computer does not fail it.
        assertTrue("$millis ms", millis < 500)
    }
}
