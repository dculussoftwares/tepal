package com.dculus.tepal.feature.cleanup

import com.dculus.tepal.core.media.isScreenshotFolder
import com.dculus.tepal.core.data.PhotoPrint
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private const val NOW = 1_800_000_000_000L
private const val DAY = 24L * 60 * 60 * 1000
private const val MINUTE = 60_000L
private const val BASE = 0x0F0F_3355_00FF_1234L

internal fun shot(
    id: Long,
    takenAt: Long = NOW - DAY + id,
    size: Long = 1_000 + id,
    width: Int = 4000,
    height: Int = 3000,
    favourite: Boolean = false,
    video: Boolean = false,
    screenshot: Boolean = false,
    dated: Boolean = true,
) = Shot(id, video, takenAt, dated, size, width, height, favourite, screenshot)

private fun print(id: Long, across: Long? = BASE, down: Long? = BASE, colour: Int = 0x808080) =
    PhotoPrint(id, 0, across, down, colour)

/** [hash] with [bits] bits turned over, from bit [from]. */
private fun flipped(hash: Long, bits: Int, from: Int = 0): Long =
    (from until from + bits).fold(hash) { h, bit -> h xor (1L shl bit) }

private fun List<List<Shot>>.ids() = map { group -> group.map { it.id } }

class FindingsTest {
    private fun find(
        shots: List<Shot>,
        prints: List<PhotoPrint> = emptyList(),
        digests: Map<Long, String> = emptyMap(),
    ) = findings(shots, prints.associateBy { it.id }, digests, NOW)

    @Test
    fun `near in time and nearly the same make a group, at most ten bits apart`() {
        val shots = listOf(shot(1), shot(2), shot(3))
        val prints = listOf(
            print(1),
            print(2, across = flipped(BASE, 5), down = flipped(BASE, 5)),
            print(3, across = flipped(BASE, 6, 20), down = flipped(BASE, 5, 20)),
        )
        assertEquals(listOf(listOf(1L, 2L)), find(shots, prints).lookAlikes.map { g -> g.map { it.id }.sorted() })
    }

    @Test
    fun `five minutes from a neighbour is near, more is not`() {
        val shots = listOf(
            shot(1, takenAt = NOW - DAY),
            shot(2, takenAt = NOW - DAY + 5 * MINUTE),
            shot(3, takenAt = NOW - DAY + 10 * MINUTE),
            shot(4, takenAt = NOW - DAY + 15 * MINUTE + 1),
        )
        assertEquals(listOf(1L, 2L, 3L), find(shots, shots.map { print(it.id) }).lookAlikes.single().map { it.id }.sorted())
    }

    @Test
    fun `each member must look like the first, so a slow change does not chain`() {
        val shots = (1L..4L).map { shot(it) }
        // Each is eight bits from the one before, but the third is sixteen from the first.
        val prints = shots.map { print(it.id, across = flipped(BASE, 8 * (it.id.toInt() - 1))) }
        assertEquals(
            listOf(listOf(1L, 2L), listOf(3L, 4L)),
            find(shots, prints).lookAlikes.map { g -> g.map { it.id }.sorted() }.sortedBy { it.first() },
        )
    }

    @Test
    fun `no date taken, another shape, another colour, video or screenshot keeps photos apart`() {
        val others = listOf(
            shot(2, dated = false) to print(2),
            shot(2, width = 3000, height = 4000) to print(2),
            shot(2, width = 3000, height = 3000) to print(2),
            shot(2, width = 0, height = 0) to print(2),
            shot(2) to print(2, colour = 0x805080),
            shot(2, video = true) to print(2),
            shot(2, screenshot = true) to print(2),
        )
        for ((other, print) in others) {
            assertTrue(other.toString(), find(listOf(shot(1), other), listOf(print(1), print)).lookAlikes.isEmpty())
        }
    }

    @Test
    fun `flat and unreadable photos never look alike but can be exact copies`() {
        val shots = listOf(shot(1, size = 9), shot(2, size = 9))
        for (print in listOf(print(1, across = 0, down = 0), print(1, across = null, down = null))) {
            val found = find(shots, listOf(print, print.copy(id = 2)), mapOf(1L to "a", 2L to "a"))
            assertTrue(found.lookAlikes.isEmpty())
            assertEquals(1, found.exact.size)
            assertTrue(find(shots, listOf(print, print.copy(id = 2))).isEmpty)
        }
    }

    @Test
    fun `exact copies need the same size and the same content, from any date`() {
        val shots = listOf(
            shot(1, takenAt = NOW - 900 * DAY, size = 50),
            shot(2, size = 50),
            shot(3, size = 50),
            shot(4, size = 51),
        )
        val found = find(shots, digests = mapOf(1L to "a", 2L to "a", 3L to "b", 4L to "a"))
        assertEquals(listOf(listOf(1L, 2L)), found.exact.ids())
        assertEquals(setOf(1L, 2L, 3L), sameSize(shots).map { it.id }.toSet())
    }

    @Test
    fun `the best is a favourite, then the most pixels, the largest file, the earliest`() {
        val shots = listOf(
            shot(1, takenAt = NOW - DAY + 4, width = 100, height = 100, size = 9, favourite = true),
            shot(2, takenAt = NOW - DAY + 3, width = 200, height = 200, size = 5),
            shot(3, takenAt = NOW - DAY + 2, width = 200, height = 200, size = 7),
            shot(4, takenAt = NOW - DAY + 1, width = 200, height = 200, size = 7),
        )
        assertEquals(listOf(listOf(1L, 4L, 3L, 2L)), find(shots, shots.map { print(it.id) }).lookAlikes.ids())
    }

    @Test
    fun `only one of identical files is compared with the rest`() {
        val shots = listOf(shot(1, size = 9), shot(2, size = 9), shot(3))
        val found = find(shots, shots.map { print(it.id) }, mapOf(1L to "a", 2L to "a"))
        assertEquals(1, found.exact.size)
        assertEquals(setOf(found.exact.single().first().id, 3L), found.lookAlikes.single().map { it.id }.toSet())
    }

    @Test
    fun `old screenshots are older than thirty days, large videos at least 100 MB and largest first`() {
        val shots = listOf(
            shot(1, takenAt = NOW - 31 * DAY, screenshot = true),
            shot(2, takenAt = NOW - 29 * DAY, screenshot = true),
            shot(3, takenAt = 0, screenshot = true),
            shot(4, video = true, size = LARGE_VIDEO_BYTES),
            shot(5, video = true, size = LARGE_VIDEO_BYTES - 1),
            shot(6, video = true, size = 3 * LARGE_VIDEO_BYTES),
        )
        val found = find(shots)
        assertEquals(listOf(1L), found.screenshots.map { it.id })
        assertEquals(listOf(6L, 4L), found.videos.map { it.id })
    }

    @Test
    fun `screenshot folders are recognised wherever they are`() {
        assertTrue(isScreenshotFolder("Pictures/Screenshots/"))
        assertTrue(isScreenshotFolder("DCIM/screenshots/"))
        assertTrue(isScreenshotFolder("Screenshots/Chats/"))
        assertTrue(!isScreenshotFolder("Pictures/My screenshots of Goa/"))
    }

    @Test
    fun `the card adds extras and old screenshots, never favourites, kept ones or videos`() {
        val shots = listOf(
            shot(1, size = 10, favourite = true),
            shot(2, size = 10),
            shot(3, size = 10, favourite = true),
            shot(4, takenAt = NOW - 40 * DAY, screenshot = true, size = 7),
            shot(5, takenAt = NOW - 40 * DAY, screenshot = true, size = 3, favourite = true),
            shot(6, video = true, size = LARGE_VIDEO_BYTES),
        )
        val found = find(shots, digests = mapOf(1L to "a", 2L to "a", 3L to "a"))
        assertEquals(17L, found.suggested().sumOf { it.sizeBytes })
    }

    @Test
    fun `select all but the best leaves the best and the favourites`() {
        val group = listOf(shot(1), shot(2), shot(3, favourite = true), shot(4))
        assertEquals(setOf(2L, 4L), selectAllButBest(group, listOf(group), setOf(1L, 3L)))
    }

    @Test
    fun `it passes over the last one left of another group`() {
        val copies = listOf(shot(1), shot(2))
        val alike = listOf(shot(3), shot(1))
        val groups = listOf(copies, alike)
        val chosen = selectAllButBest(alike, groups, selectAllButBest(copies, groups, emptySet()))
        assertEquals(setOf(2L), chosen)
        assertEquals(0, emptiedGroups(groups, chosen))
    }

    @Test
    fun `however the button is pressed, every group keeps one and no favourite is selected`() {
        val random = Random(42)
        repeat(3_000) {
            val pool = (1L..12L).map { shot(it, favourite = random.nextInt(5) == 0) }
            // Groups that overlap far more than real ones can.
            val groups = List(random.nextInt(1, 7)) {
                pool.shuffled(random).take(random.nextInt(2, 6))
            }
            var selected = emptySet<Long>()
            repeat(20) {
                val group = groups.random(random)
                selected = selectAllButBest(group, groups, selected)
                assertTrue(group.first().id !in selected)
                assertEquals("$groups $selected", 0, emptiedGroups(groups, selected))
                assertTrue(pool.none { it.isFavourite && it.id in selected })
            }
        }
    }

    @Test
    fun `selecting every one by hand is noticed`() {
        val groups = listOf(listOf(shot(1), shot(2)), listOf(shot(3), shot(4)))
        assertEquals(1, emptiedGroups(groups, setOf(1L, 2L, 3L)))
    }

    @Test
    fun `twenty thousand items group quickly`() {
        val random = Random(7)
        val shots = (1L..20_000L).map { id ->
            shot(
                id,
                // Bursts, a long flood within one minute, and copies.
                takenAt = if (id <= 5_000) NOW - DAY + id else NOW - 100 * DAY + id / 3 * MINUTE,
                size = 1_000 + id % 15_000,
                video = id % 50 == 0L,
                screenshot = id % 17 == 0L,
            )
        }
        // Threes that look alike.
        val looks = List(20_000 / 3 + 1) { random.nextLong() to random.nextLong() }
        val prints = shots.associate {
            val (across, down) = looks[(it.id / 3).toInt()]
            it.id to print(it.id, across, down)
        }
        val digests = shots.associate { it.id to "${it.sizeBytes}" }
        findings(shots, prints, digests, NOW)
        val started = System.nanoTime()
        val found = findings(shots, prints, digests, NOW)
        val millis = (System.nanoTime() - started) / 1_000_000
        println("Grouped 20,000 items in $millis ms (${found.exact.size} exact, ${found.lookAlikes.size} alike)")
        assertTrue("$millis ms", millis < 1_000)
    }
}
