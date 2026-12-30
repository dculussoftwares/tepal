package com.dculus.tepal.core.media

import android.Manifest.permission.ACCESS_MEDIA_LOCATION
import android.content.ContentResolver
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.provider.MediaStore
import android.util.Log
import android.util.Size
import com.dculus.tepal.core.data.PhotoPrint
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.cancellation.CancellationException
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.ensureActive

private const val THUMBNAIL_PX = 96
private const val BUFFER_BYTES = 64 * 1024

/** Reads what is inside a file, without changing it. Call off the main thread. */
interface PrintReader {
    /** Null when the file cannot be opened now; a print without hashes when it opens but is no picture. */
    fun print(item: MediaItem): PhotoPrint?

    /**
     * False when Android blanks out where photos were taken. A photo and a copy that has lost its location then read
     * the same, so nothing may be called an exact copy.
     */
    val seesWholeFiles: Boolean

    /** SHA-256 of the whole file as it is now, or null when it cannot be read whole. Can be cancelled midway. */
    suspend fun digest(item: MediaItem): String?
}

/** Digests worked out since the app started, so that each file is hashed once. */
@Singleton
class DigestMemory @Inject constructor() {
    private data class Version(val id: Long, val modifiedAtSeconds: Long, val sizeBytes: Long)

    private val known = ConcurrentHashMap<Version, String>()

    private fun version(item: MediaItem) = Version(item.id, item.modifiedAtSeconds, item.sizeBytes)

    fun get(item: MediaItem): String? = known[version(item)]

    fun put(item: MediaItem, digest: String) {
        known[version(item)] = digest
    }
}

internal class AndroidPrintReader @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : PrintReader {
    private val resolver: ContentResolver = context.contentResolver

    override val seesWholeFiles: Boolean
        get() = context.checkSelfPermission(ACCESS_MEDIA_LOCATION) == PackageManager.PERMISSION_GRANTED

    override fun print(item: MediaItem): PhotoPrint? = try {
        val bitmap = resolver.loadThumbnail(item.uri, Size(THUMBNAIL_PX, THUMBNAIL_PX), null)
        val soft = if (bitmap.config == Bitmap.Config.HARDWARE) bitmap.copy(Bitmap.Config.ARGB_8888, false) else bitmap
        val pixels = IntArray(soft.width * soft.height)
        soft.getPixels(pixels, 0, soft.width, 0, 0, soft.width, soft.height)
        val look = lookOf(pixels, soft.width, soft.height)
        PhotoPrint(item.id, item.modifiedAtSeconds, look.across, look.down, look.colour)
    } catch (e: Exception) {
        Log.w("PrintReader", "Could not look at a photo", e)
        // A damaged file is remembered as such; one that is out of reach is tried again another time.
        if (opens(item)) PhotoPrint(item.id, item.modifiedAtSeconds, null, null, 0) else null
    }

    private fun opens(item: MediaItem): Boolean = try {
        resolver.openFileDescriptor(item.uri, "r")?.use { true } ?: false
    } catch (e: Exception) {
        false
    }

    override suspend fun digest(item: MediaItem): String? = if (!seesWholeFiles) null else try {
        // Fails rather than giving a file with its location blanked, should the permission go in the meantime.
        resolver.openInputStream(MediaStore.setRequireOriginal(item.uri))?.use { stream ->
            val sha = MessageDigest.getInstance("SHA-256")
            val buffer = ByteArray(BUFFER_BYTES)
            while (true) {
                coroutineContext.ensureActive()
                val read = stream.read(buffer)
                if (read < 0) break
                sha.update(buffer, 0, read)
            }
            sha.digest().joinToString("") { "%02x".format(it) }
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        // Gone, out of reach, or a failing provider: in every case it cannot be called the same as anything.
        null
    }
}

@Module
@InstallIn(SingletonComponent::class)
internal interface PrintReaderModule {
    @Binds
    fun printReader(reader: AndroidPrintReader): PrintReader
}
