package com.dculus.tepal.core.places

import java.io.EOFException
import java.io.InputStream
import java.nio.BufferUnderflowException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** A town or city from the bundled list. [id] is stable for one version of the list. */
data class Place(
    val id: Int,
    val town: String,
    /** State or province. Null where the list has none. */
    val region: String?,
    val countryCode: String,
    val country: String,
)

/** A photo further than this from every listed town has no place name. */
const val MAX_KM = 40.0

private const val KM_PER_DEGREE = 111.2
private const val EARTH_RADIUS_KM = 6371.0
private const val LATITUDES = 180
private const val LONGITUDES = 360
private const val NO_REGION = 0xFFFF
/** A larger town wins over a nearer small one by this much for each tenfold of people above a thousand. */
private const val KM_PER_TENFOLD = 3.0
private const val MAX_BONUS_KM = 12.0

/**
 * The nearest town to a point, from the list `tools/places/generate.py` makes. All in memory, grouped by one degree
 * squares, so a look up reads only the few squares around the point. Loading takes a moment: not on the main thread.
 */
class PlaceLookup private constructor(
    private val countryCodes: Array<String>,
    private val countries: Array<String>,
    private val regions: Array<String>,
    private val latitudes: IntArray,
    private val longitudes: IntArray,
    private val countryOf: IntArray,
    private val regionOf: IntArray,
    private val sizes: ByteArray,
    private val names: Array<ByteArray>,
) {
    /** Place numbers ordered by square; [starts] says where each square begins. */
    private val order = IntArray(latitudes.size)
    private val starts = IntArray(LATITUDES * LONGITUDES + 1)

    init {
        val square = IntArray(latitudes.size) { square(latDegree(latitudes[it] / E5), lonDegree(longitudes[it] / E5)) }
        square.forEach { starts[it + 1]++ }
        for (i in 1 until starts.size) starts[i] += starts[i - 1]
        val next = starts.copyOf()
        square.forEachIndexed { place, it -> order[next[it]++] = place }
    }

    fun nearest(at: Coordinates): Place? {
        val (latitude, longitude) = at
        val reach = MAX_KM / KM_PER_DEGREE
        // Degrees of longitude shrink towards the poles, so the search widens, up to all the way round.
        val narrowest = cos(min(90.0, kotlin.math.abs(latitude) + reach) * PI / 180)
        val wide = if (narrowest * LONGITUDES / 2 <= reach) LONGITUDES / 2.0 else reach / narrowest
        val west = floor(longitude - wide).toInt()
        val columns = min(LONGITUDES, floor(longitude + wide).toInt() - west + 1)

        var best = -1
        var bestScore = Double.MAX_VALUE
        for (row in latDegree(latitude - reach)..latDegree(latitude + reach)) {
            for (step in 0 until columns) {
                val square = square(row, Math.floorMod(west + step + 180, LONGITUDES) - 180)
                for (i in starts[square] until starts[square + 1]) {
                    val place = order[i]
                    val km = distanceKm(latitude, longitude, latitudes[place] / E5, longitudes[place] / E5)
                    if (km > MAX_KM) continue
                    val score = km - bonus(place)
                    if (score < bestScore) {
                        best = place
                        bestScore = score
                    }
                }
            }
        }
        return if (best < 0) null else place(best)
    }

    private fun bonus(place: Int): Double {
        val tenfolds = (sizes[place].toInt() and 0xFF) / 10.0 - log10(1_000.0)
        return (tenfolds * KM_PER_TENFOLD).coerceIn(0.0, MAX_BONUS_KM)
    }

    private fun place(i: Int) = Place(
        id = i,
        town = String(names[i], Charsets.UTF_8),
        region = regionOf[i].takeIf { it != NO_REGION }?.let { regions[it] },
        countryCode = countryCodes[countryOf[i]],
        country = countries[countryOf[i]],
    )

    private fun latDegree(latitude: Double) = floor(latitude).toInt().coerceIn(-90, 89)

    private fun lonDegree(longitude: Double) = Math.floorMod(floor(longitude).toInt() + 180, LONGITUDES) - 180

    private fun square(latDegree: Int, lonDegree: Int) = (latDegree + 90) * LONGITUDES + lonDegree + 180

    private fun distanceKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val halfLat = sin((lat2 - lat1) * PI / 360)
        val halfLon = sin((lon2 - lon1) * PI / 360)
        val a = halfLat * halfLat + cos(lat1 * PI / 180) * cos(lat2 * PI / 180) * halfLon * halfLon
        return 2 * EARTH_RADIUS_KM * asin(min(1.0, sqrt(a)))
    }

    companion object {
        private const val E5 = 100_000.0

        /** The format is described in the generator. The whole stream is read once, then parsed from memory. */
        fun read(input: InputStream): PlaceLookup {
            val data = ByteBuffer.wrap(input.readBytes()).order(ByteOrder.BIG_ENDIAN)
            try {
                return parse(data)
            } catch (e: BufferUnderflowException) {
                // The same error DataInputStream gave for a cut-off file, so callers see no difference.
                throw EOFException("The place list ends early").also { it.initCause(e) }
            }
        }

        private fun parse(data: ByteBuffer): PlaceLookup {
            fun bytes(size: Int) = ByteArray(size).also { data.get(it) }
            fun unsignedShort() = data.getShort().toInt() and 0xFFFF
            fun name() = bytes(data.get().toInt() and 0xFF)
            require(String(bytes(4), Charsets.US_ASCII) == "TPL1") { "Not a place list" }
            val countryCount = unsignedShort()
            val codes = Array(countryCount) { "" }
            val countries = Array(countryCount) { "" }
            for (i in 0 until countryCount) {
                codes[i] = String(bytes(2), Charsets.US_ASCII)
                countries[i] = String(name(), Charsets.UTF_8)
            }
            val regions = Array(unsignedShort()) { String(name(), Charsets.UTF_8) }
            val n = data.getInt()
            return PlaceLookup(
                countryCodes = codes,
                countries = countries,
                regions = regions,
                latitudes = IntArray(n) { data.getInt() },
                longitudes = IntArray(n) { data.getInt() },
                countryOf = IntArray(n) { unsignedShort() },
                regionOf = IntArray(n) { unsignedShort() },
                sizes = bytes(n),
                names = Array(n) { name() },
            )
        }
    }
}
