package com.dculus.tepal.core.places

import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.io.File

/** The list that ships with the app. Unit tests run from the module's folder. */
fun bundledPlaces(): PlaceLookup = File("src/main/assets/places.bin").inputStream().use(PlaceLookup::read)

data class Town(
    val name: String,
    val latitude: Double,
    val longitude: Double,
    val people: Int = 5_000,
    val region: String? = null,
    val country: String = "IN",
)

/** A list made of just [towns], in the generator's format. */
fun placesOf(vararg towns: Town): PlaceLookup {
    val bytes = ByteArrayOutputStream()
    DataOutputStream(bytes).apply {
        fun text(value: String) = value.toByteArray().let {
            writeByte(it.size)
            write(it)
        }
        writeBytes("TPL1")
        val countries = towns.map { it.country }.distinct()
        writeShort(countries.size)
        countries.forEach {
            writeBytes(it)
            text("Country $it")
        }
        val regions = towns.mapNotNull { it.region }.distinct()
        writeShort(regions.size)
        regions.forEach(::text)
        writeInt(towns.size)
        towns.forEach { writeInt(Math.round(it.latitude * 100_000).toInt()) }
        towns.forEach { writeInt(Math.round(it.longitude * 100_000).toInt()) }
        towns.forEach { writeShort(countries.indexOf(it.country)) }
        towns.forEach { writeShort(it.region?.let(regions::indexOf) ?: 0xFFFF) }
        towns.forEach { writeByte(Math.round(10 * Math.log10(it.people.coerceAtLeast(1).toDouble())).toInt()) }
        towns.forEach { text(it.name) }
    }
    return PlaceLookup.read(bytes.toByteArray().inputStream())
}
