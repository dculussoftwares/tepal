package com.dculus.tepal.core.media.changes

import android.Manifest
import android.content.ContentResolver
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.IntentSender
import android.content.pm.PackageManager
import android.database.Cursor
import android.graphics.ImageDecoder
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.os.StatFs
import android.os.storage.StorageManager
import android.provider.MediaStore
import android.provider.MediaStore.MediaColumns
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.io.InputStream

private const val QUERY_CHUNK = 500

/** Every byte is still read, but the picture is kept this small in memory. */
private const val CHECK_SIDE = 512

private val COLUMNS = arrayOf(
    MediaColumns._ID,
    MediaColumns.DISPLAY_NAME,
    MediaColumns.VOLUME_NAME,
    MediaColumns.RELATIVE_PATH,
    MediaColumns.MIME_TYPE,
    MediaColumns.SIZE,
    MediaColumns.DATE_MODIFIED,
    MediaColumns.DATE_TAKEN,
    MediaColumns.IS_PENDING,
    MediaColumns.IS_TRASHED,
    MediaColumns.IS_FAVORITE,
)

/** Plain calls into Android. Every decision is made by the caller. */
internal class AndroidMediaGateway(private val context: Context) : MediaGateway {
    private val resolver: ContentResolver get() = context.contentResolver

    override fun canManageMedia() =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && MediaStore.canManageMedia(context)

    override fun canReadOriginal() =
        context.checkSelfPermission(Manifest.permission.ACCESS_MEDIA_LOCATION) == PackageManager.PERMISSION_GRANTED

    override fun hidesLocationCleanly() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE

    override fun isVolumeAvailable(volume: String) =
        volume == MediaStore.VOLUME_EXTERNAL || volume in MediaStore.getExternalVolumeNames(context)

    override fun freeBytes(volume: String): Long? {
        val storage = context.getSystemService(StorageManager::class.java)
        val directory = storage.storageVolumes.firstOrNull { it.mediaStoreVolumeName == volume }?.directory
        return directory?.let { StatFs(it.path).availableBytes }
    }

    override fun find(uri: Uri): FileInfo? {
        val volume = uri.pathSegments.first()
        if (!isVolumeAvailable(volume)) throw FileNotFoundException("Volume $volume is not available")
        return query(uri, everything()) { it.info(uri) }.firstOrNull()
    }

    override fun findAll(uris: Collection<Uri>): Map<Uri, FileInfo> {
        val found = HashMap<Uri, FileInfo>()
        for ((volume, inVolume) in uris.groupBy { it.pathSegments.first() }) {
            if (!isVolumeAvailable(volume)) continue
            val byId = inVolume.associateBy { ContentUris.parseId(it) }
            for (ids in byId.keys.chunked(QUERY_CHUNK)) {
                val arguments = everything().where(
                    "${MediaColumns._ID} IN (${ids.joinToString(",") { "?" }})",
                    ids.map(Long::toString),
                )
                query(MediaStore.Files.getContentUri(volume), arguments) { cursor ->
                    val uri = byId.getValue(cursor.getLong(0))
                    found[uri] = cursor.info(uri)
                }
            }
        }
        return found
    }

    override fun findOwnPending(volume: String, relativePath: String): List<FileInfo> {
        val files = MediaStore.Files.getContentUri(volume)
        val arguments = everything().where(
            "${MediaColumns.RELATIVE_PATH}=? AND ${MediaColumns.OWNER_PACKAGE_NAME}=? AND ${MediaColumns.IS_PENDING}=1",
            listOf(relativePath, context.packageName),
        )
        return query(files, arguments) { it.info(ContentUris.withAppendedId(files, it.getLong(0))) }
    }

    override fun nameExists(volume: String, relativePath: String, name: String): Boolean {
        val arguments = everything().where(
            "${MediaColumns.RELATIVE_PATH}=? COLLATE NOCASE AND ${MediaColumns.DISPLAY_NAME}=? COLLATE NOCASE",
            listOf(relativePath, name),
        )
        return query(MediaStore.Files.getContentUri(volume), arguments) { true }.isNotEmpty()
    }

    override fun insertPending(file: NewFile): Uri {
        val collection = if (file.isVideo) {
            MediaStore.Video.Media.getContentUri(file.volume)
        } else {
            MediaStore.Images.Media.getContentUri(file.volume)
        }
        val values = ContentValues().apply {
            put(MediaColumns.DISPLAY_NAME, file.name)
            put(MediaColumns.MIME_TYPE, file.mimeType)
            put(MediaColumns.RELATIVE_PATH, file.relativePath)
            put(MediaColumns.IS_PENDING, 1)
            file.takenAtMillis?.let { put(MediaColumns.DATE_TAKEN, it) }
        }
        return resolver.insert(collection, values) ?: throw IOException("MediaStore did not create the file")
    }

    override fun openSource(uri: Uri, original: Boolean): InputStream {
        val source = if (original) MediaStore.setRequireOriginal(uri) else uri
        return resolver.openInputStream(source) ?: throw FileNotFoundException(uri.toString())
    }

    override fun openDestination(uri: Uri): DurableOutput {
        val descriptor = resolver.openFileDescriptor(uri, "w") ?: throw FileNotFoundException(uri.toString())
        val stream = ParcelFileDescriptor.AutoCloseOutputStream(descriptor)
        return object : DurableOutput() {
            override fun write(b: Int) = stream.write(b)

            override fun write(b: ByteArray, off: Int, len: Int) = stream.write(b, off, len)

            override fun sync() {
                stream.flush()
                descriptor.fileDescriptor.sync()
            }

            override fun close() = stream.close()
        }
    }

    override fun decodes(uri: Uri, isVideo: Boolean): Boolean = try {
        if (isVideo) {
            MediaMetadataRetriever().use {
                it.setDataSource(context, uri)
                it.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO) != null ||
                    it.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION) != null
            }
        } else {
            // Unlike BitmapFactory, this throws when part of the picture is missing.
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver, uri)) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                decoder.setTargetSampleSize(maxOf(1, maxOf(info.size.width, info.size.height) / CHECK_SIDE))
            }.recycle()
            true
        }
    } catch (_: Exception) {
        false
    }

    override fun setModified(uri: Uri, seconds: Long) {
        // MediaStore does not accept a modified date, but the file system takes it for our own file.
        @Suppress("DEPRECATION")
        val path = query(uri, everything(), arrayOf(MediaColumns.DATA)) { it.getString(0) }.firstOrNull() ?: return
        File(path).setLastModified(seconds * 1000)
    }

    override fun publish(uri: Uri) {
        resolver.update(uri, ContentValues().apply { put(MediaColumns.IS_PENDING, 0) }, null, null)
    }

    override fun rename(uri: Uri, name: String) {
        resolver.update(uri, ContentValues().apply { put(MediaColumns.DISPLAY_NAME, name) }, null, null)
    }

    override fun setFavourite(uri: Uri) {
        resolver.update(uri, ContentValues().apply { put(MediaColumns.IS_FAVORITE, 1) }, null, null)
    }

    override fun deleteOwnPending(uri: Uri) {
        val arguments = everything().where(
            "${MediaColumns.IS_PENDING}=1 AND ${MediaColumns.OWNER_PACKAGE_NAME}=?",
            listOf(context.packageName),
        )
        resolver.delete(uri, arguments)
    }

    override fun trashRequest(uris: List<Uri>, trashed: Boolean): IntentSender =
        MediaStore.createTrashRequest(resolver, uris, trashed).intentSender

    override fun favouriteRequest(uris: List<Uri>, favourite: Boolean): IntentSender =
        MediaStore.createFavoriteRequest(resolver, uris, favourite).intentSender

    override fun deleteRequest(uris: List<Uri>): IntentSender =
        MediaStore.createDeleteRequest(resolver, uris).intentSender

    override fun writeRequest(uri: Uri): IntentSender =
        MediaStore.createWriteRequest(resolver, listOf(uri)).intentSender

    private fun everything() = Bundle().apply {
        putInt(MediaStore.QUERY_ARG_MATCH_PENDING, MediaStore.MATCH_INCLUDE)
        putInt(MediaStore.QUERY_ARG_MATCH_TRASHED, MediaStore.MATCH_INCLUDE)
    }

    private fun Bundle.where(selection: String, values: List<String>) = apply {
        putString(ContentResolver.QUERY_ARG_SQL_SELECTION, selection)
        putStringArray(ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS, values.toTypedArray())
    }

    private fun <T> query(
        uri: Uri,
        arguments: Bundle,
        columns: Array<String> = COLUMNS,
        read: (Cursor) -> T,
    ): List<T> {
        val cursor = resolver.query(uri, columns, arguments, null) ?: throw IOException("MediaStore did not answer")
        return cursor.use {
            buildList { while (it.moveToNext()) add(read(it)) }
        }
    }

    private fun Cursor.info(uri: Uri) = FileInfo(
        uri = uri,
        name = getString(1).orEmpty(),
        volume = getString(2).orEmpty(),
        relativePath = getString(3).orEmpty(),
        mimeType = getString(4).orEmpty(),
        sizeBytes = getLong(5),
        modifiedSeconds = getLong(6),
        takenAtMillis = if (isNull(7)) null else getLong(7),
        isPending = getInt(8) == 1,
        isTrashed = getInt(9) == 1,
        isFavourite = getInt(10) == 1,
    )
}
