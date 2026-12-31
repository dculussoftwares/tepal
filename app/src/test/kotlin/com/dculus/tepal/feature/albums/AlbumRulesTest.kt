package com.dculus.tepal.feature.albums

import com.dculus.tepal.core.media.Album
import com.dculus.tepal.core.media.AlbumKey
import com.dculus.tepal.core.media.AlbumOrigin
import com.dculus.tepal.core.media.changes.AlbumNameProblem
import com.dculus.tepal.core.media.item
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

private const val PHONE = "external_primary"
private const val CARD = "1a2b-3c4d"

private fun album(path: String, volume: String = PHONE, count: Int = 1) = Album(
    key = AlbumKey(volume, path),
    name = path.trimEnd('/').substringAfterLast('/'),
    cover = null,
    count = count,
    newestAtMillis = 1,
    origin = AlbumOrigin.Mine,
)

@RunWith(RobolectricTestRunner::class)
class AlbumRulesTest {
    private val camera = album("DCIM/Camera/")
    private val movies = album("Movies/Clips/")
    private val download = album("Download/")
    private val trip = album("Pictures/Trip/")
    private val all = entriesOf(listOf(camera, movies, download, trip))

    private fun problem(name: String) = newAlbumProblem(name, listOf(trip, camera), "Favourites")

    @Test
    fun `a new name is checked before anything is made`() {
        assertNull(problem("Madurai"))
        assertNull(problem("  Madurai "))
        assertEquals(NameProblem.Invalid(AlbumNameProblem.Empty), problem("   "))
        assertEquals(NameProblem.Invalid(AlbumNameProblem.BadCharacter), problem("a/b"))
        assertEquals(NameProblem.Invalid(AlbumNameProblem.DotsOrSpacesAtTheEnds), problem(".hidden"))
        assertEquals(NameProblem.Invalid(AlbumNameProblem.TooLong), problem("a".repeat(101)))
    }

    @Test
    fun `a name that is already used is refused whatever its case`() {
        assertEquals(NameProblem.Taken, problem("trip"))
        assertEquals(NameProblem.Taken, problem("CAMERA"))
        assertEquals(NameProblem.Taken, problem("favourites"))
    }

    @Test
    fun `only albums that share a name say where they are`() {
        val entries = entriesOf(listOf(trip, album("Pictures/trip/", CARD), camera))

        assertEquals(AlbumPlace("Pictures/Trip", onCard = false), entries[0].place)
        assertEquals(AlbumPlace("Pictures/trip", onCard = true), entries[1].place)
        assertNull(entries[2].place)
    }

    @Test
    fun `short place keeps only the parent folder for tight cards`() {
        assertEquals("Pictures", shortPlace("Pictures/Trip"))
        assertEquals("Pictures", shortPlace("Pictures/Trip/"))
        assertEquals("…/src", shortPlace("MemoryZone/Backup/Videos/frontend/todo/src/environments"))
        assertEquals("Trip", shortPlace("Trip"))
        assertEquals("", shortPlace(""))
    }

    private fun blocked(vararg items: com.dculus.tepal.core.media.MediaItem, isMove: Boolean = false) =
        destinationsFor(all, SelectionFacts.of(items.toList()), isMove, null)
            .associate { it.album.name!! to it.blocked }

    @Test
    fun `photos cannot go where Android only takes videos, or anywhere else it forbids`() {
        val result = blocked(item(1, path = "Pictures/x/"))

        assertNull(result["Camera"])
        assertNull(result["Trip"])
        assertEquals(Blocked.NotAllowed, result["Clips"])
        assertEquals(Blocked.NotAllowed, result["Download"])
    }

    @Test
    fun `videos may go to Movies, but not when photos come with them`() {
        assertNull(blocked(item(1, path = "Pictures/x/", video = true))["Clips"])
        assertEquals(
            Blocked.NotAllowed,
            blocked(item(1, path = "Pictures/x/", video = true), item(2, path = "Pictures/x/"))["Clips"],
        )
    }

    @Test
    fun `the folder everything is in is no target for a move but still is for a copy`() {
        val inCamera = item(1)

        assertEquals(Blocked.AlreadyThere, blocked(inCamera, isMove = true)["Camera"])
        assertNull(blocked(inCamera, isMove = false)["Camera"])
        // From two folders, moving into one of them moves the others.
        assertNull(blocked(inCamera, item(2, path = "Pictures/Trip/"), isMove = true)["Camera"])
    }

    @Test
    fun `the chosen album comes first and unusable ones last`() {
        val order = destinationsFor(all, SelectionFacts.of(listOf(item(1))), false, trip.key)
            .map { it.album.name }

        assertEquals(listOf("Trip", "Camera", "Clips", "Download"), order)
    }
}
