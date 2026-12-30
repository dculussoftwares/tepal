package com.dculus.tepal.core.stats

import java.io.File
import java.lang.reflect.Modifier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StatsEventTest {
    private val types: List<Class<*>> = StatsEvent::class.java.permittedSubclasses.orEmpty().toList()

    private fun Class<*>.fields() = declaredFields.filterNot { Modifier.isStatic(it.modifiers) }

    /** Every event there can be: each type with each value of each of its enums. */
    private fun everyEvent(): List<StatsEvent> = types.flatMap { type ->
        val constructor = type.declaredConstructors.single { c -> c.parameterTypes.all { it.isEnum } }
        constructor.parameterTypes
            .fold(listOf(emptyList<Any>())) { rows, enum ->
                rows.flatMap { row -> enum.enumConstants!!.map { row + it } }
            }
            .map { constructor.newInstance(*it.toTypedArray()) as StatsEvent }
    }

    @Test
    fun `no event holds anything but enums`() {
        assertEquals(3, types.size)
        types.forEach { type ->
            assertTrue(type.name, type.fields().isNotEmpty())
            type.fields().forEach { assertTrue("${type.simpleName}.${it.name} is ${it.type}", it.type.isEnum) }
        }
    }

    @Test
    fun `nothing public in the reporting API takes text`() {
        listOf(Stats::class.java, StatsConsent::class.java).forEach { api ->
            api.declaredMethods.filter { Modifier.isPublic(it.modifiers) }.forEach { method ->
                assertTrue(method.toString(), method.parameterTypes.none { CharSequence::class.java.isAssignableFrom(it) })
            }
        }
    }

    @Test
    fun `every possible event fits Firebase's limits and uses only fixed words`() {
        val word = Regex("[a-z][a-z_]*")
        val value = Regex("[a-z][a-z_]*|1|2-9|10-99|100-999|1000\\+")
        everyEvent().map { it.payload() }.forEach { payload ->
            assertTrue(payload.name, payload.name.matches(word) && payload.name.length <= 40)
            payload.params.forEach { (key, text) ->
                assertTrue(key, key.matches(word) && key.length <= 40)
                assertTrue(text, text.matches(value) && text.length <= 100)
            }
        }
    }

    @Test
    fun `counts are only ever ranges`() {
        assertEquals(
            listOf("1", "2-9", "2-9", "10-99", "10-99", "100-999", "100-999", "1000+"),
            listOf(1, 2, 9, 10, 99, 100, 999, 1000).map { CountRange.of(it).label },
        )
    }

    @Test
    fun `only core stats knows Firebase`() {
        val importers = File("src/main/kotlin").walk()
            .filter { it.extension == "kt" && "com.google.firebase" in it.readText() }
            .map { it.parentFile!!.name }
            .toSet()

        assertEquals(setOf("stats"), importers)
    }
}
