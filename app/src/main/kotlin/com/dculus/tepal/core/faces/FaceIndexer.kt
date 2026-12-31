package com.dculus.tepal.core.faces

import com.dculus.tepal.core.data.FaceLink
import com.dculus.tepal.core.data.FacePerson
import com.dculus.tepal.core.data.FaceSpot
import com.dculus.tepal.core.data.NotSame
import com.dculus.tepal.core.media.MediaItem

/** Brings saved faces and the photos that can be seen now together. [items] are newest first, and stay so. */
internal fun indexOf(
    items: List<MediaItem>,
    spots: List<FaceSpot>,
    people: List<FacePerson>,
    links: List<FaceLink>,
    notSame: List<NotSame>,
): FaceIndex {
    val rows = people.associateBy { it.id }
    val inPhotos = HashMap<Long, MutableList<FaceSpot>>()
    for (spot in spots) if (spot.personId in rows) inPhotos.getOrPut(spot.photoId) { ArrayList(2) } += spot
    val photosOf = HashMap<Long, MutableList<MediaItem>>()
    val shown = HashMap<Long, Pair<MediaItem, FaceSpot>>()
    for (item in items) {
        for (spot in inPhotos[item.id] ?: continue) {
            val photos = photosOf.getOrPut(spot.personId) { ArrayList() }
            // A collage can have the same person twice.
            if (photos.lastOrNull() !== item) photos += item
            val best = shown[spot.personId]
            if (best == null || better(spot, best.second, rows.getValue(spot.personId).mainPhotoId)) {
                shown[spot.personId] = item to spot
            }
        }
    }
    val all = photosOf.map { (id, photos) ->
        val (item, spot) = shown.getValue(id)
        Person(id, rows.getValue(id).name, FaceCrop(item, spot.left, spot.top, spot.right, spot.bottom), photos)
    }.sortedWith(compareBy<Person> { it.name == null }.thenByDescending { it.items.size }.thenBy { it.id })
    val (hidden, visible) = all.partition { rows.getValue(it.id).hidden }
    val listed = visible.filter { it.name != null || it.items.size >= Grouping.SHOWN_FROM }
    val byId = listed.associateBy { it.id }
    val answered = notSame.mapTo(HashSet()) { PersonPair.of(it.low, it.high) }
    return FaceIndex(
        people = listed,
        hidden = hidden,
        pairs = links.sortedByDescending { it.likeness }.mapNotNull { link ->
            val one = byId[link.low] ?: return@mapNotNull null
            val other = byId[link.high] ?: return@mapNotNull null
            if (PersonPair.of(link.low, link.high) in answered) return@mapNotNull null
            // The list has named people first, then the larger group.
            if (isBefore(one, other)) SamePair(one, other) else SamePair(other, one)
        },
        inPhoto = buildMap<Long, MutableSet<Long>> {
            for (person in listed) for (item in person.items) getOrPut(item.id) { HashSet(2) } += person.id
        },
        ready = true,
    )
}

private fun better(spot: FaceSpot, best: FaceSpot, main: Long?): Boolean {
    if ((spot.photoId == main) != (best.photoId == main)) return spot.photoId == main
    if (spot.good != best.good) return spot.good
    return spot.quality > best.quality
}

private fun isBefore(a: Person, b: Person): Boolean = when {
    (a.name != null) != (b.name != null) -> a.name != null
    a.items.size != b.items.size -> a.items.size > b.items.size
    else -> a.id < b.id
}
