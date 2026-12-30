package com.dculus.tepal.feature.video

import android.content.Context
import android.net.Uri
import android.os.Looper
import android.provider.MediaStore
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.Metadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.container.MdtaMetadataEntry
import androidx.media3.container.Mp4LocationData
import androidx.media3.container.Mp4TimestampData
import androidx.media3.effect.Presentation
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.InAppMp4Muxer
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.VideoEncoderSettings
import java.io.File
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** One new video to make from [input]. */
data class ExportJob(
    val input: Uri,
    val startMillis: Long = 0,
    /** Null for the end of the video. */
    val endMillis: Long? = null,
    /** Null keeps the size. */
    val shortSide: Int? = null,
    /** Only used when the picture is encoded again. */
    val videoBitrate: Int? = null,
    val toneMapToSdr: Boolean = false,
    val removeAudio: Boolean = false,
    /** Written into the new file as when it was filmed. */
    val takenAtMillis: Long = 0,
    val keepLocation: Boolean = false,
)

/** Writes [ExportJob] to a private file. Throws [VideoFailure]; cancelling stops the work. */
fun interface VideoExporter {
    suspend fun export(job: ExportJob, output: File, onProgress: (Float) -> Unit)
}

private const val PROGRESS_EVERY_MILLIS = 200L

/**
 * Media3 Transformer. It copies the picture without encoding it again only when the cut starts at the very beginning.
 * A cut that starts later is encoded again, so that it starts on exactly the frame that was shown rather than on the
 * key frame before it. Sound is copied as it is.
 */
@OptIn(UnstableApi::class)
internal class TransformerExporter(private val context: Context) : VideoExporter {
    override suspend fun export(job: ExportJob, output: File, onProgress: (Float) -> Unit) =
        // Transformer must be used from one thread with a looper.
        withContext(Dispatchers.Main.immediate) {
            val done = CompletableDeferred<Unit>()
            val transformer = transformer(job)
            transformer.addListener(object : Transformer.Listener {
                override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                    done.complete(Unit)
                }

                override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) {
                    done.completeExceptionally(VideoFailure(errorFor(exportException), exportException))
                }
            })
            try {
                transformer.start(composition(job), output.path)
                val progress = ProgressHolder()
                while (!done.isCompleted) {
                    if (transformer.getProgress(progress) == Transformer.PROGRESS_STATE_AVAILABLE) {
                        onProgress(progress.progress / 100f)
                    }
                    delay(PROGRESS_EVERY_MILLIS)
                }
                done.await()
            } finally {
                if (!done.isCompleted) transformer.cancel()
            }
        }

    private fun transformer(job: ExportJob): Transformer {
        val builder = Transformer.Builder(context)
            .setLooper(Looper.getMainLooper())
            // Not streamable: the space it would reserve makes small files larger, and nothing here is streamed.
            .setMuxerFactory(InAppMp4Muxer.Factory { keep(it, job) }.setAttemptStreamableOutputEnabled(false))
        // Asking for a bitrate makes Transformer encode, so only when the picture is encoded anyway.
        val encodes = job.shortSide != null || job.startMillis > 0
        if (encodes && job.videoBitrate != null) {
            builder.setEncoderFactory(
                DefaultEncoderFactory.Builder(context)
                    .setRequestedVideoEncoderSettings(VideoEncoderSettings.Builder().setBitrate(job.videoBitrate).build())
                    .build(),
            )
        }
        // H.264 plays everywhere, which is what a smaller copy to send is for.
        if (job.shortSide != null) builder.setVideoMimeType(MimeTypes.VIDEO_H264)
        return builder.build()
    }

    private fun composition(job: ExportJob): Composition {
        val input = if (job.keepLocation) MediaStore.setRequireOriginal(job.input) else job.input
        val item = MediaItem.Builder().setUri(input)
        if (job.startMillis > 0 || job.endMillis != null) {
            item.setClippingConfiguration(
                MediaItem.ClippingConfiguration.Builder()
                    .setStartPositionMs(job.startMillis)
                    .apply { job.endMillis?.let(::setEndPositionMs) }
                    .build(),
            )
        }
        val edited = EditedMediaItem.Builder(item.build()).setRemoveAudio(job.removeAudio)
        job.shortSide?.let { edited.setEffects(Effects(emptyList(), listOf(Presentation.createForShortSide(it)))) }
        val sequence = if (job.removeAudio) {
            EditedMediaItemSequence.withVideoFrom(listOf(edited.build()))
        } else {
            EditedMediaItemSequence.withAudioAndVideoFrom(listOf(edited.build()))
        }
        return Composition.Builder(sequence)
            .apply { if (job.toneMapToSdr) setHdrMode(Composition.HDR_MODE_TONE_MAP_HDR_TO_SDR_USING_OPEN_GL) }
            .build()
    }

    /** The date is the original's. A location Android hid from us would be written as zeroes, so it is left out. */
    private fun keep(entries: MutableSet<Metadata.Entry>, job: ExportJob) {
        entries.removeAll { it is Mp4TimestampData }
        if (job.takenAtMillis > 0) {
            val seconds = Mp4TimestampData.unixTimeToMp4TimeSeconds(job.takenAtMillis)
            entries.add(Mp4TimestampData(seconds, seconds))
        }
        if (!job.keepLocation) {
            entries.removeAll { it is Mp4LocationData || (it is MdtaMetadataEntry && "location" in it.key) }
        }
    }
}

@OptIn(UnstableApi::class)
internal fun errorFor(error: ExportException): VideoError {
    val causes = generateSequence<Throwable>(error) { it.cause }.toList()
    return when {
        causes.any { it.message.orEmpty().contains("ENOSPC") } -> VideoError.NoSpace
        causes.any { it is android.media.MediaCodec.CryptoException || it is android.media.MediaDrmException } ->
            VideoError.Protected
        else -> when (error.errorCode) {
            ExportException.ERROR_CODE_IO_FILE_NOT_FOUND, ExportException.ERROR_CODE_IO_NO_PERMISSION -> VideoError.Gone
            ExportException.ERROR_CODE_DECODER_INIT_FAILED,
            ExportException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED,
            ExportException.ERROR_CODE_ENCODER_INIT_FAILED,
            ExportException.ERROR_CODE_ENCODING_FORMAT_UNSUPPORTED,
            ExportException.ERROR_CODE_VIDEO_FRAME_PROCESSING_FAILED,
            -> VideoError.Unsupported
            ExportException.ERROR_CODE_DECODING_FAILED, ExportException.ERROR_CODE_IO_UNSPECIFIED -> VideoError.Damaged
            else -> VideoError.Failed
        }
    }
}
