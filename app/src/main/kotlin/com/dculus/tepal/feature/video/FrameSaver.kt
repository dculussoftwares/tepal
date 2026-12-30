package com.dculus.tepal.feature.video

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.MediaStore
import androidx.exifinterface.media.ExifInterface
import com.dculus.tepal.core.media.CopyFormat
import com.dculus.tepal.core.media.MediaChanges
import com.dculus.tepal.core.media.MediaItem
import com.dculus.tepal.core.media.SaveResult
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

private const val JPEG_QUALITY = 95

/** Long enough to hold at least one frame of any video. */
private const val TONE_MAP_MILLIS = 500L

private val JPEG = CopyFormat("image/jpeg", "jpg")
private val EXIF_TIME = DateTimeFormatter.ofPattern("yyyy:MM:dd HH:mm:ss", Locale.US)
private val EXIF_OFFSET = DateTimeFormatter.ofPattern("xxx", Locale.US)
private val ISO_6709 = Regex("([+-]\\d+(?:\\.\\d+)?)([+-]\\d+(?:\\.\\d+)?)")

/** Saves one frame of a video as a photo beside it, at the video's full size and the way up it is shown. */
class FrameSaver(
    private val context: Context,
    private val probe: VideoProbe,
    private val exporter: VideoExporter,
    private val changes: MediaChanges,
    private val io: CoroutineDispatcher,
) {
    /** [positionMicros] is the time of the frame on screen. */
    suspend fun save(item: MediaItem, positionMicros: Long): VideoOutcome = withContext(io) {
        val folder = File(File(context.cacheDir, VIDEO_CACHE), UUID.randomUUID().toString())
        try {
            val info = probe.read(item.uri)
            if (!folder.mkdirs()) throw VideoFailure(VideoError.NoSpace)
            val keepLocation = changes.canKeepLocation()
            val source = if (keepLocation) MediaStore.setRequireOriginal(item.uri) else item.uri
            val frame = if (info.isHdr) toneMapped(item, info, positionMicros, folder) else frame(item.uri, positionMicros)
            val picture = File(folder, "frame.jpg")
            try {
                picture.outputStream().use {
                    if (!frame.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, it)) {
                        throw VideoFailure(VideoError.Failed)
                    }
                }
            } finally {
                frame.recycle()
            }
            val taken = item.takenAtMillis + positionMicros / 1_000
            describe(picture, taken, if (keepLocation) location(source) else null)
            val copyOf = item.copy(sizeBytes = picture.length(), takenAtMillis = taken)
            val result = changes.saveCopy(copyOf, JPEG) { output -> picture.inputStream().use { it.copyTo(output) } }
            when (result) {
                is SaveResult.Saved -> VideoOutcome.Saved(result.uri, picture.length())
                is SaveResult.Failed -> VideoOutcome.Failed(errorFor(result.reason))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: VideoFailure) {
            VideoOutcome.Failed(e.error)
        } catch (e: Exception) {
            VideoOutcome.Failed(if (e.message.orEmpty().contains("ENOSPC")) VideoError.NoSpace else VideoError.Failed)
        } catch (_: OutOfMemoryError) {
            VideoOutcome.Failed(VideoError.Failed)
        } finally {
            folder.deleteRecursively()
        }
    }

    private fun frame(uri: Uri, micros: Long): Bitmap = MediaMetadataRetriever().use { retriever ->
        retriever.setDataSource(context, uri)
        retriever.getFrameAtTime(micros, MediaMetadataRetriever.OPTION_CLOSEST) ?: throw VideoFailure(VideoError.NoFrame)
    }

    /**
     * An HDR frame read as it is would look washed out in a JPEG. The moment is first made into an ordinary (SDR)
     * video, with the same tone mapping as a smaller copy, and read from that. Fails rather than save a wrong picture.
     */
    private suspend fun toneMapped(item: MediaItem, info: VideoInfo, micros: Long, folder: File): Bitmap {
        val start = (micros / 1_000).coerceIn(0, maxOf(0, info.durationMillis - 1))
        val sdr = File(folder, "sdr.mp4")
        val job = ExportJob(
            input = item.uri,
            startMillis = start,
            endMillis = (start + TONE_MAP_MILLIS).takeIf { it < info.durationMillis },
            videoBitrate = info.videoBitrate,
            toneMapToSdr = true,
            removeAudio = true,
        )
        try {
            exporter.export(job, sdr) {}
        } catch (e: VideoFailure) {
            throw VideoFailure(if (e.error == VideoError.NoSpace) e.error else VideoError.NoFrame, e)
        }
        return frame(Uri.fromFile(sdr), 0)
    }

    private fun location(uri: Uri): Pair<Double, Double>? = try {
        MediaMetadataRetriever().use { retriever ->
            retriever.setDataSource(context, uri)
            val match = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_LOCATION)
                ?.let(ISO_6709::find)
            match?.let { it.groupValues[1].toDouble() to it.groupValues[2].toDouble() }
        }
    } catch (_: Exception) {
        null
    }

    /** MediaStore takes a photo's date from the file, so it has to be written into it. */
    private fun describe(picture: File, takenMillis: Long, location: Pair<Double, Double>?) {
        val taken = Instant.ofEpochMilli(takenMillis).atZone(ZoneId.systemDefault())
        ExifInterface(picture).apply {
            setAttribute(ExifInterface.TAG_DATETIME_ORIGINAL, EXIF_TIME.format(taken))
            // Frames of one video are told apart, and put in order, by the fraction of a second.
            setAttribute(ExifInterface.TAG_SUBSEC_TIME_ORIGINAL, String.format(Locale.US, "%03d", takenMillis.mod(1_000L)))
            setAttribute(ExifInterface.TAG_OFFSET_TIME_ORIGINAL, EXIF_OFFSET.format(taken))
            location?.let { setLatLong(it.first, it.second) }
            saveAttributes()
        }
    }
}
