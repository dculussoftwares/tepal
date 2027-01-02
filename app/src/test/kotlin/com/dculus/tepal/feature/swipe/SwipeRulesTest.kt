package com.dculus.tepal.feature.swipe

import com.dculus.tepal.core.data.SwipeChoice
import com.dculus.tepal.core.media.item
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

private val May = PileKey.Month(YearMonth.of(2026, 5))
private val April = PileKey.Month(YearMonth.of(2026, 4))
private val March = PileKey.Month(YearMonth.of(2026, 3))

private fun at(month: Int, day: Int) =
    LocalDate.of(2026, month, day).atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli()

private fun entry(id: Long, month: Int, day: Int = 1, whatsApp: Boolean = false, screenshot: Boolean = false) =
    SwipeEntry(id, at(month, day), 10 * id, whatsApp, screenshot)

private fun note(id: Long, keep: Boolean, at: Long = id, volume: String = "external_primary") =
    id to SwipeChoice(id, keep, at, volume)

@RunWith(RobolectricTestRunner::class)
class SwipeRulesTest {
    private val library = listOf(
        entry(1, 5, 9), entry(2, 5, 2), entry(3, 4, whatsApp = true), entry(4, 3, screenshot = true),
    )

    private fun piles(vararg notes: Pair<Long, SwipeChoice>) = pilesOf(library, mapOf(*notes), ZoneOffset.UTC)

    private fun List<Pile>.of(key: PileKey) = single { it.key == key }

    @Test
    fun `months newest first, then WhatsApp and Screenshots, with sizes and oldest first inside`() {
        val piles = piles()

        assertEquals(listOf(May, April, March, PileKey.WhatsApp, PileKey.Screenshots), piles.map { it.key })
        assertEquals(listOf(2L, 1L), piles.of(May).ids)
        assertEquals(30L, piles.of(May).bytes)
        assertEquals(listOf(3L), piles.of(PileKey.WhatsApp).ids)
        assertEquals(listOf(4L), piles.of(PileKey.Screenshots).ids)
        assertEquals(piles.map { PileStatus.New }, piles.map { it.status })
    }

    @Test
    fun `a pile with nothing in it is not there`() {
        val piles = pilesOf(listOf(entry(1, 5)), emptyMap(), ZoneOffset.UTC)
        assertEquals(listOf<PileKey>(May), piles.map { it.key })
    }

    @Test
    fun `WhatsApp and screenshot folders are known as the rest of the app knows them`() {
        val entries = entriesOf(
            listOf(
                item(1, path = "Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Images/"),
                item(2, path = "Pictures/Screenshots/"),
                item(3),
            ),
        )
        assertEquals(listOf(true, false, false), entries.map { it.whatsApp })
        assertEquals(listOf(false, true, false), entries.map { it.screenshot })
    }

    @Test
    fun `what is undecided, marked and done follows the notes, in every pile of the item`() {
        val piles = piles(note(2, keep = false), note(3, keep = true), note(4, keep = false))

        assertEquals(listOf(1L), piles.of(May).undecided)
        assertEquals(listOf(2L), piles.of(May).marked)
        assertEquals(1, piles.of(May).decided)
        assertEquals(PileStatus.CarryOn, piles.of(May).status)
        assertEquals(PileStatus.Done, piles.of(April).status)
        assertEquals(PileStatus.Done, piles.of(PileKey.WhatsApp).status)
        // All decided, but the list is not confirmed yet.
        assertEquals(PileStatus.CarryOn, piles.of(March).status)
    }

    @Test
    fun `the large card offers the newest month with something left`() {
        assertEquals(May, heroPile(piles())?.key)
        assertEquals(April, heroPile(piles(note(1, true), note(2, false)))?.key)
        assertNull(heroPile(piles(note(1, true), note(2, true), note(3, true), note(4, true))))
    }

    @Test
    fun `next month is the older one, then the newest left, never the same again`() {
        assertEquals(April, nextPile(piles(), May)?.key)
        assertEquals(March, nextPile(piles(), April)?.key)
        assertEquals(May, nextPile(piles(), March)?.key)
        assertEquals(May, nextPile(piles(), PileKey.WhatsApp)?.key)
        assertNull(nextPile(piles(note(3, true), note(4, true)), May))
    }

    @Test
    fun `undo takes back what was decided last in this pile`() {
        val notes = mapOf(note(1, true, at = 5), note(2, false, at = 3), note(3, true, at = 9))
        assertEquals(1L, lastDecided(piles().of(May), notes))
        assertNull(lastDecided(piles().of(March), notes))
    }

    private fun gone(mayClean: Boolean, mounted: Set<String> = setOf("external_primary"), library: Set<Long> = setOf(1L)) =
        goneChoices(
            listOf(
                note(1, false).second,
                note(2, false).second,
                note(3, true).second,
                note(4, false).second,
                note(5, true, volume = "1234-abcd").second,
            ),
            library = library,
            bin = setOf(2L, 3L),
            mounted = mounted,
            mayClean = mayClean,
        )

    @Test
    fun `a mark is done with once the item is in the bin, and a vanished item is forgotten`() {
        assertEquals(listOf(2L, 4L), gone(mayClean = true))
    }

    @Test
    fun `nothing out of sight is forgotten without full access`() {
        assertEquals(listOf(2L), gone(mayClean = false))
    }

    @Test
    fun `notes for a card that is out are kept`() {
        assertEquals(listOf(2L, 4L, 5L), gone(mayClean = true, mounted = setOf("external_primary", "1234-abcd")))
        assertEquals(listOf(2L), gone(mayClean = true, mounted = emptySet()))
    }

    @Test
    fun `an empty library forgets nothing`() {
        assertEquals(listOf(2L), gone(mayClean = true, library = emptySet()))
    }

    @Test
    fun `far enough or fast enough decides, otherwise the card comes back`() {
        fun decide(offset: Float, velocity: Float = 0f) = swipeDecision(offset, velocity, width = 300f, fling = 1_000f)

        assertEquals(true, decide(120f))
        assertEquals(false, decide(-120f))
        assertNull(decide(100f))
        assertNull(decide(-100f))
        assertEquals(false, decide(-20f, -1_500f))
        assertEquals(true, decide(20f, 1_500f))
        // Thrown back towards the middle.
        assertNull(decide(-200f, 1_500f))
        assertNull(swipeDecision(500f, 5_000f, width = 0f, fling = 1_000f))
    }
}
