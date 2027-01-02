package com.dculus.tepal.feature.albums

import com.dculus.tepal.core.faces.FaceIndex
import com.dculus.tepal.core.faces.FacesState
import com.dculus.tepal.core.faces.faceIndex
import com.dculus.tepal.core.faces.person
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PeopleRowTest {
    private val on = FacesState.On(10, 10, FacesState.On.Activity.Done)
    private val amma = person(1, "Amma", 1L..3L)
    private val stranger = person(2, null, 4L..9L)
    private val hidden = person(3, "Ravi", 10L..12L)

    @Test
    fun `only named people who are not hidden are shown`() {
        val row = peopleRowOf(on, faceIndex(listOf(amma, stranger), hidden = listOf(hidden)))

        assertEquals(PeopleRow.Faces(listOf(NamedPerson(1, "Amma", amma.face))), row)
    }

    @Test
    fun `with nobody named the card asks for names, and with nobody at all it explains`() {
        assertEquals(PeopleRow.Name, peopleRowOf(on, faceIndex(listOf(stranger))))
        assertEquals(PeopleRow.Find, peopleRowOf(on, faceIndex(emptyList())))
    }

    @Test
    fun `off, or still getting the model, is the card`() {
        assertEquals(PeopleRow.Find, peopleRowOf(FacesState.Off, FaceIndex(ready = true)))
        assertEquals(PeopleRow.Find, peopleRowOf(FacesState.Getting(1, 2), FaceIndex(ready = true)))
    }

    @Test
    fun `room is held while things are being read`() {
        assertEquals(PeopleRow.Unknown, peopleRowOf(FacesState.Unknown, FaceIndex()))
        assertEquals(PeopleRow.Reading, peopleRowOf(on, FaceIndex()))
    }
}
