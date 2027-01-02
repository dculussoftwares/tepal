package com.dculus.tepal.feature.memories

import com.dculus.tepal.core.media.item
import com.dculus.tepal.core.memories.Memories
import com.dculus.tepal.core.memories.Memory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Where the story goes when what it was showing has been hidden or deleted. */
@RunWith(RobolectricTestRunner::class)
class StoryPlaceTest {
    private fun at(id: Long) = item(id, takenAt = id * 60_000)

    private fun memory(years: Int, vararg ids: Long) = ids.map(::at).let { Memory(years, it, it, it.first(), null) }

    @Test
    fun `the same photo, else the one after it, else the one before`() {
        val memories = Memories(list = listOf(memory(1, 1, 3, 4)))

        assertEquals(Place(1, 1), locate(memories, 1, at(3)))
        assertEquals(Place(1, 1), locate(memories, 1, at(2)))
        assertEquals(Place(1, 2), locate(memories, 1, at(9)))
    }

    @Test
    fun `when the year has gone, an older one, and after the oldest the story ends`() {
        val memories = Memories(list = listOf(memory(1, 1), memory(5, 2)))

        assertEquals(Place(5, 0), locate(memories, 3, at(7)))
        assertNull(locate(memories, 6, at(7)))
        assertNull(locate(Memories(), 1, at(1)))
    }
}
