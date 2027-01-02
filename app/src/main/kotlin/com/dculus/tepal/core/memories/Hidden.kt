package com.dculus.tepal.core.memories

import com.dculus.tepal.core.faces.FaceIndex
import com.dculus.tepal.core.media.AlbumKey
import com.dculus.tepal.core.media.MediaItem
import com.dculus.tepal.core.places.PlaceName
import java.time.LocalDate
import java.time.ZoneId

/**
 * Something the person does not want among their memories.
 *
 * @property key says which one it is; see the makers below.
 * @property label what Settings calls it. Empty for a day, which is worded from [key].
 * @property ids the photos it covered when it was hidden. A place or a person stays hidden for these even when
 *   location access is taken back or face groups are turned off.
 */
data class HiddenThing(val kind: Kind, val key: String, val label: String = "", val ids: Set<Long> = emptySet()) {
    enum class Kind { Day, Person, Place, Album }

    companion object {
        fun day(date: LocalDate) = HiddenThing(Kind.Day, date.toString())

        fun album(album: AlbumKey, name: String) = HiddenThing(Kind.Album, albumKey(album), name)

        fun place(name: PlaceName, ids: Set<Long>) = HiddenThing(Kind.Place, placeKey(name), name.label, ids)

        fun person(id: Long, name: String, ids: Set<Long>) = HiddenThing(Kind.Person, id.toString(), name, ids)

        internal fun albumKey(album: AlbumKey) = "${album.volume}|${album.relativePath}"

        /** Not the place's id, which changes with the list of places. */
        internal fun placeKey(name: PlaceName) =
            with(name.place) { "$countryCode|${region.orEmpty()}|$town" }
    }
}

/** [items] without everything covered by [hidden]. */
internal fun List<MediaItem>.without(
    hidden: List<HiddenThing>,
    zone: ZoneId,
    names: Map<Long, PlaceName>,
    faces: FaceIndex,
): List<MediaItem> {
    if (hidden.isEmpty()) return this
    val byKind = hidden.groupBy { it.kind }
    fun keys(kind: HiddenThing.Kind) = byKind[kind].orEmpty().mapTo(HashSet()) { it.key }
    val days = byKind[HiddenThing.Kind.Day].orEmpty().mapNotNullTo(HashSet()) {
        runCatching { LocalDate.parse(it.key) }.getOrNull()
    }
    val albums = keys(HiddenThing.Kind.Album)
    val places = keys(HiddenThing.Kind.Place)
    val ids = hidden.flatMapTo(HashSet()) { it.ids }
    // By name too: face groups that were made again number people differently.
    val people = byKind[HiddenThing.Kind.Person].orEmpty().flatMapTo(HashSet()) { thing ->
        (faces.people + faces.hidden)
            .filter { it.id.toString() == thing.key || it.name.equals(thing.label, ignoreCase = true) }
            .map { it.id }
    }
    return filterNot { item ->
        item.id in ids ||
            (days.isNotEmpty() && item.dateIn(zone) in days) ||
            (albums.isNotEmpty() && HiddenThing.albumKey(item.album) in albums) ||
            (places.isNotEmpty() && names[item.id]?.let(HiddenThing::placeKey) in places) ||
            (people.isNotEmpty() && faces.inPhoto[item.id].orEmpty().any { it in people })
    }
}
