package com.dculus.tepal.core.media.changes

import android.Manifest
import android.content.ContentResolver
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import android.provider.MediaStore.MediaColumns
import androidx.core.graphics.createBitmap
import androidx.exifinterface.media.ExifInterface
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.dculus.tepal.core.data.EntryState
import com.dculus.tepal.core.data.JournalEntry
import com.dculus.tepal.core.data.JournalTransfer
import com.dculus.tepal.core.data.TepalDatabase
import com.dculus.tepal.core.data.TransferKind
import com.dculus.tepal.core.media.AlbumKey
import com.dculus.tepal.core.media.CopyFormat
import com.dculus.tepal.core.media.FailureReason
import com.dculus.tepal.core.media.MediaItem
import com.dculus.tepal.core.media.RenameResult
import com.dculus.tepal.core.media.SaveResult
import com.dculus.tepal.core.media.TransferResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest

private const val VOLUME = MediaStore.VOLUME_EXTERNAL_PRIMARY
private const val PREFIX = "TepalTest-"

/**
 * The same rules against the real MediaStore, using only files made here.
 *
 * What this cannot show: these files belong to the app, so Android neither asks for permission to change them nor
 * hides their location. The system's confirmation dialogs, a real SD card and other apps' files need a person.
 */
@RunWith(AndroidJUnit4::class)
class MediaStoreChangesTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val resolver: ContentResolver = context.contentResolver
    private val gateway = AndroidMediaGateway(context)
    private val database = Room.inMemoryDatabaseBuilder(context, TepalDatabase::class.java).build()
    private val journal = database.journal()
    private val changes = DefaultMediaChanges(
        gateway, journal, CoroutineScope(SupervisorJob() + Dispatchers.IO), Dispatchers.IO, System::currentTimeMillis,
    )
    private val run = System.nanoTime().toString()
    private val from = "Pictures/$PREFIX$run/"
    private val to = AlbumKey(VOLUME, "Pictures/$PREFIX$run-copies/")

    /** As when the person allows photos: the location comes with it. Without it nothing may be moved. */
    @Before
    fun allowLocation() = InstrumentationRegistry.getInstrumentation().uiAutomation
        .grantRuntimePermission(context.packageName, Manifest.permission.ACCESS_MEDIA_LOCATION)

    @After
    fun removeOurOwnTestFiles() {
        val files = MediaStore.Files.getContentUri(VOLUME)
        val arguments = everything().apply {
            putString(ContentResolver.QUERY_ARG_SQL_SELECTION, "${MediaColumns.RELATIVE_PATH} LIKE ?")
            putStringArray(ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS, arrayOf("%$PREFIX$run%"))
        }
        resolver.query(files, arrayOf(MediaColumns._ID), arguments, null)!!.use {
            while (it.moveToNext()) resolver.delete(ContentUris.withAppendedId(files, it.getLong(0)), everything())
        }
        database.close()
    }

    @Test
    fun copyKeepsNameBytesDatesAndLocation() {
        val withDate = create("IMG_1.jpg", jpeg(taken = "2021:03:04 05:06:07"))
        val withoutDate = create("IMG_2.jpg", jpeg(taken = null), modified = 1_500_000_000)

        val result = transfer(listOf(withDate, withoutDate), move = false)

        assertEquals(emptyMap<Uri, FailureReason>(), result.failures)
        listOf(withDate, withoutDate).zip(result.copied).forEach { (source, copy) ->
            val before = gateway.find(source.uri)!!
            val after = gateway.find(copy)!!
            assertEquals(before.name, after.name)
            assertEquals(to.relativePath, after.relativePath)
            assertEquals("date modified of ${before.name}", before.modifiedSeconds, after.modifiedSeconds)
            assertEquals("date taken of ${before.name}", before.takenAtMillis, after.takenAtMillis)
            assertFalse(after.isPending)
            assertArrayEquals(bytes(source.uri), bytes(copy))
            val original = if (changes.canKeepLocation()) MediaStore.setRequireOriginal(copy) else copy
            val location = resolver.openInputStream(original)!!.use { ExifInterface(it).latLong }
            assertNotNull(location)
            assertEquals(12.5, location!![0], 0.001)
        }
        assertNotNull(gateway.find(result.copied[0])!!.takenAtMillis)
    }

    @Test
    fun renameChangesTheNameAndNeverTakesAnother() = runBlocking {
        val photo = create("IMG_1.jpg", jpeg(taken = null), modified = 1_500_000_000)
        create("IMG_2.jpg", jpeg(taken = null))
        val before = bytes(photo.uri)

        assertEquals(RenameResult.NameTaken, changes.rename(photo.uri, "img_2.jpg"))
        assertEquals("IMG_1.jpg", gateway.find(photo.uri)!!.name)

        assertEquals(RenameResult.Renamed, changes.rename(photo.uri, "தமிழ் 1.jpg"))
        val after = gateway.find(photo.uri)!!
        assertEquals("தமிழ் 1.jpg", after.name)
        assertEquals(from, after.relativePath)
        assertEquals(1_500_000_000, after.modifiedSeconds)
        assertArrayEquals(before, bytes(photo.uri))
    }

    @Test
    fun damagedPictureIsNeverSaved() = runBlocking {
        val photo = create("IMG_1.jpg", jpeg(taken = "2021:03:04 05:06:07"))
        val good = bytes(photo.uri)
        // A lost marker is only noticed if the picture needs that part, which is why files whose location is hidden
        // are refused before copying and not left to this check.
        val tables = (1 until good.size).first { good[it - 1] == 0xFF.toByte() && good[it] == 0xDB.toByte() } - 1
        val noMarker = good.clone().also { it[tables] = 0 }
        val cutOff = good.copyOf(good.size * 2 / 3)

        for (bad in listOf(noMarker, cutOff)) {
            val result = changes.saveCopy(photo, CopyFormat("image/jpeg", "jpg")) { it.write(bad) }
            assertEquals(SaveResult.Failed(FailureReason.NotVerified), result)
        }
        assertTrue(changes.saveCopy(photo, CopyFormat("image/jpeg", "jpg")) { it.write(good) } is SaveResult.Saved)
        assertArrayEquals(good, bytes(photo.uri))
    }

    @Test
    fun videoIsCopiedAndOpens() {
        val video = testVideo(context.cacheDir)
        val source = create("VID_1.mp4", video, isVideo = true)

        val result = transfer(listOf(source), move = true)

        assertEquals(emptyMap<Uri, FailureReason>(), result.failures)
        assertArrayEquals(video, bytes(result.copied.single()))
        assertTrue(gateway.decodes(result.copied.single(), isVideo = true))
    }

    @Test
    fun pendingFileIsNotVisible() {
        val uri = gateway.insertPending(NewFile(VOLUME, from, "hidden.jpg", "image/jpeg", false, null))
        gateway.openDestination(uri).use {
            it.write(jpeg(null))
            it.sync()
        }

        assertTrue(visibleNames(from).isEmpty())
        assertTrue(gateway.find(uri)!!.isPending)
        assertEquals(listOf("hidden.jpg"), gateway.findOwnPending(VOLUME, from).map { it.name })

        gateway.publish(uri)
        assertEquals(listOf("hidden.jpg"), visibleNames(from))
    }

    @Test
    fun nameClashAndOddNamesNeverOverwrite() {
        val first = create("same.jpg", jpeg(null))
        val bare = create("bare", jpeg(null))
        // A PNG name on JPEG bytes: MediaStore goes by the name.
        val wrong = create("wrong.png", jpeg(null), mimeType = "image/png")
        val before = bytes(first.uri)

        transfer(listOf(first), move = false)
        val again = transfer(listOf(first), move = false)
        val odd = transfer(listOf(bare, wrong), move = false)

        assertEquals("same (1).jpg", gateway.find(again.copied.single())!!.name)
        assertEquals(emptyMap<Uri, FailureReason>(), odd.failures)
        assertEquals(
            listOf(bare, wrong).map { gateway.find(it.uri)!!.name },
            odd.copied.map { gateway.find(it)!!.name },
        )
        assertArrayEquals(before, bytes(first.uri))
    }

    @Test
    fun moveWithoutApprovalKeepsBothFiles() {
        val source = create("move.jpg", jpeg(null))

        val result = transfer(listOf(source), move = true)
        val completion = runBlocking { changes.originalsToBinRequest(result.id) }

        assertEquals(listOf(source.uri), result.originalsToBin)
        assertNotNull(completion.request)
        assertEquals(1, completion.left)
        assertFalse(gateway.find(source.uri)!!.isTrashed)
        assertArrayEquals(bytes(source.uri), bytes(result.copied.single()))
        runBlocking {
            changes.onOriginalsHandled(result.id, binned = false)
            assertTrue(journal.transfers().isEmpty())
        }
    }

    @Test
    fun originalIsKeptWhenItsCopyIsGone() {
        val source = create("kept.jpg", jpeg(null))
        val result = transfer(listOf(source), move = true)
        resolver.delete(result.copied.single(), null, null)

        val completion = runBlocking { changes.originalsToBinRequest(result.id) }

        assertEquals(mapOf(source.uri to FailureReason.NotVerified), completion.kept)
        assertNull(completion.request)
    }

    @Test
    fun saveCopyLeavesTheSourceExactlyAsItWas() = runBlocking {
        val source = create("IMG_9.jpg", jpeg(null))
        val before = sha256(source.uri)
        val edited = jpeg(null, Color.BLUE)

        val first = changes.saveCopy(source, CopyFormat("image/jpeg", "jpg")) { it.write(edited) }
        val second = changes.saveCopy(source, CopyFormat("image/jpeg", "jpg")) { it.write(edited) }
        val failed = changes.saveCopy(source, CopyFormat("image/jpeg", "jpg")) {
            it.write(edited, 0, 10)
            error("encoder failed")
        }

        assertEquals("IMG_9_edited.jpg", gateway.find((first as SaveResult.Saved).uri)!!.name)
        assertEquals("IMG_9_edited_2.jpg", gateway.find((second as SaveResult.Saved).uri)!!.name)
        assertEquals(SaveResult.Failed(FailureReason.CouldNotWrite), failed)
        assertArrayEquals(edited, bytes(first.uri))
        assertEquals(before, sha256(source.uri))
        assertTrue(gateway.findOwnPending(VOLUME, from).isEmpty())
    }

    @Test
    fun cleanUpRemovesOnlyUnfinishedFiles() = runBlocking {
        val published = create("published.jpg", jpeg(null))
        val pending = gateway.insertPending(NewFile(VOLUME, from, "half.jpg", "image/jpeg", false, null))
        val unrecorded = gateway.insertPending(NewFile(VOLUME, from, "lost.jpg", "image/jpeg", false, null))
        journal.plan(
            JournalTransfer(1, TransferKind.COPY),
            listOf(
                entry("half.jpg", EntryState.COPYING, pending),
                entry("lost.jpg", EntryState.INSERTING, null),
                // A journal that is wrong about a finished file must not remove it.
                entry("published.jpg", EntryState.COPYING, published.uri),
            ),
        )

        // The selection no longer matches: Android 11 does nothing, later versions throw.
        runCatching { gateway.deleteOwnPending(published.uri) }
        repeat(2) { Recovery(gateway, journal).run() }

        assertNotNull(gateway.find(published.uri))
        assertNull(gateway.find(pending))
        assertNull(gateway.find(unrecorded))
        assertTrue(journal.transfers().isEmpty())
    }

    @Test
    fun onlyBinnedItemsGoIntoADeleteForeverRequest() = runBlocking {
        val live = create("live.jpg", jpeg(null))
        val binned = create("binned.jpg", jpeg(null))
        resolver.update(binned.uri, ContentValues().apply { put(MediaColumns.IS_TRASHED, 1) }, null, null)

        assertTrue(changes.deleteForeverRequests(listOf(live.uri)).isEmpty())
        assertEquals(1, changes.deleteForeverRequests(listOf(live.uri, binned.uri)).size)
        assertEquals(1, changes.binRequests(listOf(live.uri)).size)
        assertEquals(1, changes.restoreRequests(listOf(binned.uri)).size)
        assertEquals(1, changes.favouriteRequests(listOf(live.uri), true).size)
    }

    @Test
    fun requestsAreAcceptedAtTheirLargest() = runBlocking {
        val source = create("one.jpg", jpeg(null))
        // Repeats are merged, so ask the platform directly whether it takes a full request.
        assertNotNull(gateway.trashRequest(List(2_000) { source.uri }, trashed = true))
    }

    @Test
    fun favouriteIsKeptOrReported() {
        val source = create("fav.jpg", jpeg(null))
        resolver.update(source.uri, ContentValues().apply { put(MediaColumns.IS_FAVORITE, 1) }, null, null)
        val wasSet = gateway.find(source.uri)!!.isFavourite

        val result = transfer(listOf(source), move = false)

        val kept = gateway.find(result.copied.single())!!.isFavourite
        assertTrue(!wasSet || kept || result.favouritesNotKept == result.copied)
        println("favourite set on source: $wasSet, kept on copy: $kept")
    }

    @Test
    fun albumNamesSurviveMediaStoreAndForbiddenFoldersAreRefused() {
        val source = create("name.jpg", jpeg(null))
        val name = "$PREFIX$run குடும்பம் 🌸 v1.2"
        assertNull(AlbumNames.problem(name))
        val album = AlbumKey(VOLUME, AlbumNames.relativePath(name))

        val result = transfer(listOf(source), move = false, album)
        val refused = transfer(listOf(source), move = false, AlbumKey(VOLUME, "Movies/$PREFIX$run/"))

        assertEquals(album.relativePath, gateway.find(result.copied.single())!!.relativePath)
        assertEquals(mapOf(source.uri to FailureReason.FolderNotAllowed), refused.failures)
        // The rule is Android's own.
        assertThrows(IllegalArgumentException::class.java) {
            gateway.insertPending(NewFile(VOLUME, "Movies/$PREFIX$run/", "x.jpg", "image/jpeg", false, null))
        }
    }

    @Test
    fun dateGivenByTheAppThatMadeAFileWithoutExif() {
        // A probe, not a promise: says whether a date that is not inside the file survives a copy.
        val source = create("app-dated.jpg", jpeg(null), takenAtMillis = 1_400_000_000_000, modified = 1_500_000_000)

        val result = transfer(listOf(source), move = false)

        val before = gateway.find(source.uri)!!
        val after = gateway.find(result.copied.single())!!
        println("date taken: source ${before.takenAtMillis}, copy ${after.takenAtMillis}")
        assertEquals(before.modifiedSeconds, after.modifiedSeconds)
        assertEquals(before.takenAtMillis, after.takenAtMillis)
    }

    private fun entry(name: String, state: EntryState, destination: Uri?) = JournalEntry(
        transferId = 1,
        sourceUri = "content://media/$VOLUME/images/media/1",
        volume = VOLUME,
        relativePath = from,
        name = name,
        state = state,
        destinationUri = destination?.toString(),
    )

    private fun transfer(items: List<MediaItem>, move: Boolean, target: AlbumKey = to): TransferResult = runBlocking {
        assertTrue(if (move) changes.move(items, target) else changes.copy(items, target))
        withTimeout(60_000) { changes.results.first() }.also { changes.awaitIdle() }
    }

    private fun create(
        name: String,
        content: ByteArray,
        isVideo: Boolean = false,
        mimeType: String = if (isVideo) "video/mp4" else "image/jpeg",
        modified: Long? = null,
        takenAtMillis: Long? = null,
    ): MediaItem {
        val uri = gateway.insertPending(NewFile(VOLUME, from, name, mimeType, isVideo, takenAtMillis))
        gateway.openDestination(uri).use {
            it.write(content)
            it.sync()
        }
        if (modified != null) {
            gateway.setModified(uri, modified)
            val path = resolver.query(uri, arrayOf(MediaColumns.DATA), everything(), null)!!.use {
                it.moveToFirst()
                it.getString(0)
            }
            assertEquals(modified, File(path).lastModified() / 1000)
        }
        gateway.publish(uri)
        val info = gateway.find(uri)!!
        return MediaItem(
            id = ContentUris.parseId(uri),
            uri = uri,
            isVideo = isVideo,
            name = info.name,
            mimeType = info.mimeType,
            album = AlbumKey(VOLUME, from),
            albumName = from,
            takenAtMillis = info.takenAtMillis ?: info.modifiedSeconds * 1000,
            modifiedAtSeconds = info.modifiedSeconds,
            sizeBytes = info.sizeBytes,
            width = 0,
            height = 0,
            durationMillis = 0,
            isFavourite = info.isFavourite,
        )
    }

    private fun jpeg(taken: String?, color: Int = Color.RED): ByteArray {
        val bitmap = createBitmap(64, 48).apply { eraseColor(color) }
        val file = File.createTempFile("tepal", ".jpg", context.cacheDir)
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        ExifInterface(file).apply {
            setLatLong(12.5, 77.25)
            if (taken != null) {
                // Without the offset Android only trusts a date close to the file's own.
                setAttribute(ExifInterface.TAG_DATETIME_ORIGINAL, taken)
                setAttribute(ExifInterface.TAG_OFFSET_TIME_ORIGINAL, "+05:30")
            }
            saveAttributes()
        }
        return file.readBytes().also { file.delete() }
    }

    private fun bytes(uri: Uri): ByteArray = ByteArrayOutputStream().also { out ->
        resolver.openInputStream(uri)!!.use { it.copyTo(out) }
    }.toByteArray()

    private fun sha256(uri: Uri) = MessageDigest.getInstance("SHA-256").digest(bytes(uri)).toList()

    private fun visibleNames(folder: String): List<String> = resolver.query(
        MediaStore.Images.Media.getContentUri(VOLUME),
        arrayOf(MediaColumns.DISPLAY_NAME),
        "${MediaColumns.RELATIVE_PATH}=?",
        arrayOf(folder),
        null,
    )!!.use { cursor -> buildList { while (cursor.moveToNext()) add(cursor.getString(0)) } }

    private fun everything() = Bundle().apply {
        putInt(MediaStore.QUERY_ARG_MATCH_PENDING, MediaStore.MATCH_INCLUDE)
        putInt(MediaStore.QUERY_ARG_MATCH_TRASHED, MediaStore.MATCH_INCLUDE)
    }
}
