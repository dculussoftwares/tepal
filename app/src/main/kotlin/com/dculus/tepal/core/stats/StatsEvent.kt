package com.dculus.tepal.core.stats

/**
 * Everything Tepal can ever count. A parameter is always an enum, so a file name, an album name, a path or anything
 * else a person typed or photographed cannot be passed, even by mistake. `docs/ANALYTICS.md` lists each value.
 */
sealed interface StatsEvent {
    data class ScreenOpened(val screen: Screen) : StatsEvent

    data class FeatureUsed(val feature: Feature, val count: CountRange = CountRange.One) : StatsEvent

    data class ErrorSeen(val error: ErrorType, val count: CountRange = CountRange.One) : StatsEvent
}

enum class Screen {
    Photos,
    Albums,
    AllAlbums,
    Album,
    AddPhotos,
    CopyMove,
    Viewer,
    Details,
    Editor,
    Bin,
    Settings,
    CleanUp,
    Places,
    Search,
    VideoEditor,
    Tools,
    Swipe,
    OnThisDay,
    Recap,
    PrivateShare,
    PhotoText,
    Clearer,
}

enum class Feature {
    Copy,
    Move,
    NewAlbum,
    EditSaved,
    Favourite,
    Share,
    Delete,
    Restore,
    Rename,
    RemoveLocation,
    VideoTrimmed,
    VideoMadeSmaller,
    FrameSaved,
    SwipeCleaned,
    PrivateShared,
    RecapShared,
    TextCopied,
    MadeClearer,
}

enum class ErrorType {
    NoSpace,
    NoMemory,
    StorageRemoved,
    SourceMissing,
    SourceChanged,
    Unreadable,
    CouldNotWrite,
    NotVerified,
    LocationHidden,
    CouldNotBin,
    FolderNotAllowed,
    AlreadyThere,
    Interrupted,
    NameTaken,
    Other,
}

/** How many, only roughly: an exact number could tell one library from another. */
enum class CountRange(internal val label: String) {
    One("1"),
    TwoToNine("2-9"),
    TenTo99("10-99"),
    HundredTo999("100-999"),
    ThousandOrMore("1000+"),
    ;

    companion object {
        fun of(count: Int): CountRange = when {
            count < 2 -> One
            count < 10 -> TwoToNine
            count < 100 -> TenTo99
            count < 1_000 -> HundredTo999
            else -> ThousandOrMore
        }
    }
}

/** An event in the words Firebase takes. */
internal data class Payload(val name: String, val params: Map<String, String>)

internal fun StatsEvent.payload(): Payload = when (this) {
    // Not Firebase's screen_view: it drops that one unless it has seen the activity resume, which it has not when
    // it starts in the middle of a session.
    is StatsEvent.ScreenOpened -> Payload("screen_opened", mapOf("screen" to screen.id))
    is StatsEvent.FeatureUsed -> Payload("feature_used", mapOf("feature" to feature.id, "count" to count.label))
    is StatsEvent.ErrorSeen -> Payload("error_seen", mapOf("error" to error.id, "count" to count.label))
}

private val Enum<*>.id: String
    get() = name.replace(Regex("(?<=[a-z])(?=[A-Z])"), "_").lowercase()
