package com.dculus.tepal.feature.recap

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import androidx.core.graphics.createBitmap
import androidx.test.core.app.ApplicationProvider
import com.dculus.tepal.R
import com.dculus.tepal.core.faces.FaceCrop
import com.dculus.tepal.core.media.item
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.GraphicsMode

internal val sample = Recap(
    period = Period(2026),
    count = 3_214,
    days = 61,
    placeCount = 14,
    places = listOf(TopPlace("Munnar, Kerala", 400, item(1)), TopPlace("Madurai, Tamil Nadu", 20, item(2))),
    favourites = 86,
    favouritePictures = listOf(item(3), item(4), item(5)),
    people = listOf(TopPerson("அம்மா", 120, FaceCrop(item(6), 0f, 0f, 1f, 1f))),
    busiest = BusiestMonth(5, 412, listOf(item(7), item(8))),
    pictures = listOf(item(9), item(10), item(11)),
)

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CardTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private fun cards(choices: CardChoices = CardChoices(), recap: Recap = sample) =
        cards(recap, choices, context.resources)

    private fun bitmaps(card: Card) = card.pictures.associateWith {
        createBitmap(40, 30).apply { eraseColor(Color.YELLOW) }
    }

    private fun render(card: Card): Bitmap = CardPainter(context).render(card, bitmaps(card))

    @Test
    fun `at most five cards, each with something to say`() {
        assertEquals(CardKind.entries, cards().map { it.kind })
        val bare = Recap(Period(2026), count = 40, days = 3)
        assertEquals(listOf(CardKind.Year), cards(recap = bare).map { it.kind })
    }

    @Test
    fun `people are left out when switched off, and the cards say they can show them`() {
        val on = cards()
        val off = cards(CardChoices(showPeople = false))
        assertTrue(on.first { it.kind == CardKind.Year }.faces.isNotEmpty())
        off.forEach { card ->
            assertTrue(card.faces.isEmpty())
            assertTrue(card.pictures.none { it.source is Source.Face })
            assertFalse("அம்மா" in card.spoken)
        }
        assertEquals(listOf(CardKind.Year, CardKind.People), off.filter { it.hasPeople }.map { it.kind })
    }

    @Test
    fun `partial access and so far are said on the card, and Made with Tepal can go`() {
        val card = cards(CardChoices(partial = true, soFar = true, madeWith = false))[0]
        assertEquals(context.getString(R.string.recap_card_partial), card.note)
        assertEquals("My 2026 so far", card.title)
        assertNull(card.madeWith)
        assertNull(cards()[0].note)
        assertEquals(context.getString(R.string.recap_made_with), cards()[0].madeWith)
    }

    @Test
    fun `every card is saved as a story of 1080 by 1920 in the design's green`() {
        cards().forEach { card ->
            val picture = render(card)
            assertEquals(1080 to 1920, picture.width to picture.height)
            assertEquals(0xFF1F7A33.toInt(), picture.getPixel(5, 1915))
        }
    }

    @Test
    fun `the picture does not depend on the font size or the screen`() {
        val usual = cards().map(::render)
        RuntimeEnvironment.setFontScale(2f)
        RuntimeEnvironment.setQualifiers("+w320dp-h480dp-xxhdpi")
        val large = cards().map(::render)
        usual.zip(large).forEach { (a, b) -> assertTrue(a.sameAs(b)) }
    }

    @Test
    fun `a picture that cannot be read leaves a space, not a crash`() {
        cards().forEach { CardPainter(context).render(it, emptyMap()) }
    }
}
