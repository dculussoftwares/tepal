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

    /** Dark in both themes: the viewer, the notice bar, badges and the welcome screen. */
    private val fixedText = listOf(
        Pairing("viewer text", TepalColors.OnDark, TepalColors.MediaBackground),
        Pairing("viewer muted", TepalColors.MutedTextOnDark, TepalColors.MediaBackground),
        Pairing("notice and badges", TepalColors.OnDark, TepalColors.Ink),
        Pairing("light pill", TepalColors.Ink, TepalColors.Background),
        Pairing("welcome button", TepalColors.Ink, TepalColors.Surface),
        Pairing("welcome text, dark", TepalColors.OnDark, TepalColors.ActionGreen),
        Pairing("welcome points", TepalColors.MutedText, TepalColors.Surface),
    )

    private val fixedIcons = listOf(
        Pairing("favourite", TepalViewerColors.FavouriteOn, TepalColors.MediaBackground),
        Pairing("current frame ring", TepalColors.HeroGreen, TepalColors.MediaBackground),
        Pairing("switch off, light", TepalColors.SwitchOff, TepalColors.Surface),
        Pairing("switch off, dark", TepalColors.SwitchOff, TepalColors.Ink),
        Pairing("switch knob off", TepalColors.Surface, TepalColors.SwitchOff),
        Pairing("switch knob on", TepalColors.Surface, TepalColors.HeroGreen),
        // White text this large (the welcome headline) needs what an icon needs.
        Pairing("welcome headline, light", TepalColors.OnDark, TepalColors.HeroGreen),
    )

    private fun tooLow(pairs: List<Pairing>, minimum: Float) = pairs
        .filter { ratio(it.front, it.back) < minimum }
        .map { "${it.name}: ${"%.2f".format(ratio(it.front, it.back))}" }

    @Test
    fun `text in both themes has at least 4_5 to 1`() {
        assertEquals("light", emptyList<String>(), tooLow(text(LightColors), 4.5f))
        assertEquals("dark", emptyList<String>(), tooLow(text(DarkColors), 4.5f))
        assertEquals("always dark", emptyList<String>(), tooLow(fixedText, 4.5f))
    }

    @Test
    fun `icons, controls and large text have at least 3 to 1`() {
        assertEquals("light", emptyList<String>(), tooLow(icons(LightColors), 3f))
        assertEquals("dark", emptyList<String>(), tooLow(icons(DarkColors), 3f))
        assertEquals("always dark", emptyList<String>(), tooLow(fixedIcons, 3f))
    }

    @Test
    fun `the measure itself is right`() {
        assertEquals(21f, ratio(Color.Black, Color.White), 0.01f)
        assertEquals(1f, ratio(Color.White, Color.White), 0.01f)
    }
}
