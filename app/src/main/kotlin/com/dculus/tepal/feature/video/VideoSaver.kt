package com.dculus.tepal.feature.video

import android.net.Uri
import com.dculus.tepal.core.media.CopyFormat
import com.dculus.tepal.core.media.FailureReason
import com.dculus.tepal.core.media.MediaChanges
import com.dculus.tepal.core.media.MediaItem
import com.dculus.tepal.core.media.SaveResult
import java.io.File
import java.io.OutputStream
import java.util.UUID
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

private const val BUFFER = 128 * 1024

/** Left free beyond the new file, as core/media does. */
private const val SPACE_MARGIN = 64L * 1024 * 1024

private val MP4 = CopyFormat("video/mp4", "mp4")

/** How much room there is on the phone's own storage and on the volume of a video. Null when unknown. */
interface FreeSpace {
    fun cache(): Long?

    fun volume(name: String): Long?

    /** True when both are the same storage, so both files take from the same room. */
    fun sameStorage(volume: String): Boolean
}

sealed interface VideoOutcome {
    /** [lostHdr] when the original is HDR and the phone could only write an ordinary (SDR) copy. */
    data class Saved(val uri: Uri, val bytes: Long, val lostHdr: Boolean = false) : VideoOutcome

    data class Failed(val error: VideoError) : VideoOutcome
}

/**
 * Makes new videos: written to a private cache file, checked, then saved beside the original through
 * [MediaChanges.saveCopy]. The original is only read. Whatever happens, the cache file is removed.
 */
class VideoSaver(
    cacheDir: File,
    private val probe: VideoProbe,
    private val exporter: VideoExporter,
    private val changes: MediaChanges,
    private val space: FreeSpace,
    private val io: CoroutineDispatcher,
) {
    private val root = File(cacheDir, VIDEO_CACHE)
    private val one = Mutex()

    suspend fun info(item: MediaItem): VideoInfo = withContext(io) { probe.read(item.uri) }

    /** False when a saved copy is gone or damaged, so the original must not go to the bin in its favour. */
    suspend fun opens(copy: Uri): Boolean = withContext(io) {
        try {
            probe.read(copy)
            true
        } catch (_: VideoFailure) {
            false
        }
    }

    suspend fun trim(item: MediaItem, range: TrimRange, onProgress: (Float) -> Unit): VideoOutcome =
        run(item, onProgress) { source ->
            val end = range.endMillis.takeIf { it < source.durationMillis }
            val length = (end ?: source.durationMillis) - range.startMillis
            val share = length.toDouble() / source.durationMillis
            Plan(
                job = job(item, source).copy(
                    startMillis = range.startMillis,
                    endMillis = end,
                    videoBitrate = source.videoBitrate,
                ),
                expectedMillis = length,
                shortSide = source.shortSide,
                estimate = maxOf(
                    (item.sizeBytes * share).toLong(),
                    estimatedBytes(source.videoBitrate, source.audioBitrate, length),
                ),
            )
        }

    suspend fun makeSmaller(item: MediaItem, choice: SmallerChoice, onProgress: (Float) -> Unit): VideoOutcome =
        run(item, onProgress) { source ->
            Plan(
                job = job(item, source).copy(
                    shortSide = choice.shortSide,
                    videoBitrate = choice.videoBitrate,
                    toneMapToSdr = source.isHdr,
                ),
                expectedMillis = source.durationMillis,
                shortSide = choice.shortSide,
                estimate = choice.estimatedBytes,
                mustBeUnder = item.sizeBytes,
            )
        }

    private fun job(item: MediaItem, source: VideoInfo) = ExportJob(
        input = item.uri,
        // Asked for sound that is not there, Transformer would add a silent track.
        removeAudio = !source.hasAudio,
        takenAtMillis = item.takenAtMillis,
        keepLocation = changes.canKeepLocation(),
    )

    private class Plan(
        val job: ExportJob,
        val expectedMillis: Long,
        val shortSide: Int,
        val estimate: Long,
        val mustBeUnder: Long? = null,
    )

    private suspend fun run(
        item: MediaItem,
        onProgress: (Float) -> Unit,
        plan: (VideoInfo) -> Plan,
    ): VideoOutcome = withContext(io) {
        one.withLock {
            val folder = File(root, UUID.randomUUID().toString())
            try {
                val source = probe.read(item.uri)
                val planned = plan(source)
                requireSpace(item.album.volume, planned.estimate)
                if (!folder.mkdirs()) throw VideoFailure(VideoError.NoSpace)
                val made = File(folder, "video.mp4")
                exporter.export(planned.job, made) { onProgress(it * EXPORT_SHARE) }
                val copy = check(made, source, planned)
                publish(item, made, lostHdr = source.isHdr && !copy.isHdr, onProgress)
            } catch (e: CancellationException) {
                throw e
            } catch (e: VideoFailure) {
                VideoOutcome.Failed(e.error)
            } catch (e: Exception) {
                VideoOutcome.Failed(if (e.message.orEmpty().contains("ENOSPC")) VideoError.NoSpace else VideoError.Failed)
            } finally {
                folder.deleteRecursively()
            }
        }
    }

    /** The cache file and then the copy of it both have to fit. */
    private fun requireSpace(volume: String, estimate: Long) {
        val needed = estimate + estimate / 5
        val inCache = if (space.sameStorage(volume)) needed * 2 else needed
        val short = space.cache()?.let { it < inCache + SPACE_MARGIN } == true ||
            space.volume(volume)?.let { it < needed + SPACE_MARGIN } == true
        if (short) throw VideoFailure(VideoError.NoSpace)
    }

    private fun check(made: File, source: VideoInfo, plan: Plan): VideoInfo {
        val info = try {
            probe.read(Uri.fromFile(made))
        } catch (e: VideoFailure) {
            throw VideoFailure(VideoError.NotVerified, e)
        }
        problemWith(info, source, made.length(), plan.expectedMillis, plan.shortSide, plan.mustBeUnder)
            ?.let { throw VideoFailure(it) }
        return info
    }

    private suspend fun publish(
        item: MediaItem,
        made: File,
        lostHdr: Boolean,
        onProgress: (Float) -> Unit,
    ): VideoOutcome {
        val bytes = made.length()
        // The size is what core/media needs room for; the name, folder and date are still the original's.
        val result = changes.saveCopy(item.copy(sizeBytes = bytes), MP4) { output ->
            made.inputStream().use { input ->
                input.copyCancellably(output) { onProgress(EXPORT_SHARE + (1 - EXPORT_SHARE) * it / bytes) }
            }
        }
        return when (result) {
            is SaveResult.Saved -> VideoOutcome.Saved(result.uri, bytes, lostHdr)
            is SaveResult.Failed -> VideoOutcome.Failed(errorFor(result.reason))
        }
    }

    private companion object {
        const val EXPORT_SHARE = 0.9f
    }
}

private suspend fun java.io.InputStream.copyCancellably(output: OutputStream, copied: (Long) -> Unit) {
    val context = currentCoroutineContext()
    val buffer = ByteArray(BUFFER)
    var total = 0L
    while (true) {
        context.ensureActive()
        val length = read(buffer)
        if (length < 0) return
        output.write(buffer, 0, length)
        total += length
        copied(total)
    }
}

internal fun errorFor(reason: FailureReason): VideoError = when (reason) {
    FailureReason.NoSpace -> VideoError.NoSpace
    FailureReason.SourceMissing, FailureReason.StorageRemoved -> VideoError.Gone
    FailureReason.NotVerified -> VideoError.NotVerified
    else -> VideoError.Failed
}

internal const val VIDEO_CACHE = "video"

/** Removes what a run that was stopped midway left in the cache. Call it as the app starts. */
fun clearVideoLeftovers(cacheDir: File) {
    // Listed now, so that nothing made after this call can be among them.
    val old = File(cacheDir, VIDEO_CACHE).listFiles().orEmpty()
    if (old.isNotEmpty()) Thread { old.forEach { it.deleteRecursively() } }.start()
}
