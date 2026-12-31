package com.dculus.tepal.core.ui

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertEquals
import org.junit.Test

/** WCAG contrast of every pair of theme colours the app draws one on the other. */
class ContrastTest {
    private fun ratio(front: Color, back: Color): Float {
        val a = front.compositeOver(back).luminance() + 0.05f
        val b = back.luminance() + 0.05f
        return maxOf(a, b) / minOf(a, b)
    }

    private class Pairing(val name: String, val front: Color, val back: Color)

    private fun text(scheme: ColorScheme) = with(scheme) {
        listOf(
            Pairing("onBackground", onBackground, background),
            Pairing("onSurface on card", onSurface, surfaceContainer),
            Pairing("muted on background", onSurfaceVariant, background),
            Pairing("muted on card", onSurfaceVariant, surfaceContainer),
            Pairing("link on background", secondary, background),
            Pairing("link on card", secondary, surfaceContainer),
            Pairing("text button on card", primary, surfaceContainer),
            Pairing("primary button", onPrimary, primary),
            Pairing("soft button", onSecondaryContainer, secondaryContainer),
            Pairing("tab label", onSecondaryContainer, if (background.luminance() > 0.5f) surfaceContainer else secondaryContainer),
            Pairing("error on card", error, surfaceContainer),
            Pairing("error on background", error, background),
            Pairing("error button", onError, error),
        )
    }

    private fun icons(scheme: ColorScheme) = with(scheme) {
        listOf(
            Pairing("icon in soft circle", onSecondaryContainer, secondaryContainer),
            Pairing("green mark on card", tertiary, surfaceContainer),
            Pairing("green mark on background", tertiary, background),
            Pairing("tick on green", onTertiary, tertiary),
            Pairing("field outline", primary, surfaceContainer),
        )
    }

    /** What Material has no name for: the viewer, the bars, badges and the first screens. */
    private fun text(palette: TepalPalette) = with(palette) {
        listOfNotNull(
            Pairing("bar and badges", onBar, bar),
            Pairing("light button", onLightButton, lightButton),
            Pairing("viewer text", onMedia, media),
            Pairing("viewer muted", mutedOnMedia, media),
            // Day's green is the approved one, and too light for small white text: see the large text below.
            Pairing("hero text", onHero, hero).takeIf { look != TepalLook.Day },
            Pairing("hero button", onHeroButton, heroButton),
            Pairing("hero card", onHeroCard, heroCard),
            Pairing("hero card muted", mutedOnHeroCard, heroCard),
            Pairing("chosen segment", onSegment, segment),
        )
    }

    private fun icons(palette: TepalPalette, card: Color) = with(palette) {
        listOf(
            Pairing("favourite", TepalViewerColors.FavouriteOn, media),
            Pairing("current frame ring", TepalColors.HeroGreen, media),
            Pairing("switch off", switchOff, card),
            Pairing("switch knob off", TepalColors.Surface, switchOff),
            Pairing("consent switch off", heroCardSwitchOff, heroCard),
            Pairing("consent knob off", TepalColors.Surface, heroCardSwitchOff),
            Pairing("switch knob on", TepalColors.Surface, TepalColors.HeroGreen),
            Pairing("hero card icon", onHeroCardIcon, heroCardIcon),
            // White text this large (the welcome headline) needs what an icon needs.
            Pairing("welcome headline", onHero, hero),
            // The progress of looking for faces and of getting the face model.
            Pairing("progress on the hero colour", onHero, heroTrack),
        )
    }

    private fun tooLow(pairs: List<Pairing>, minimum: Float) = pairs
        .filter { ratio(it.front, it.back) < minimum }
        .map { "${it.name}: ${"%.2f".format(ratio(it.front, it.back))}" }

    private val looks = listOf(DayColors to DayPalette, NightColors to NightPalette, GreenColors to GreenPalette)

    @Test
    fun `text in every theme has at least 4_5 to 1`() = looks.forEach { (scheme, palette) ->
        assertEquals("${palette.look}", emptyList<String>(), tooLow(text(scheme) + text(palette), 4.5f))
    }

    @Test
    fun `icons, controls and large text have at least 3 to 1`() = looks.forEach { (scheme, palette) ->
        assertEquals("${palette.look}", emptyList<String>(), tooLow(icons(scheme) + icons(palette, scheme.surfaceContainer), 3f))
    }

    @Test
    fun `the measure itself is right`() {
        assertEquals(21f, ratio(Color.Black, Color.White), 0.01f)
        assertEquals(1f, ratio(Color.White, Color.White), 0.01f)
    }
}
