package com.dculus.tepal.core.faces

import com.dculus.tepal.core.data.FaceLink
import com.dculus.tepal.core.data.FacePerson
import com.dculus.tepal.core.data.FaceSpot
import com.dculus.tepal.core.data.NotSame
import com.dculus.tepal.core.media.item
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class FaceIndexerTest {
    private val items = (1L..10L).map { item(it) }

    private fun spot(photo: Long, person: Long, quality: Float = 1f, good: Boolean = true) =
        FaceSpot(photo, person, 0.1f, 0.2f, 0.3f, 0.4f, quality, good)

    private fun index(spots: List<FaceSpot>, vararg people: FacePerson, links: List<FaceLink> = emptyList(), notSame: List<NotSame> = emptyList()) =
        indexOf(items, spots, people.toList(), links, notSame)

    @Test
    fun `a group is shown from three photos, or with a name`() {
        val spots = listOf(spot(1, 1), spot(2, 1), spot(3, 1), spot(1, 2), spot(2, 2), spot(4, 3)) +
            // The same person twice in a collage counts once.
            listOf(spot(5, 4), spot(5, 4), spot(6, 4))
        val index = index(spots, FacePerson(1), FacePerson(2), FacePerson(3, "Ben"), FacePerson(4))

        assertEquals(listOf(3L, 1L), index.people.map { it.id })
        assertEquals(listOf(1L, 2L, 3L), index.people[1].items.map { it.id })
        assertEquals(mapOf(1L to setOf(1L), 2L to setOf(1L), 3L to setOf(1L), 4L to setOf(3L)), index.inPhoto)
        assertTrue(index.ready)
    }

    @Test
    fun `photos that cannot be seen now are left out`() {
        val spots = listOf(spot(1, 1), spot(2, 1), spot(3, 1), spot(77, 1), spot(77, 2))
        val index = index(spots, FacePerson(1), FacePerson(2, "Away"))

        assertEquals(listOf(1L), index.people.map { it.id })
        assertEquals(3, index.people.single().items.size)
    }

    @Test
    fun `hidden people are apart, and in no photo`() {
        val index = index(listOf(spot(1, 1), spot(2, 1), spot(3, 1)), FacePerson(1, hidden = true))

        assertEquals(emptyList<Person>(), index.people)
        assertEquals(listOf(1L), index.hidden.map { it.id })
        assertEquals(emptyMap<Long, Set<Long>>(), index.inPhoto)
    }

    @Test
    fun `the chosen photo is shown, otherwise the best face`() {
        val spots = listOf(spot(1, 1, 5f), spot(2, 1, 30f, good = false), spot(3, 1, 9f))

        assertEquals(3L, index(spots, FacePerson(1)).people.single().face.item.id)
        assertEquals(1L, index(spots, FacePerson(1, mainPhotoId = 1)).people.single().face.item.id)
        assertEquals(3L, index(spots, FacePerson(1, mainPhotoId = 88)).people.single().face.item.id)
    }

    @Test
    fun `pairs come likeliest first, into the named or larger one, until they are answered`() {
        val spots = (1L..5L).map { spot(it, 1) } + (1L..3L).map { spot(it, 2) } + (4L..9L).map { spot(it, 3) } + spot(9, 4)
        val people = arrayOf(FacePerson(1), FacePerson(2, "Anna"), FacePerson(3), FacePerson(4))
        val links = listOf(FaceLink(1, 2, 0.45f), FaceLink(1, 3, 0.5f), FaceLink(1, 4, 0.54f), FaceLink(2, 3, 0.41f))

        val pairs = index(spots, *people, links = links, notSame = listOf(NotSame(2, 3))).pairs

        assertEquals(listOf(3L to 1L, 2L to 1L), pairs.map { it.first.id to it.second.id })
    }
}
