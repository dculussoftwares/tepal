package com.dculus.tepal.feature.memories.widget

import com.dculus.tepal.core.media.AlbumKey
import com.dculus.tepal.core.media.PhotoAccess
import com.dculus.tepal.core.media.item
import com.dculus.tepal.core.memories.Memories
import com.dculus.tepal.core.memories.Memory
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class WidgetChoicesTest {
    private val album = AlbumKey("external_primary", "DCIM/Camera/")
    private val day = LocalDate.parse("2027-01-02")
    private val photos = (1L..40L).map { item(it) }

    private fun memory(years: Int, ids: LongRange, cover: Long) = ids.map { item(it) }.let { items ->
        Memory(years, items, items, items.first { it.id == cover }, null)
    }

    @Test
    fun `without access both widgets only ask to open Tepal, whatever was read before`() {
        val memories = Memories(list = listOf(memory(1, 1L..2L, 1)))

        assertEquals(WidgetChoice.NoAccess, onThisDayChoice(PhotoAccess.None, memories))
        assertEquals(WidgetChoice.NoAccess, albumChoice(PhotoAccess.None, photos, album, day))
    }

    @Test
    fun `no memories, no chosen album and an empty album are empty`() {
        assertEquals(WidgetChoice.Empty, onThisDayChoice(PhotoAccess.All, Memories()))
        assertEquals(WidgetChoice.Empty, albumChoice(PhotoAccess.All, photos, null, day))
        assertEquals(WidgetChoice.Empty, albumChoice(PhotoAccess.All, listOf(item(1, video = true)), album, day))
    }

    @Test
    fun `the newest year's card picture comes first, then others in case it has gone`() {
        val memories = Memories(list = listOf(memory(1, 1L..3L, 2), memory(4, 4L..9L, 4)))

        val choice = onThisDayChoice(PhotoAccess.Partial, memories) as WidgetChoice.Pictures

        assertEquals(listOf(2L, 1L, 3L, 4L, 5L, 6L), choice.candidates.map { it.second.id })
    }

    @Test
    fun `the album's photo stays all day and changes with the days`() {
        fun first(date: LocalDate, items: List<com.dculus.tepal.core.media.MediaItem> = photos) =
            (albumChoice(PhotoAccess.All, items, album, date) as WidgetChoice.Pictures).candidates.first().id

        val today = first(day)

        assertEquals(today, first(day, photos.reversed()))
        assertNotEquals(1, (0L..6L).map { first(day.plusDays(it)) }.distinct().size)
        // Another photo going away changes nothing.
        assertEquals(today, first(day, photos.filter { it.id != photos.first { other -> other.id != today }.id }))
    }
}
