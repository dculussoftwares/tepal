package com.dculus.tepal.core.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dculus.tepal.R

object TepalColors {
    val Background = Color(0xFFEDEDEB)
    val Surface = Color(0xFFFFFFFF)
    val Ink = Color(0xFF163D22)
    val MutedText = Color(0xFF56604F)
    val HeroGreen = Color(0xFF2F9A3C)
    val ActionGreen = Color(0xFF1F7A33)
    val SoftGreen = Color(0xFFE8F5EA)
    val AlertRed = Color(0xFFC21F26)
    val MediaBackground = Color(0xFF0E2415)
    val Divider = Color(0xFFD3D4D6)
    val MutedTextOnDark = Color(0xFFA9C2B0)

    // Not in the design, which has no dark screen with a divider.
    val DividerOnDark = Color(0xFF2C5038)
    val OnDark = Color(0xFFFFFFFF)
}

object TepalRadii {
    val Card = 30.dp
    val Hero = 36.dp
    val PhotoTile = 14.dp
    val LargePhoto = 30.dp
    val BottomBarTop = 30.dp
}

object TepalSizes {
    val MinTouchTarget = 48.dp
    val ButtonHeight = 46.dp

    val BottomBarHeight = 76.dp
    val BottomBarPadding = 8.dp
    val TabIndicatorWidth = 56.dp
    val TabIndicatorHeight = 30.dp
    val TabIcon = 22.dp
    val TabLabelGap = 3.dp

    val TitleRowHeight = 48.dp
    val TitlePaddingStart = 20.dp
    val TitlePaddingTop = 18.dp
    val TitlePaddingEnd = 12.dp
    val TitlePaddingBottom = 6.dp
}

private val LightColors = lightColorScheme(
    primary = TepalColors.Ink,
    onPrimary = TepalColors.Surface,
    primaryContainer = TepalColors.SoftGreen,
    onPrimaryContainer = TepalColors.Ink,
    secondary = TepalColors.ActionGreen,
    onSecondary = TepalColors.Surface,
    secondaryContainer = TepalColors.SoftGreen,
    onSecondaryContainer = TepalColors.ActionGreen,
    tertiary = TepalColors.HeroGreen,
    onTertiary = TepalColors.Surface,
    background = TepalColors.Background,
    onBackground = TepalColors.Ink,
    surface = TepalColors.Background,
    onSurface = TepalColors.Ink,
    surfaceVariant = TepalColors.Surface,
    onSurfaceVariant = TepalColors.MutedText,
    surfaceContainerLowest = TepalColors.Surface,
    surfaceContainerLow = TepalColors.Surface,
    surfaceContainer = TepalColors.Surface,
    surfaceContainerHigh = TepalColors.Surface,
    surfaceContainerHighest = TepalColors.Surface,
    error = TepalColors.AlertRed,
    onError = TepalColors.Surface,
    outline = TepalColors.MutedText,
    outlineVariant = TepalColors.Divider,
)

private val DarkColors = darkColorScheme(
    primary = TepalColors.HeroGreen,
    onPrimary = TepalColors.OnDark,
    primaryContainer = TepalColors.ActionGreen,
    onPrimaryContainer = TepalColors.OnDark,
    secondary = TepalColors.HeroGreen,
    onSecondary = TepalColors.OnDark,
    secondaryContainer = TepalColors.ActionGreen,
    onSecondaryContainer = TepalColors.OnDark,
    tertiary = TepalColors.HeroGreen,
    onTertiary = TepalColors.OnDark,
    background = TepalColors.MediaBackground,
    onBackground = TepalColors.OnDark,
    surface = TepalColors.MediaBackground,
    onSurface = TepalColors.OnDark,
    surfaceVariant = TepalColors.Ink,
    onSurfaceVariant = TepalColors.MutedTextOnDark,
    surfaceContainerLowest = TepalColors.Ink,
    surfaceContainerLow = TepalColors.Ink,
    surfaceContainer = TepalColors.Ink,
    surfaceContainerHigh = TepalColors.Ink,
    surfaceContainerHighest = TepalColors.Ink,
    error = TepalColors.AlertRed,
    onError = TepalColors.OnDark,
    outline = TepalColors.MutedTextOnDark,
    outlineVariant = TepalColors.DividerOnDark,
)

private val PlusJakartaSans = FontFamily(
    Font(R.font.jakarta_extralight, FontWeight.ExtraLight),
    Font(R.font.jakarta_medium, FontWeight.Medium),
    Font(R.font.jakarta_bold, FontWeight.Bold),
)

private fun TextStyle.jakarta(weight: FontWeight) =
    copy(fontFamily = PlusJakartaSans, fontWeight = weight)

private val TepalTypography = with(Typography()) {
    val body = FontWeight.Medium
    val title = FontWeight.Bold
    val number = FontWeight.ExtraLight
    Typography(
        displayLarge = displayLarge.jakarta(number),
        displayMedium = displayMedium.jakarta(number)
            .copy(fontSize = 44.sp, lineHeight = 44.sp, letterSpacing = (-2).sp),
        displaySmall = displaySmall.jakarta(number),
        headlineLarge = headlineLarge.jakarta(title).copy(fontSize = 30.sp, lineHeight = 38.sp),
        headlineMedium = headlineMedium.jakarta(title),
        headlineSmall = headlineSmall.jakarta(title),
        titleLarge = titleLarge.jakarta(title),
        titleMedium = titleMedium.jakarta(title),
        titleSmall = titleSmall.jakarta(title),
        bodyLarge = bodyLarge.jakarta(body),
        bodyMedium = bodyMedium.jakarta(body),
        bodySmall = bodySmall.jakarta(body),
        labelLarge = labelLarge.jakarta(title),
        labelMedium = labelMedium.jakarta(title),
        labelSmall = labelSmall.jakarta(title),
    )
}

private val TepalShapes = Shapes(
    extraSmall = RoundedCornerShape(TepalRadii.PhotoTile),
    small = RoundedCornerShape(TepalRadii.PhotoTile),
    medium = RoundedCornerShape(TepalRadii.PhotoTile),
    large = RoundedCornerShape(TepalRadii.Card),
    extraLarge = RoundedCornerShape(TepalRadii.Hero),
)

@Composable
fun TepalTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = TepalTypography,
        shapes = TepalShapes,
        content = content,
    )
}
