package com.dculus.tepal.core.places

data class Coordinates(val latitude: Double, val longitude: Double) {
    companion object {
        /** Null when out of range or not a number, or exactly 0, 0, which cameras write when they have no fix. */
        fun of(latitude: Double, longitude: Double): Coordinates? {
            val valid = latitude in -90.0..90.0 && longitude in -180.0..180.0 && (latitude != 0.0 || longitude != 0.0)
            return if (valid) Coordinates(latitude, longitude) else null
        }

        private val ISO_6709 = Regex("""^([+-]\d+(?:\.\d+)?)([+-]\d+(?:\.\d+)?)""")

        /** The form videos use: "+10.0889+077.0595/". */
        fun parseIso6709(text: String?): Coordinates? {
            val match = text?.let { ISO_6709.find(it) } ?: return null
            return of(match.groupValues[1].toDouble(), match.groupValues[2].toDouble())
        }
    }
}
