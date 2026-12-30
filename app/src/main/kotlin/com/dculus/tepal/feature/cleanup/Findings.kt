package com.dculus.tepal.feature.cleanup

import com.dculus.tepal.core.data.PhotoPrint

/** 100 MB as Android writes sizes. */
internal const val LARGE_VIDEO_BYTES = 100_000_000L
internal const val OLD_SCREENSHOT_MILLIS = 30L * 24 * 60 * 60 * 1000
internal const val NEAR_MILLIS = 5L * 60 * 1000
private const val MAX_DISTANCE = 10
private const val MAX_COLOUR_STEP = 24

/** More groups than this are never open at once, so a flood of photos with one time cannot make grouping slow. */
private const val MAX_OPEN = 256

/** What grouping needs to know about one photo or video. */
internal data class Shot(
    val id: Long,
    val isVideo: Boolean,
    val takenAtMillis: Long,
    val hasDateTaken: Boolean,
    val sizeBytes: Long,
    val width: Int,
    val height: Int,
    val isFavourite: Boolean,
    val isScreenshot: Boolean,
)

/** In [exact] and [lookAlikes] every group has at least two, the best one first. */
internal data class Findings(
    val exact: List<List<Shot>> = emptyList(),
    val lookAlikes: List<List<Shot>> = emptyList(),
    val screenshots: List<Shot> = emptyList(),
    val videos: List<Shot> = emptyList(),
) {
    val isEmpty get() = exact.isEmpty() && lookAlikes.isEmpty() && screenshots.isEmpty() && videos.isEmpty()

    /** The groups of which one should be kept. */
    val groups get() = exact + lookAlikes
}

/** Whether a folder path, as MediaStore writes it, is or is inside a screenshots folder. */
internal fun isScreenshotFolder(relativePath: String): Boolean =
    relativePath.split('/').any { it.equals("Screenshots", ignoreCase = true) }

/** Favourite first, then most pixels, then largest file, then earliest. */
internal val bestFirst: Comparator<Shot> = compareByDescending<Shot> { it.isFavourite }
    .thenByDescending { it.width.toLong() * it.height }
    .thenByDescending { it.sizeBytes }
    .thenBy { it.takenAtMillis }
    .thenBy { it.id }

/** The files worth hashing: only files of the same size can be the same. */
internal fun sameSize(shots: List<Shot>): List<Shot> =
    shots.filter { it.sizeBytes > 0 }.groupBy { it.sizeBytes }.values.filter { it.size > 1 }.flatten()

/**
 * @param prints by id, only those that still match their file.
 * @param digests by id, of the files in [sameSize] read so far.
 */
internal fun findings(
    shots: List<Shot>,
    prints: Map<Long, PhotoPrint>,
    digests: Map<Long, String>,
    nowMillis: Long,
): Findings {
    val exact = sameSize(shots)
        .filter { it.id in digests }
        .groupBy { it.sizeBytes to digests.getValue(it.id) }
        .values
        .filter { it.size > 1 }
        .map { it.sortedWith(bestFirst) }
        .sortedByDescending { group -> group.maxOf { it.takenAtMillis } }
    // Of identical files only the best is compared, or they would be listed twice.
    val spare = exact.flatMapTo(HashSet()) { group -> group.drop(1).map { it.id } }
    return Findings(
        exact = exact,
        lookAlikes = lookAlikes(shots.filter { it.id !in spare }, prints),
        screenshots = shots
            .filter { !it.isVideo && it.isScreenshot }
            .filter { it.takenAtMillis > 0 && it.takenAtMillis < nowMillis - OLD_SCREENSHOT_MILLIS }
            .sortedByDescending { it.takenAtMillis },
        videos = shots
            .filter { it.isVideo && it.sizeBytes >= LARGE_VIDEO_BYTES }
            .sortedWith(compareByDescending<Shot> { it.sizeBytes }.thenBy { it.id }),
    )
}

private class Open(val first: Shot, val print: PhotoPrint) {
    val members = mutableListOf(first)
    var lastAt = first.takenAtMillis
}

/**
 * Photos taken close together that look nearly the same. Each must be near in time to the one before it in the group
 * and look like the first one, so a slow change cannot chain unlike photos together. Screenshots are left out: pages
 * of text look alike to a hash while saying different things.
 */
private fun lookAlikes(shots: List<Shot>, prints: Map<Long, PhotoPrint>): List<List<Shot>> {
    val candidates = shots
        .filter { !it.isVideo && !it.isScreenshot && it.hasDateTaken && it.width > 0 && it.height > 0 }
        .filter { prints[it.id]?.hasDetail() == true }
        .sortedWith(compareBy<Shot> { it.takenAtMillis }.thenBy { it.id })
    val open = ArrayDeque<Open>()
    val closed = ArrayList<Open>()
    for (shot in candidates) {
        val print = prints.getValue(shot.id)
        val each = open.iterator()
        var found: Open? = null
        var nearest = MAX_DISTANCE + 1
        while (each.hasNext()) {
            val group = each.next()
            if (shot.takenAtMillis - group.lastAt > NEAR_MILLIS) {
                closed += group
                each.remove()
                continue
            }
            val distance = distance(print, group.print)
            if (distance < nearest && sameShape(shot, group.first) && sameColour(print.colour, group.print.colour)) {
                found = group
                nearest = distance
            }
        }
        if (found != null) {
            found.members += shot
            found.lastAt = shot.takenAtMillis
        } else {
            open.addLast(Open(shot, print))
            if (open.size > MAX_OPEN) closed += open.removeFirst()
        }
    }
    closed += open
    return closed
        .filter { it.members.size > 1 }
        .sortedByDescending { it.lastAt }
        .map { it.members.sortedWith(bestFirst) }
}

/** Unreadable photos have no hashes, and flat ones have none that mean anything. */
private fun PhotoPrint.hasDetail() = across != null && down != null && (across != 0L || down != 0L)

private fun distance(a: PhotoPrint, b: PhotoPrint): Int =
    java.lang.Long.bitCount(a.across!! xor b.across!!) + java.lang.Long.bitCount(a.down!! xor b.down!!)

private fun sameShape(a: Shot, b: Shot) = a.width.compareTo(a.height) == b.width.compareTo(b.height)

private fun sameColour(a: Int, b: Int): Boolean =
    listOf(16, 8, 0).all { kotlin.math.abs((a shr it and 0xFF) - (b shr it and 0xFF)) <= MAX_COLOUR_STEP }

/** What the card on Albums adds up: extra copies and old screenshots, without favourites or the kept ones. */
internal fun Findings.suggested(): List<Shot> {
    val kept = groups.mapTo(HashSet()) { it.first().id }
    return (groups.flatMap { it.drop(1) } + screenshots)
        .filter { !it.isFavourite && it.id !in kept }
        .distinctBy { it.id }
}

/**
 * [selected] after "Select all but the best" on [group]: the best and favourites are let go and the rest selected.
 * A file that is the last one unselected in another group is passed over, so no group is ever emptied this way.
 */
internal fun selectAllButBest(group: List<Shot>, groups: List<List<Shot>>, selected: Set<Long>): Set<Long> {
    val result = HashSet(selected)
    group.forEachIndexed { i, shot -> if (i == 0 || shot.isFavourite) result.remove(shot.id) }
    val member = HashMap<Long, MutableList<List<Shot>>>()
    for (other in groups) for (shot in other) member.getOrPut(shot.id) { mutableListOf() } += other
    group.drop(1).filter { !it.isFavourite }.forEach { shot ->
        val last = member[shot.id].orEmpty().any { other -> other.all { it.id == shot.id || it.id in result } }
        if (!last) result += shot.id
    }
    return result
}

/** How many groups have every one selected, so that nothing of them would remain. */
internal fun emptiedGroups(groups: List<List<Shot>>, selected: Set<Long>): Int =
    groups.count { group -> group.all { it.id in selected } }
