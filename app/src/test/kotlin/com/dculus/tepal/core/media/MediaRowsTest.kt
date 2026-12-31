package com.dculus.tepal.core.media

import android.content.ContentUris
import android.database.MatrixCursor
import android.net.Uri
import android.provider.MediaStore
import android.provider.MediaStore.Files.FileColumns
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

private const val NOW = 1_800_000_000_000L
private const val GOOD = 1_700_000_000_000L

@RunWith(RobolectricTestRunner::class)
class MediaRowsTest {
    private fun cursor(vararg rows: Map<String, Any?>) = MatrixCursor(MediaRows.projection).apply {
        rows.forEach { row -> addRow(MediaRows.projection.map { row[it] }) }
    }

    private fun row(id: Long, vararg values: Pair<String, Any?>) = mapOf<String, Any?>(
        FileColumns._ID to id,
        FileColumns.MEDIA_TYPE to FileColumns.MEDIA_TYPE_IMAGE,
        FileColumns.DATE_TAKEN to GOOD,
    ) + values

    private fun read(vararg rows: Map<String, Any?>, binned: Boolean = false) =
        MediaRows.read(cursor(*rows), binned, NOW)

    @Test
    fun `a full row becomes an item on its own volume`() {
        val item = read(
            row(
                7,
                FileColumns.MEDIA_TYPE to FileColumns.MEDIA_TYPE_VIDEO,
                FileColumns.DISPLAY_NAME to "a.mp4",
                FileColumns.MIME_TYPE to "video/mp4",
                FileColumns.RELATIVE_PATH to "DCIM/Camera/",
                FileColumns.BUCKET_DISPLAY_NAME to "Camera",
                FileColumns.VOLUME_NAME to "1a2b-3c4d",
                FileColumns.DURATION to 23_000L,
                FileColumns.SIZE to 99L,
                FileColumns.IS_FAVORITE to 1,
            ),
        ).single()

        assertEquals("content://media/1a2b-3c4d/video/media/7", item.uri.toString())
        assertEquals(AlbumKey("1a2b-3c4d", "DCIM/Camera/"), item.album)
        assertEquals("Camera", item.albumName)
        assertEquals(23_000L, item.durationMillis)
        assertEquals(true, item.isFavourite)
        assertNull(item.binExpiresAtSeconds)
    }

    @Test
    fun `missing names, folders and types are filled in, not crashed on`() {
        val bare = read(row(1)).single()

        assertEquals("", bare.name)
        assertEquals("image/*", bare.mimeType)
        assertEquals("", bare.albumName)
        assertEquals(AlbumKey("external_primary", ""), bare.album)
        assertEquals(0, bare.width)

        val noBucket = read(row(2, FileColumns.RELATIVE_PATH to "Pictures/Holiday/")).single()
        assertEquals("Holiday", noBucket.albumName)
    }

    @Test
    fun `rotated items report the size as displayed`() {
        for ((orientation, expected) in listOf(0 to (40 to 30), 90 to (30 to 40), 180 to (40 to 30), 270 to (30 to 40))) {
            val item = read(
                row(1, FileColumns.WIDTH to 40, FileColumns.HEIGHT to 30, FileColumns.ORIENTATION to orientation),
            ).single()
            assertEquals("at $orientation degrees", expected, item.width to item.height)
        }
    }

    @Test
    fun `an unusable date taken falls back to date modified, then date added`() {
        fun takenAt(taken: Long?, modified: Long? = null, added: Long? = null) = read(
            row(
                1,
                FileColumns.DATE_TAKEN to taken,
                FileColumns.DATE_MODIFIED to modified,
                FileColumns.DATE_ADDED to added,
            ),
        ).single().takenAtMillis

        val modified = 1_600_000_000L
        assertEquals(GOOD, takenAt(GOOD, modified))
        assertEquals(modified * 1000, takenAt(null, modified))
        assertEquals(modified * 1000, takenAt(0, modified))
        assertEquals(modified * 1000, takenAt(-5, modified))
        assertEquals(modified * 1000, takenAt(Long.MAX_VALUE, modified))
        // Seconds written where milliseconds belong.
        assertEquals(modified * 1000, takenAt(GOOD / 1000, modified))
        assertEquals(1_500_000_000_000L, takenAt(null, 0, 1_500_000_000L))
        assertEquals(0L, takenAt(null, Long.MAX_VALUE, null))
    }

    @Test
    fun `newest first, with a fixed order for items taken at the same moment`() {
        val items = read(
            row(1, FileColumns.DATE_TAKEN to GOOD),
            row(2, FileColumns.DATE_TAKEN to GOOD + 1000),
            row(3, FileColumns.DATE_TAKEN to GOOD),
        )

        assertEquals(listOf(2L, 3L, 1L), items.map { it.id })
    }

    @Test
    fun `columns that are missing read the same as columns that are null`() {
        val types = listOf(FileColumns.MEDIA_TYPE_IMAGE, FileColumns.MEDIA_TYPE_VIDEO)
        val nulls = types.mapIndexed { i, type ->
            row(i + 1L, FileColumns.MEDIA_TYPE to type, FileColumns.DATE_TAKEN to null)
        }
        val short = MatrixCursor(arrayOf(FileColumns._ID, FileColumns.MEDIA_TYPE))
        types.forEachIndexed { i, type -> short.addRow(arrayOf<Any>(i + 1L, type)) }

        assertEquals(read(*nulls.toTypedArray()), MediaRows.read(short, false, NOW))
    }

    @Test
    fun `addresses are the ones MediaStore would build`() {
        val volumes = listOf("external_primary", "1a2b-3c4d")
        val collections = listOf<Pair<Int, (String) -> Uri>>(
            FileColumns.MEDIA_TYPE_IMAGE to { MediaStore.Images.Media.getContentUri(it) },
            FileColumns.MEDIA_TYPE_VIDEO to { MediaStore.Video.Media.getContentUri(it) },
        )
        var id = 0L
        val expected = mutableMapOf<Long, Uri>()
        val rows = volumes.flatMap { volume ->
            collections.flatMap { (type, collection) ->
                // Two of each, so the second comes from what was kept for the first.
                List(2) {
                    id++
                    expected[id] = ContentUris.withAppendedId(collection(volume), id)
                    row(id, FileColumns.MEDIA_TYPE to type, FileColumns.VOLUME_NAME to volume)
                }
            }
        }

        val items = read(*rows.toTypedArray())

        assertEquals(expected.size, items.size)
        for (item in items) {
            val uri = expected.getValue(item.id)
            assertEquals(uri, item.uri)
            assertEquals(uri.toString(), item.uri.toString())
            assertEquals(uri.hashCode(), item.uri.hashCode())
            assertEquals(uri.pathSegments, item.uri.pathSegments)
        }
    }

    @Test
    fun `repeated folders do not mix up items from different volumes or folders`() {
        val places = listOf(
            "external_primary" to "DCIM/A/",
            "external_primary" to "DCIM/A/",
            "external_primary" to "DCIM/B/",
            "1a2b-3c4d" to "DCIM/B/",
            "external_primary" to "DCIM/A/",
        )
        val rows = places.mapIndexed { i, (volume, path) ->
            row(i + 1L, FileColumns.VOLUME_NAME to volume, FileColumns.RELATIVE_PATH to path)
        }

        val items = read(*rows.toTypedArray()).sortedBy { it.id }

        assertEquals(places.map { AlbumKey(it.first, it.second) }, items.map { it.album })
        assertEquals(listOf("A", "A", "B", "B", "A"), items.map { it.albumName })
    }

    @Test
    fun `pending, binned and other kinds of file are left out`() {
        val rows = arrayOf(
            row(1),
            row(2, FileColumns.IS_PENDING to 1),
            row(3, FileColumns.IS_TRASHED to 1, FileColumns.DATE_EXPIRES to 1_900_000_000L),
            row(4, FileColumns.MEDIA_TYPE to FileColumns.MEDIA_TYPE_AUDIO),
            row(0),
        )

        assertEquals(listOf(1L), read(*rows).map { it.id })
        val bin = read(*rows, binned = true)
        assertEquals(listOf(3L), bin.map { it.id })
        assertEquals(1_900_000_000L, bin.single().binExpiresAtSeconds)
    }
}
