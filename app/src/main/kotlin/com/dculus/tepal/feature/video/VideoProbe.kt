package com.dculus.tepal.feature.video

import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import java.io.FileNotFoundException

/** Reads what a video is. Throws [VideoFailure] when it is gone, protected or cannot be read. */
fun interface VideoProbe {
    fun read(uri: Uri): VideoInfo
}

private const val DEFAULT_FRAME_RATE = 30

internal class AndroidVideoProbe(private val context: Context) : VideoProbe {
    override fun read(uri: Uri): VideoInfo {
        val extractor = MediaExtractor()
        try {
            // Opened first, so a file that is gone is told apart from one that is damaged.
            val descriptor = context.contentResolver.openFileDescriptor(uri, "r") ?: throw FileNotFoundException()
            return descriptor.use { file ->
                extractor.setDataSource(file.fileDescriptor)
                if (!extractor.psshInfo.isNullOrEmpty()) throw VideoFailure(VideoError.Protected)
                val formats = (0 until extractor.trackCount).map(extractor::getTrackFormat)
                val video = formats.firstOrNull { it.mime.startsWith("video/") } ?: throw VideoFailure(VideoError.Damaged)
                val audio = formats.firstOrNull { it.mime.startsWith("audio/") }
                describe(uri, video, audio, file.statSize)
            }
        } catch (e: VideoFailure) {
            throw e
        } catch (e: FileNotFoundException) {
            throw VideoFailure(VideoError.Gone, e)
        } catch (e: SecurityException) {
            throw VideoFailure(VideoError.Gone, e)
        } catch (e: Exception) {
            throw VideoFailure(VideoError.Damaged, e)
        } finally {
            extractor.release()
        }
    }

    private fun describe(uri: Uri, video: MediaFormat, audio: MediaFormat?, bytes: Long): VideoInfo =
        MediaMetadataRetriever().use { retriever ->
            retriever.setDataSource(context, uri)
            fun number(key: Int) = retriever.extractMetadata(key)?.toLongOrNull()
            val duration = number(MediaMetadataRetriever.METADATA_KEY_DURATION) ?: 0
            var width = video.int(MediaFormat.KEY_WIDTH) ?: 0
            var height = video.int(MediaFormat.KEY_HEIGHT) ?: 0
            if (duration <= 0 || width <= 0 || height <= 0) throw VideoFailure(VideoError.Damaged)
            val rotation = number(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION) ?: 0
            if (rotation % 180 != 0L) width = height.also { height = width }
            val audioBitrate = audio?.int(MediaFormat.KEY_BIT_RATE) ?: if (audio == null) 0 else 128_000
            val overall = (bytes.coerceAtLeast(0) * 8_000 / duration).toInt()
            val transfer = video.int(MediaFormat.KEY_COLOR_TRANSFER)
            VideoInfo(
                durationMillis = duration,
                width = width,
                height = height,
                videoBitrate = video.int(MediaFormat.KEY_BIT_RATE) ?: (overall - audioBitrate).coerceAtLeast(1),
                audioBitrate = audioBitrate,
                frameRate = video.int(MediaFormat.KEY_FRAME_RATE) ?: DEFAULT_FRAME_RATE,
                hasAudio = audio != null,
                isHdr = transfer == MediaFormat.COLOR_TRANSFER_ST2084 || transfer == MediaFormat.COLOR_TRANSFER_HLG,
            )
        }

    private val MediaFormat.mime: String get() = getString(MediaFormat.KEY_MIME).orEmpty()

    // Some files give the frame rate as a float, where getInteger throws.
    private fun MediaFormat.int(key: String): Int? =
        if (containsKey(key)) getNumber(key)?.toInt()?.takeIf { it > 0 } else null
}
