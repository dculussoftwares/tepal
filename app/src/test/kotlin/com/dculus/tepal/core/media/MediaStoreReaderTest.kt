package com.dculus.tepal.core.media

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.Bundle
import android.os.CancellationSignal
import android.provider.MediaStore
import android.provider.MediaStore.Files.FileColumns
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner

/** Stands in for MediaStore, answering however a test says. */
class FakeMediaProvider : ContentProvider() {
    var answer: () -> Cursor? = { MatrixCursor(MediaRows.projection) }
    var lastArgs: Bundle? = null

    override fun query(uri: Uri, projection: Array<String>?, queryArgs: Bundle?, signal: CancellationSignal?): Cursor? {
        lastArgs = queryArgs
        return answer()
    }

    override fun query(u: Uri, p: Array<String>?, s: String?, a: Array<String>?, o: String?): Cursor? = answer()

    override fun onCreate() = true

    override fun getType(uri: Uri): String? = null

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null

    override fun delete(uri: Uri, selection: String?, args: Array<String>?) = 0

    override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<String>?) = 0
}

@RunWith(RobolectricTestRunner::class)
class MediaStoreReaderTest {
    private lateinit var provider: FakeMediaProvider
    private lateinit var reader: MediaStoreReader

    @Before
    fun setUp() {
        provider = Robolectric.setupContentProvider(FakeMediaProvider::class.java, MediaStore.AUTHORITY)
        reader = MediaStoreReader(ApplicationProvider.getApplicationContext<android.app.Application>().contentResolver)
    }

    @Test
    fun `the library leaves pending and binned items to MediaStore's filters`() {
        reader.read(binned = false)

        assertEquals(MediaStore.MATCH_EXCLUDE, provider.lastArgs?.getInt(MediaStore.QUERY_ARG_MATCH_PENDING))
        assertEquals(MediaStore.MATCH_EXCLUDE, provider.lastArgs?.getInt(MediaStore.QUERY_ARG_MATCH_TRASHED))
    }

    @Test
    fun `the bin asks only for binned items`() {
        reader.read(binned = true)

        assertEquals(MediaStore.MATCH_ONLY, provider.lastArgs?.getInt(MediaStore.QUERY_ARG_MATCH_TRASHED))
        assertEquals(MediaStore.MATCH_EXCLUDE, provider.lastArgs?.getInt(MediaStore.QUERY_ARG_MATCH_PENDING))
    }

    @Test
    fun `rows are read`() {
        provider.answer = {
            MatrixCursor(arrayOf(FileColumns._ID, FileColumns.MEDIA_TYPE)).apply {
                addRow(arrayOf<Any>(5L, FileColumns.MEDIA_TYPE_IMAGE))
            }
        }

        assertEquals(listOf(5L), (reader.read(false) as MediaState.Ready).items.map { it.id })
    }

    @Test
    fun `no cursor is a failure, not an empty library`() {
        provider.answer = { null }

        assertEquals(MediaState.Failed, reader.read(false))
    }

    @Test
    fun `access taken away or a volume pulled out is a failure, not a crash`() {
        for (problem in listOf(SecurityException(), IllegalArgumentException("Volume 1a2b not found"), IllegalStateException())) {
            provider.answer = { throw problem }

            assertEquals(MediaState.Failed, reader.read(false))
        }
    }
}
