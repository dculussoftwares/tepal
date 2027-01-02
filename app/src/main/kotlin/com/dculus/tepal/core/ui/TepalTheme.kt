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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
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

    /** Under white words on a picture. */
    val PictureShade = Color(0xC7000000)

    /** A switch that is off, as in design 23. */
    val SwitchOff = Color(0xFF7E867A)

    // Not in the design, which has no dark screen with a divider.
    val DividerOnDark = Color(0xFF2C5038)

    // The design's greens and red are too dim to read on the dark backgrounds.
    val LightGreen = Color(0xFF8FE09A)
    val LightRed = Color(0xFFFFB4AB)
    val OnDark = Color(0xFFFFFFFF)

    // The Night theme: neutral, so that only marks and links are green.
    val NightBackground = Color(0xFF0F0F10)
    val NightSurface = Color(0xFF1D1D20)
    val NightRaised = Color(0xFF2C2C30)
    val NightInk = Color(0xFFF4F4F5)
    val NightOnInk = Color(0xFF18181B)
    val NightMutedText = Color(0xFFA9A9B0)
    val NightMutedOnMedia = Color(0xFFB4B4BA)
    val NightDivider = Color(0xFF36363B)
    val NightSoftGreen = Color(0xFF2B3A2F)
    val NightOnSoftGreen = Color(0xFFA6EBAF)
    val NightHero = Color(0xFF1E2B22)
    val NightSwitchOff = Color(0xFF77777F)
    val NightOnRed = Color(0xFF3A0A08)

    // The unfilled part of a progress bar on the hero colour.
    val HeroTrack = Color(0xFF1B6A27)
    val DarkHeroTrack = Color(0xFF12501F)
    val NightHeroTrack = Color(0xFF3B4C40)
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
    /** A named person offered on the Search page, and the most room their name takes. */
    val SuggestedFace = 64.dp
    val SuggestedFaceName = 96.dp
    val LoadingSpinner = 40.dp
    val LoadingStroke = 4.dp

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

internal val DayColors = lightColorScheme(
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

internal val GreenColors = darkColorScheme(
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

internal val NightColors = darkColorScheme(
    primary = TepalColors.NightInk,
    onPrimary = TepalColors.NightOnInk,
    primaryContainer = TepalColors.NightSoftGreen,
    onPrimaryContainer = TepalColors.NightOnSoftGreen,
    secondary = TepalColors.LightGreen,
    onSecondary = TepalColors.NightOnInk,
    secondaryContainer = TepalColors.NightSoftGreen,
    onSecondaryContainer = TepalColors.NightOnSoftGreen,
    tertiary = TepalColors.HeroGreen,
    onTertiary = TepalColors.OnDark,
    background = TepalColors.NightBackground,
    onBackground = TepalColors.NightInk,
    surface = TepalColors.NightBackground,
    onSurface = TepalColors.NightInk,
    surfaceVariant = TepalColors.NightSurface,
    onSurfaceVariant = TepalColors.NightMutedText,
    surfaceContainerLowest = TepalColors.NightSurface,
    surfaceContainerLow = TepalColors.NightSurface,
    surfaceContainer = TepalColors.NightSurface,
    surfaceContainerHigh = TepalColors.NightSurface,
    surfaceContainerHighest = TepalColors.NightSurface,
    error = TepalColors.LightRed,
    onError = TepalColors.NightOnRed,
    outline = TepalColors.NightMutedText,
    outlineVariant = TepalColors.NightDivider,
)

/** The three looks. A [com.dculus.tepal.core.data.ThemeChoice] picks one of them. */
enum class TepalLook {
    Day, Night, Tepal;

    val isDark: Boolean get() = this != Day
}

/**
 * Colours Material has no name for. Day and Tepal share most of them, because the viewer, the bars and the first
 * screens are green in both. Read them with `LocalTepalPalette.current`; `MaterialTheme.colorScheme` has the rest.
 */
@Immutable
data class TepalPalette(
    val look: TepalLook,
    /** The notice bar, the selection bar, badges on photos, and controls that lie on a photo or video. */
    val bar: Color,
    val onBar: Color,
    /** The light button on [bar] or [media]. */
    val lightButton: Color,
    val onLightButton: Color,
    /** Behind a photo or video, in the viewer and the editor. */
    val media: Color,
    val onMedia: Color,
    val mutedOnMedia: Color,
    /** Dims what is behind a sheet, or outside a crop. */
    val scrim: Color,
    val switchOff: Color,
    /** The Clean up card, and the whole of the first screens. */
    val hero: Color,
    val onHero: Color,
    val heroButton: Color,
    val onHeroButton: Color,
    /** The unfilled part of a progress bar on [hero]; [onHero] fills it. */
    val heroTrack: Color,
    /** The card on the first screens. */
    val heroCard: Color,
    val onHeroCard: Color,
    val mutedOnHeroCard: Color,
    val heroCardDivider: Color,
    val heroCardIcon: Color,
    val onHeroCardIcon: Color,
    val heroCardSwitchOff: Color,
    /** The chosen one of Days, Months and Years. */
    val segment: Color,
    val onSegment: Color,
)

internal val DayPalette = TepalPalette(
    look = TepalLook.Day,
    bar = TepalColors.Ink,
    onBar = TepalColors.OnDark,
    lightButton = TepalColors.Background,
    onLightButton = TepalColors.Ink,
    media = TepalColors.MediaBackground,
    onMedia = TepalColors.OnDark,
    mutedOnMedia = TepalColors.MutedTextOnDark,
    scrim = TepalColors.MediaBackground.copy(alpha = 0.62f),
    switchOff = TepalColors.SwitchOff,
    hero = TepalColors.HeroGreen,
    onHero = TepalColors.OnDark,
    heroButton = TepalColors.Surface,
    onHeroButton = TepalColors.Ink,
    heroTrack = TepalColors.HeroTrack,
    heroCard = TepalColors.Surface,
    onHeroCard = TepalColors.Ink,
    mutedOnHeroCard = TepalColors.MutedText,
    heroCardDivider = TepalColors.Divider,
    heroCardIcon = TepalColors.SoftGreen,
    onHeroCardIcon = TepalColors.ActionGreen,
    heroCardSwitchOff = TepalColors.MutedText,
    segment = TepalColors.Ink,
    onSegment = TepalColors.Surface,
)

/** The darker hero green keeps small white text readable. */
internal val GreenPalette = DayPalette.copy(
    look = TepalLook.Tepal,
    hero = TepalColors.ActionGreen,
    heroTrack = TepalColors.DarkHeroTrack,
    segment = TepalColors.ActionGreen,
    onSegment = TepalColors.OnDark,
)

internal val NightPalette = TepalPalette(
    look = TepalLook.Night,
    bar = TepalColors.NightRaised,
    onBar = TepalColors.OnDark,
    lightButton = TepalColors.NightInk,
    onLightButton = TepalColors.NightOnInk,
    media = TepalColors.NightBackground,
    onMedia = TepalColors.OnDark,
    mutedOnMedia = TepalColors.NightMutedOnMedia,
    scrim = Color.Black.copy(alpha = 0.62f),
    switchOff = TepalColors.NightSwitchOff,
    hero = TepalColors.NightHero,
    onHero = TepalColors.NightInk,
    heroButton = TepalColors.NightInk,
    onHeroButton = TepalColors.NightOnInk,
    heroTrack = TepalColors.NightHeroTrack,
    heroCard = TepalColors.NightBackground,
    onHeroCard = TepalColors.NightInk,
    mutedOnHeroCard = TepalColors.NightMutedText,
    heroCardDivider = TepalColors.NightDivider,
    heroCardIcon = TepalColors.NightSoftGreen,
    onHeroCardIcon = TepalColors.NightOnSoftGreen,
    heroCardSwitchOff = TepalColors.NightSwitchOff,
    segment = TepalColors.NightInk,
    onSegment = TepalColors.NightOnInk,
)

val LocalTepalPalette = staticCompositionLocalOf { DayPalette }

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

/** What "Phone's setting" gives: Day, or Tepal when the phone is dark. */
@Composable
fun systemLook(): TepalLook = if (isSystemInDarkTheme()) TepalLook.Tepal else TepalLook.Day

@Composable
fun TepalTheme(look: TepalLook = systemLook(), content: @Composable () -> Unit) {
    val (colors, palette) = when (look) {
        TepalLook.Day -> DayColors to DayPalette
        TepalLook.Night -> NightColors to NightPalette
        TepalLook.Tepal -> GreenColors to GreenPalette
    }
    CompositionLocalProvider(LocalTepalPalette provides palette) {
        MaterialTheme(colorScheme = colors, typography = TepalTypography, shapes = TepalShapes, content = content)
    }
}

/** For the viewer, which is dark in every theme: near black in Night, deep green in the others. */
@Composable
fun TepalMediaTheme(content: @Composable () -> Unit) {
    val night = LocalTepalPalette.current.look == TepalLook.Night
    TepalTheme(if (night) TepalLook.Night else TepalLook.Tepal, content)
}

/** The fill behind the chosen one of Days, Months and Years, and what is written on it. */
@Composable
fun selectedSegmentColors(): Pair<Color, Color> = with(LocalTepalPalette.current) { segment to onSegment }

/** The viewer is dark in every theme, as designed. */
object TepalViewerColors {
    val FavouriteOn = Color(0xFF8FE09A)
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
    val ToolTileRadius = 24.dp
    val ToolCircle = 48.dp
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

/** The theme list and the small picture of each look in it. */
object TepalThemeListSizes {
    val RowHeight = 68.dp
    val RowPadding = 8.dp
    val Preview = 44.dp
    val PreviewRadius = 12.dp
    val PreviewEdge = 1.dp
    val PreviewInset = 7.dp
    val BarWidth = 18.dp
    val BarHeight = 5.dp
    val CardTop = 17.dp
    val CardWidth = 30.dp
    val CardHeight = 17.dp
    val CardRadius = 4.dp
    val Dot = 9.dp
    val DotInset = 5.dp
}

/** The People pages: groups of photos by face. */
object TepalPeopleSizes {
    /** The narrowest a face in the grid gets; three fit beside each other on a phone. */
    val TileMin = 100.dp
    val TileRowGap = 18.dp
    val Face = 100.dp
    val PageFace = 112.dp
    val SheetFace = 72.dp
    val CardFace = 48.dp
    val CardFaceOverlap = 14.dp
    val CardFaceRing = 3.dp
    val ListFace = 48.dp
    val TileText = 14.sp
    val TileLineHeight = 18.sp
    val SectionText = 17.sp
    val SectionTop = 18.dp
    val SectionBottom = 10.dp

    val BigNumber = 54.sp
    val BigNumberLineHeight = 60.sp
    val ProgressHeight = 8.dp

    val RowHeight = 64.dp
    val RowIconCircle = 44.dp
    val RowIcon = 20.dp
    val ChipHeight = 48.dp
    val ChipPadding = 18.dp

    val PairThumbHeight = 82.dp
    val PairThumbGap = 6.dp
    const val PAIR_THUMBS = 3

    val IntroTop = 44.dp
    val IntroFaces = 170.dp
    val IntroFace = 138.dp
    val IntroSideFace = 92.dp
    val IntroOverlap = 18.dp
    val IntroRing = 4.dp
    val IntroIcon = 56.dp
    val IntroSideIcon = 38.dp
    val IntroTitle = 28.sp
    val IntroTitleLineHeight = 34.sp
}

object TepalToolSizes {
    val CardRadius = 26.dp
    val CardTextInset = 6.dp
    val TitleTop = 14.dp
    val ListPadding = 18.dp
    val PictureRadius = 19.dp
    val PictureHeight = 104.dp
    val RowHeight = 64.dp
    val RowCircle = 44.dp
    val RowIcon = 20.dp
}

/** The Albums tab: the three tiles, the row of people and the large covers of My albums. */
object TepalAlbumsHomeSizes {
    val TileRadius = 24.dp
    val TileCircle = 44.dp
    val TileIcon = 20.dp
    val TileGap = 6.dp
    val Face = 72.dp
    val FaceNameMax = 104.dp
    val FaceGap = 12.dp
    val CoverRadius = 26.dp
    /** A cover is a little wider than it is high. */
    const val COVER_ASPECT = 17f / 15f
    val CoverMin = 150.dp
    val CoverRowGap = 14.dp
}

/** Your year: the cards, the controls under them and the card on Tools. The card itself is drawn by its painter. */
object TepalRecapSizes {
    val CardHeight = 580.dp
    val CardLeast = 360.dp
    /** What the controls under the card take, so that most phones show both without scrolling. */
    val Controls = 250.dp
    val CardMarginWide = 40.dp
    val Dot = 8.dp
    val DotWide = 22.dp
    val DotGap = 6.dp
    val ToolCardHeight = 150.dp
    val ShadeTop = 40.dp
    val Shade = Color.Black.copy(alpha = 0.78f)
    const val TOOL_PICTURE_PIXELS = 512
}

/** Swipe to clean: its card on Tools and its pages. */
object TepalSwipeSizes {
    val HeroHeight = 190.dp
    val HeroStackWidth = 152.dp
    val HeroStackHeight = 150.dp
    val HeroPictureWidth = 92.dp
    val HeroPictureHeight = 118.dp
    val HeroPictureRadius = 18.dp
    val HeroPictureStep = 29.dp
    val HeroPictureDrop = 16.dp
    const val HERO_PICTURE_TILT = 12f
    const val HIDE_STACK_AT_FONT_SCALE = 1.5f

    val ChipHeight = 48.dp
    val RowHeight = 76.dp
    val RowPicture = 56.dp
    val RowPictureRadius = 16.dp
    val RowsPadding = 18.dp

    val ProgressHeight = 6.dp
    val CardMaxWidth = 420.dp
    const val CARD_SHAPE = 318f / 440f
    val CardSide = 36.dp
    val NextCardDrop = 14.dp
    const val NEXT_CARD_SCALE = 0.94f
    const val NEXT_CARD_ALPHA = 0.55f
    const val TILT_DEGREES = 8f
    /** The label is fully shown after this share of the card's width. */
    const val LABEL_FULL_AT = 0.2f
    const val SHADE_ALPHA = 0.7f
    val ShadeHeight = 44.dp
    val LabelHeight = 40.dp
    /** Per second: a throw at least this fast decides. */
    val Fling = 800.dp

    val BigButton = 68.dp
    val SmallButton = 52.dp
    val BigButtonIcon = 28.dp
    val ButtonGap = 6.dp
    val ButtonTextMin = 8.sp

    val ReviewBadge = 28.dp
    val ReviewBadgeIcon = 16.dp

    val DoneTop = 56.dp
    val DoneMark = 76.dp
    val DoneMarkIcon = 36.dp
    val DoneNumber = 96.sp
    val DoneNumberMin = 40.sp
    val DoneTextWidth = 300.dp
    val DoneButtonStroke = 1.5.dp
    val RatingCircle = 44.dp
}

/** Private share: the photos over the sheet of switches. */
object TepalShareSizes {
    val PreviewRadius = 26.dp
    val PreviewGap = 8.dp
    val MinPreview = 220.dp
    val SidePanelWidth = 360.dp
    val RowHeight = 64.dp
    val RowCircle = 44.dp
    val RowIcon = 20.dp
    val Outline = 2.dp
    val OutlineDash = 6.dp
    /** The most of the screen's height the sheet takes. */
    const val PANEL_SHARE = 0.66f
}

/** "On this day": the row on Photos, its card on Tools and the story. */
object TepalMemorySizes {
    val CardWidth = 128.dp
    val CardHeight = 156.dp
    val CardRadius = 24.dp
    val ToolCardHeight = 150.dp
    val ToolCardRadius = 26.dp
    val ShadeTop = 40.dp
    /** Behind white words on a photo. */
    val Shade = Color.Black.copy(alpha = 0.78f)
    const val MOST_CARD_SCALE = 1.5f
    const val OFF_ALPHA = 0.5f

    val BarsTop = 14.dp
    val BarsSide = 16.dp
    val BarGap = 5.dp
    val BarHeight = 4.dp
    val BarRadius = 2.dp
    const val BAR_TRACK_ALPHA = 0.4f
    val HeaderStart = 20.dp
    val HeaderEnd = 8.dp
    val TextSide = 24.dp
    val ButtonsSide = 20.dp
    val ButtonsBottom = 24.dp
    val TopShade = 190.dp
    val BottomShade = 360.dp
    val TopShadeColor = Color.Black.copy(alpha = 0.72f)
    val BottomShadeColor = Color.Black.copy(alpha = 0.84f)
    /** Below this height the big number is smaller. */
    val CompactHeight = 560.dp
    val Swipe = 48.dp
    val BigNumber = 104.sp
    val SmallNumber = 56.sp
    val YearsText = 22.sp
    val PlaceText = 28.sp
    val PlaceLineHeight = 34.sp
    val PlayButton = 72.dp
}

/** Copying the text in a photo. */
object TepalPhotoTextSizes {
    val PreviewPadding = PaddingValues(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 14.dp)
    val PanelPadding = PaddingValues(start = 20.dp, top = 18.dp, end = 20.dp, bottom = 14.dp)
    val Title = 18.sp
    val TitleLineHeight = 24.sp
    val Label = 14.sp
    val LineRadius = 3.dp
    val LineEdge = 2.dp
    val ProgressHeight = 6.dp

    /** The most of the screen's height that the panel takes. */
    const val PANEL_SHARE = 0.52f
    const val MARKED_ALPHA = 0.45f
    const val CHOSEN_ALPHA = 0.6f
    const val LEFT_ALPHA = 0.22f
}

/** The Search page and search by description. */
object TepalDescribeSizes {
    const val PLACES_ACROSS = 3
    /** From this font scale on, place names need more room. */
    const val LARGE_TEXT = 1.5f
    val PlaceHeight = 96.dp
    val PlaceNameTop = 30.dp
    val OnlyMatchHeight = 300.dp

    val RowHeight = 64.dp
    val RowCircle = 44.dp
    val RowIcon = 20.dp

    val PictureWidth = 104.dp
    val PictureHeight = 130.dp
    val PictureEdge = 4.dp
    val PictureIcon = 40.dp
    /** How far the outer pictures go behind the middle one. */
    val PictureAside = 11.dp
    const val PICTURE_TILT = 9f
    val ExampleWidth = 262.dp
    val ExampleHeight = 50.dp
    val IntroTitle = 28.sp
    val IntroTitleLineHeight = 34.sp
}

/** Make clearer: the photo with its line, and the panel below it. */
object TepalClearerSizes {
    val HeaderPadding = PaddingValues(start = 4.dp, top = 12.dp, end = 16.dp, bottom = 4.dp)
    val CardPadding = PaddingValues(start = 16.dp, top = 12.dp, end = 16.dp, bottom = 14.dp)
    val PanelPadding = PaddingValues(start = 20.dp, top = 18.dp, end = 20.dp, bottom = 16.dp)
    val SidePanelWidth = 340.dp
    val TitleText = 18.sp
    val TitleLineHeight = 24.sp
    val NoteIcon = 16.dp

    val Line = 3.dp
    val ChipHeight = 32.dp
    val ChipText = 13.sp

    val Overview = 72.dp
    val OverviewRadius = 12.dp
    val OverviewFrame = 2.dp

    /** The squares the card's picture is drawn with, on each side of its line. */
    val ArtCoarse = 9.dp
    val ArtFine = 1.dp
    val ArtHandle = 20.dp

    const val CHIP_ALPHA = 0.86f
    const val PANEL_HEIGHT_SHARE = 0.55f
}
