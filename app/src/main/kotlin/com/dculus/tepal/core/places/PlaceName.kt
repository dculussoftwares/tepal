package com.dculus.tepal.core.places

/**
 * A place in the words shown to the person: "Munnar, Kerala" in their own country, "Galle, Sri Lanka" outside it.
 *
 * @property regionLabel the state alone, for when towns differ but the state does not.
 */
data class PlaceName(val place: Place, val label: String, val regionLabel: String?) {
    companion object {
        /** [home] holds the country codes that count as the person's own. */
        fun of(place: Place, home: Set<String>): PlaceName {
            val own = place.countryCode in home
            val wider = if (own) place.region else place.country
            val region = place.region?.let {
                if (own || it == place.country) it else "$it, ${place.country}"
            }
            val label = if (wider == null || wider == place.town) place.town else "${place.town}, $wider"
            return PlaceName(place, label, region)
        }
    }
}

/**
 * The place to show for a group of photos: the town most of the located ones share, else the state most of them
 * share, else nothing.
 */
fun commonPlace(ids: Sequence<Long>, names: Map<Long, PlaceName>): String? {
    if (names.isEmpty()) return null
    val located = ids.mapNotNull(names::get).toList()
    fun <K> majority(key: (PlaceName) -> K?): PlaceName? = located.groupBy(key)
        .entries.firstOrNull { it.key != null && it.value.size * 2 > located.size }
        ?.value?.first()
    return majority { it.place.id }?.label
        ?: majority { name -> name.place.region?.let { name.place.countryCode to it } }?.regionLabel
}
