package com.dculus.tepal.core.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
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

    /** A switch that is off, as in design 23. */
    val SwitchOff = Color(0xFF7E867A)

    // Not in the design, which has no dark screen with a divider.
    val DividerOnDark = Color(0xFF2C5038)

    // The design's greens and red are too dim to read on the dark backgrounds.
    val LightGreen = Color(0xFF8FE09A)
    val LightRed = Color(0xFFFFB4AB)
    val OnDark = Color(0xFFFFFFFF)
}

/** The colours words on a photo can have. They are saved into pictures, so they do not follow the theme. */
object TepalTextColors {
    val White = Color(0xFFFFFFFF)
    val Black = Color(0xFF111111)
    val Yellow = Color(0xFFFFD54F)
    val Red = Color(0xFFE53935)
    val Green = Color(0xFF2F9A3C)
    val Blue = Color(0xFF1E88E5)
}

object TepalRadii {
    val Card = 30.dp
    val LargeTile = 20.dp
    val Cover = 20.dp
    val SmallTile = 12.dp
    val IconBox = 22.dp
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

    val Space4 = 4.dp
    val Space8 = 8.dp
    val Space10 = 10.dp
    val Space12 = 12.dp
    val Space14 = 14.dp
    val Space16 = 16.dp
    val Space20 = 20.dp
    val Space24 = 24.dp
    val Space28 = 28.dp

    val Icon = 24.dp
    val ButtonIcon = 18.dp
    val ButtonPadding = 16.dp
    val Divider = 1.dp

    /** The side margin of screen content. */
    val ScreenPadding = 20.dp

    /** Tight spacing for sharp-cornered photo grids. */
    val TileGap = 2.dp
    val PhotoGridPadding = 2.dp
    val PhotoGridHeaderInset = ScreenPadding - PhotoGridPadding
    val TileTarget = 110.dp
    val BadgeHeight = 20.dp
    val BadgeInset = 6.dp
    val BadgeIcon = 12.dp

    val SwitchHeight = 48.dp
    val SwitchTrackInset = 2.dp
    val SwitchPadding = 4.dp

    val MonthTileHeight = 82.dp
    val MonthTileGap = 6.dp
    val YearCoverWidth = 150.dp
    val YearCoverHeight = 104.dp

    val ScrollerThumbWidth = 6.dp

    /** Cards for the empty and refused screens. */
    val MessageCardTop = 90.dp
    val MessageCardPadding = 24.dp
    val MessageCardPaddingTop = 34.dp
    val MessageIconBox = 72.dp
    val MessageIcon = 34.dp

    val WelcomeTop = 60.dp
    val WelcomeMark = 72.dp
    val WelcomePointIconBox = 40.dp
    val WelcomePointIcon = 20.dp
    /** Less height than this, as with a keyboard on a phone held sideways, has no room for a title. */
    val ShortHeight = 200.dp

    /** Keeps lines readable on wide screens. */
    val ContentMaxWidth = 560.dp
}

internal val LightColors = lightColorScheme(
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

internal val DarkColors = darkColorScheme(
    primary = TepalColors.LightGreen,
    onPrimary = TepalColors.MediaBackground,
    primaryContainer = TepalColors.ActionGreen,
    onPrimaryContainer = TepalColors.OnDark,
    secondary = TepalColors.LightGreen,
    onSecondary = TepalColors.MediaBackground,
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
    error = TepalColors.LightRed,
    onError = TepalColors.MediaBackground,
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
        // The welcome headline.
        displayLarge = displayLarge.jakarta(number)
            .copy(fontSize = 42.sp, lineHeight = 45.sp, letterSpacing = (-1.6).sp),
        displayMedium = displayMedium.jakarta(number)
            .copy(fontSize = 44.sp, lineHeight = 44.sp, letterSpacing = (-2).sp),
        // Year numbers and the shared-items count.
        displaySmall = displaySmall.jakarta(number)
            .copy(fontSize = 52.sp, lineHeight = 56.sp, letterSpacing = (-2).sp),
        headlineLarge = headlineLarge.jakarta(title).copy(fontSize = 30.sp, lineHeight = 38.sp),
        headlineMedium = headlineMedium.jakarta(title),
        headlineSmall = headlineSmall.jakarta(title),
        titleLarge = titleLarge.jakarta(title),
        titleMedium = titleMedium.jakarta(title).copy(lineHeight = 20.sp),
        titleSmall = titleSmall.jakarta(title),
        bodyLarge = bodyLarge.jakarta(body).copy(fontSize = 15.sp, lineHeight = 22.sp),
        bodyMedium = bodyMedium.jakarta(body),
        bodySmall = bodySmall.jakarta(body).copy(fontSize = 13.sp, lineHeight = 17.sp),
        labelLarge = labelLarge.jakarta(title).copy(fontSize = 15.sp),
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

/** The fill behind the chosen one of Days, Months and Years: ink when light, green when dark, as designed. */
@Composable
fun selectedSegmentColors(): Pair<Color, Color> {
    val colors = MaterialTheme.colorScheme
    return if (colors.background.luminance() > 0.5f) {
        colors.primary to colors.onPrimary
    } else {
        colors.secondaryContainer to colors.onSecondaryContainer
    }
}

/** The welcome screen is green in both themes; the darker green keeps its small white text readable in the dark. */
@Composable
fun heroColor(): Color =
    if (MaterialTheme.colorScheme.background.luminance() > 0.5f) TepalColors.HeroGreen else TepalColors.ActionGreen

/** The viewer is dark in both themes, as designed. */
object TepalViewerColors {
    val FavouriteOn = Color(0xFF8FE09A)
    val Scrim = TepalColors.MediaBackground.copy(alpha = 0.62f)
    val SliderTrack = TepalColors.OnDark
}

object TepalViewerSizes {
    val FrameMargin = 16.dp
    val FrameTopGap = 16.dp
    val PageSpacing = 16.dp

    val TopBarStart = 4.dp
    val TopBarEnd = 12.dp
    val TopBarTop = 12.dp
    val TitleText = 15.sp
    val TitleLineHeight = 20.sp
    val SubtitleText = 13.sp
    val SubtitleLineHeight = 17.sp

    val TopIcon = 22.dp
    val PillIcon = 18.dp
    val CircleIcon = 20.dp
    val PillHorizontalPadding = 16.dp
    val PillIconGap = 8.dp
    val PillTextSize = 15.sp
    val SmallPillHeight = 44.dp
    val SmallPillTextSize = 14.sp
    val ButtonStroke = 1.5.dp
    val ButtonGap = 10.dp
    val BottomBarMargin = 20.dp
    val BottomBarBottom = 28.dp

    val StripHeight = 64.dp
    val StripGap = 6.dp
    val StripItemWidth = 34.dp
    val StripItemHeight = 46.dp
    val StripItemRadius = 8.dp
    val StripCurrentWidth = 48.dp
    val StripCurrentHeight = 58.dp
    val StripCurrentRadius = 12.dp
    val StripRing = 3.dp

    val SeekThumb = 16.dp
    val SeekTrack = 6.dp
    val PlayButton = 72.dp
    val PlayIcon = 28.dp

    val SheetHandleWidth = 40.dp
    val SheetHandleHeight = 4.dp
    val SheetHandleTop = 10.dp
    val SheetHandleBottom = 14.dp
    val SheetPadding = 20.dp
    val SheetBottom = 28.dp
    val SheetButtonGap = 18.dp
    val SheetTitleText = 20.sp
    val SheetTitleLineHeight = 26.sp
    val RowMinHeight = 60.dp
    val RowGap = 12.dp
    val RowIconCircle = 44.dp
    val ActionCircle = 52.dp
    val CardRadius = 22.dp
    val CardPadding = 14.dp
    val HistogramHeight = 44.dp
    val DetailsBackdropHeight = 180.dp
    val MoreBackdropHeight = 226.dp

    val NoticeMinHeight = 56.dp
    val NoticeMargin = 16.dp
    val NoticeBottom = 24.dp

    /** Below this height there is no room for the film strip, as in landscape. */
    val CompactHeight = 560.dp
    /** From this width the viewer's buttons share one line even at large text. */
    val OneLineWidth = 600.dp
}

object TepalEditorSizes {
    val TopBarPadding = PaddingValues(start = 4.dp, top = 12.dp, end = 16.dp, bottom = 4.dp)
    val TopBarGap = 4.dp
    val PreviewPadding = PaddingValues(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 14.dp)
    val CropInset = 9.dp
    val HandleReach = 28.dp
    val FrameStroke = 3.dp
    val PanelPadding = PaddingValues(start = 20.dp, top = 10.dp, end = 20.dp, bottom = 8.dp)
    val PanelHeaderHeight = 52.dp
    val SidePanelWidth = 340.dp
    val ChipsTop = 14.dp
    val ChipGap = 6.dp
    val ChipPadding = 8.dp
    val ChipText = 13.sp

    /** Both tools take the same room, so the photo does not jump when switching between them. */
    val PanelContentHeight = 200.dp
    val SliderThumb = 16.dp
    val SliderTrack = 8.dp
    val TabsSide = 8.dp
    val SheetGap = 12.dp
    val SheetButtonGap = 10.dp

    val FilterTile = 64.dp
    val FilterRing = 3.dp
    val Swatch = 28.dp
    val SwatchRing = 3.dp
    val SwatchEdge = 1.dp
    val SelectionStroke = 1.5.dp
    val SelectionDash = 6.dp
    val TextHitSlack = 16.dp

    /** In pixels: the one small picture every filter tile is drawn from. */
    const val FILTER_SOURCE_PIXELS = 192
    const val PANEL_HEIGHT_SHARE = 0.55f
    const val STACK_TITLE_AT_FONT_SCALE = 1.5f
    const val SAVING_ALPHA = 0.8f
    const val DISABLED_ALPHA = 0.45f
}

object TepalSettingsSizes {
    val RowHeight = 57.dp
    val CardPadding = 2.dp
}

/** Albums and the transfer bar. */
object TepalAlbumSizes {
    val CardRadius = 22.dp
    val CardCoverRadius = 16.dp
    val CardPadding = 8.dp
    val CardPaddingBottom = 10.dp
    val CardTextInset = 4.dp
    val CardGap = 10.dp
    /** The widest a cover card wants to be; wider screens get more columns. */
    val CardTarget = 110.dp
    val ListCover = 44.dp
    val ListCoverRadius = 12.dp
    val ListRowHeight = 60.dp
    val ListPadding = 18.dp
    val IconCircle = 40.dp
    val RadioSize = 26.dp
    val RadioBorder = 2.dp
    val ChipHeight = 48.dp
    val ActionHeight = 46.dp
    val FieldHeight = 50.dp
    /** The picker's list never takes more of the screen than this, so its buttons stay in view. */
    const val PickerListShare = 0.6f
    val HeaderStart = 6.dp
    val ProgressHeight = 6.dp
    /** A long result stays scrollable rather than covering the screen. */
    val BarMaxHeight = 260.dp
}

/** Clean up and its card on Albums (design 14). */
object TepalCleanUpSizes {
    val CardPaddingStart = 24.dp
    val CardPadding = 18.dp
    /** Bold text this large may be white on the hero green; the design's 15 is too small to read there. */
    val CardTitle = 19.sp
    val Heart = 16.dp
    val Badge = 24.dp
}

/** Selecting (design 07) and the bin (design 19). */
object TepalSelectionSizes {
    val Ring = 3.dp
    val Check = 26.dp
    val CheckIcon = 16.dp
    val CheckInset = 6.dp
    val HeaderStart = 6.dp
    val HeaderIcon = 22.dp
    val TitleText = 20.sp
    val TitleLineHeight = 25.sp

    val BarMargin = 16.dp
    val BarBottom = 5.dp
    val BarPaddingHorizontal = 8.dp
    val BarPaddingVertical = 4.dp
    val BarRadius = 33.dp
    val BarAction = 58.dp
    val BarIcon = 20.dp
    val BarText = 13.sp
    val BarGap = 3.dp

    val AutoScrollEdge = 72.dp
    /** Per second, with the finger at the edge or beyond it. */
    val AutoScrollSpeed = 1_200.dp

    val CardPaddingHorizontal = 22.dp
    val CardPaddingVertical = 12.dp
    val BigNumberText = 60.sp
    val BigNumberLineHeight = 62.sp
    /** The words beside the number go under it when they would get less than this. */
    val BigNumberWidth = 160.dp
    val BinBarTop = 14.dp
    val BinBarBottom = 14.dp
}

/** Trimming a video and making a smaller copy. */
object TepalVideoSizes {
    val StripHeight = 64.dp
    val HandleTarget = 48.dp
    val HandleWidth = 16.dp
    val HandleRadius = 8.dp
    val GripHeight = 20.dp
    val Frame = 3.dp
    /** The player keeps at least this much height, also with large text. */
    val PlayerMinHeight = 200.dp
    const val DIM_ALPHA = 0.7f
}
