package com.dculus.tepal.feature.swipe

import com.dculus.tepal.core.data.SwipeChoice
import com.dculus.tepal.core.media.MediaItem
import com.dculus.tepal.core.media.isScreenshotFolder
import com.dculus.tepal.core.media.isWhatsApp
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import kotlin.math.abs

/** What the piles need to know about one photo or video. */
internal data class SwipeEntry(
    val id: Long,
    val takenAtMillis: Long,
    val bytes: Long,
    val whatsApp: Boolean = false,
    val screenshot: Boolean = false,
)

/** The items as piles see them, asking once for each folder what it is. */
internal fun entriesOf(items: List<MediaItem>): List<SwipeEntry> {
    val folders = HashMap<String, Pair<Boolean, Boolean>>()
    return items.map { item ->
        val path = item.album.relativePath
        val (whatsApp, screenshot) = folders.getOrPut(path) { isWhatsApp(path) to isScreenshotFolder(path) }
        SwipeEntry(item.id, item.takenAtMillis, item.sizeBytes, whatsApp, screenshot)
    }
}

/** Which pile. [text] is how it is written in a route and in saved state. */
internal sealed interface PileKey {
    val text: String

    data class Month(val month: YearMonth) : PileKey {
        override val text get() = month.toString()
    }

    data object WhatsApp : PileKey {
        override val text = "whatsapp"
    }

    data object Screenshots : PileKey {
        override val text = "screenshots"
    }

    companion object {
        fun of(text: String): PileKey? = when (text) {
            WhatsApp.text -> WhatsApp
            Screenshots.text -> Screenshots
            else -> runCatching { Month(YearMonth.parse(text)) }.getOrNull()
        }
    }
}

internal enum class PileStatus { New, CarryOn, Done }

/**
 * One pile, oldest first in every list. An item can be in a month and also in WhatsApp or Screenshots; what was
 * decided about it counts in both.
 */
internal class Pile(
    val key: PileKey,
    val ids: List<Long>,
    val bytes: Long,
    /** Not yet decided. */
    val undecided: List<Long>,
    /** To go to the bin, once the list is confirmed. */
    val marked: List<Long>,
) {
    val decided get() = ids.size - undecided.size

    val status
        get() = when {
            decided == 0 -> PileStatus.New
            undecided.isEmpty() && marked.isEmpty() -> PileStatus.Done
            else -> PileStatus.CarryOn
        }
}

internal fun pileOf(key: PileKey, entries: List<SwipeEntry>, choices: Map<Long, SwipeChoice>): Pile {
    val sorted = entries.sortedWith(compareBy({ it.takenAtMillis }, { it.id }))
    return Pile(
        key = key,
        ids = sorted.map { it.id },
        bytes = sorted.sumOf { it.bytes },
        undecided = sorted.mapNotNull { entry -> entry.id.takeIf { it !in choices } },
        marked = sorted.mapNotNull { entry -> entry.id.takeIf { choices[it]?.keep == false } },
    )
}

/** The months, newest first, then WhatsApp and Screenshots. Only piles that hold something. */
internal fun pilesOf(entries: List<SwipeEntry>, choices: Map<Long, SwipeChoice>, zone: ZoneId): List<Pile> {
    val months = entries.groupBy { YearMonth.from(Instant.ofEpochMilli(it.takenAtMillis).atZone(zone)) }
        .toSortedMap(reverseOrder())
        .map { (month, inIt) -> pileOf(PileKey.Month(month), inIt, choices) }
    val others = listOf(
        PileKey.WhatsApp to entries.filter { it.whatsApp },
        PileKey.Screenshots to entries.filter { it.screenshot },
    ).filter { it.second.isNotEmpty() }.map { (key, inIt) -> pileOf(key, inIt, choices) }
    return months + others
}

/** The month the large card offers: the newest with something left to decide. */
internal fun heroPile(piles: List<Pile>): Pile? =
    piles.firstOrNull { it.key is PileKey.Month && it.undecided.isNotEmpty() }

/** What "Next month" opens: the next older month with something left, else the newest one. Never [after] again. */
internal fun nextPile(piles: List<Pile>, after: PileKey): Pile? {
    val open = piles.filter { it.key is PileKey.Month && it.undecided.isNotEmpty() && it.key != after }
    val older = if (after is PileKey.Month) {
        open.firstOrNull { (it.key as PileKey.Month).month < after.month }
    } else {
        null
    }
    return older ?: open.firstOrNull()
}

/** What Undo takes back in this pile: the item decided last. */
internal fun lastDecided(pile: Pile, choices: Map<Long, SwipeChoice>): Long? =
    pile.ids.mapNotNull(choices::get).maxWithOrNull(compareBy({ it.atMillis }, { it.id }))?.id

/**
 * The stored choices that can be thrown away.
 *
 * A mark for the bin is done with once the item is in the bin. A choice about an item that is in neither place is only
 * removed when [mayClean] (all photos can be seen and have been read) and its storage is there: otherwise the item
 * may only be out of sight.
 */
internal fun goneChoices(
    choices: Collection<SwipeChoice>,
    library: Set<Long>,
    bin: Set<Long>,
    mounted: Set<String>,
    mayClean: Boolean,
): List<Long> = choices.filter { choice ->
    when {
        choice.id in library -> false
        choice.id in bin -> !choice.keep
        else -> mayClean && library.isNotEmpty() && choice.volume in mounted
    }
}.map { it.id }

/** Dragged this far across the card, or thrown this fast, decides. */
private const val SWIPE_SHARE = 0.35f

/**
 * True to keep, false to bin, null to spring back. [offset] and [velocity] are to the right; [fling] is the speed that
 * counts as a throw, in the same units.
 */
internal fun swipeDecision(offset: Float, velocity: Float, width: Float, fling: Float): Boolean? = when {
    width <= 0f -> null
    // A throw back towards the middle means the person changed their mind.
    abs(velocity) >= fling -> (velocity > 0).takeIf { offset == 0f || (offset > 0) == it }
    abs(offset) >= width * SWIPE_SHARE -> offset > 0
    else -> null
}
