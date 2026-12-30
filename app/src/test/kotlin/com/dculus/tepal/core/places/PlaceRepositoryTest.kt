package com.dculus.tepal.core.places

import android.net.Uri
import com.dculus.tepal.core.data.PhotoSpot
import com.dculus.tepal.core.media.MediaState
import com.dculus.tepal.core.media.item
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class PlaceRepositoryTest {
    private val library = MutableStateFlow<MediaState>(MediaState.Loading)
    private val spots = MutableStateFlow(emptyList<PhotoSpot>())
    private val allowed = MutableStateFlow(true)
    private var loads = 0

    private fun TestScope.repository(): PlaceRepository {
        val repository = DefaultPlaceRepository(
            library = library,
            spots = spots,
            allowed = allowed,
            load = {
                loads++
                placesOf(Town("Munnar", 10.09, 77.06, region = "Kerala"), Town("Madurai", 9.92, 78.12))
            },
            home = { setOf("IN") },
            scope = backgroundScope,
            dispatcher = StandardTestDispatcher(testScheduler),
        )
        backgroundScope.launch { repository.index.collect {} }
        return repository
    }

    private fun spot(id: Long, latitude: Double? = 10.09, longitude: Double? = 77.06, modified: Long = id) =
        PhotoSpot(id, modified, latitude, longitude)

    private fun photo(id: Long) = item(id).copy(modifiedAtSeconds = id, uri = Uri.parse("content://media/$id"))

    @Test
    fun `items are named and grouped, the newest place first`() = runTest {
        library.value = MediaState.Ready(listOf(photo(3), photo(2), photo(1)))
        spots.value = listOf(spot(1), spot(2, 9.92, 78.12), spot(3))
        val repository = repository()
        runCurrent()

        val index = repository.index.value
        assertEquals(listOf("Munnar, Kerala", "Madurai"), index.places.map { it.name.label })
        assertEquals(listOf(3L, 1L), index.places.first().items.map { it.id })
        assertEquals("Madurai", index.names.getValue(2).label)
    }

    @Test
    fun `no name for no location, a stale reading, a vanished item or a place far from anywhere`() = runTest {
        library.value = MediaState.Ready(listOf(photo(1), photo(2), photo(3)))
        spots.value = listOf(spot(1, null, null), spot(2, modified = 99), spot(3, -40.0, 100.0), spot(4))
        val repository = repository()
        runCurrent()

        assertEquals(emptyMap<Long, PlaceName>(), repository.index.value.names)
        assertTrue(repository.index.value.ready)
    }

    @Test
    fun `without permission there are no names, and they appear when it is given`() = runTest {
        allowed.value = false
        library.value = MediaState.Ready(listOf(photo(1)))
        spots.value = listOf(spot(1))
        val repository = repository()
        runCurrent()
        assertEquals(emptyList<PlaceGroup>(), repository.index.value.places)
        assertEquals("the list is not even read", 0, loads)

        allowed.value = true
        runCurrent()
        assertEquals(setOf(1L), repository.index.value.names.keys)
    }

    @Test
    fun `20,000 photos are named quickly with the real list`() = runTest {
        val items = (1L..20_000L).map(::photo)
        val repository = DefaultPlaceRepository(
            library = MutableStateFlow(MediaState.Ready(items)),
            // Spread over India, so that few look ups can be shared.
            spots = MutableStateFlow(items.map { spot(it.id, 8.0 + it.id % 997 * 0.02, 73.0 + it.id % 613 * 0.02) }),
            allowed = MutableStateFlow(true),
            load = ::bundledPlaces,
            home = { setOf("IN") },
            scope = backgroundScope,
            dispatcher = StandardTestDispatcher(testScheduler),
        )
        val started = System.nanoTime()
        val index = repository.index.first { it.ready }
        val millis = (System.nanoTime() - started) / 1_000_000

        println("20,000 photos named in $millis ms: ${index.names.size} named, ${index.places.size} places")
        assertTrue("took $millis ms", millis < 10_000)
        assertTrue(index.names.size > 15_000)
    }
}
