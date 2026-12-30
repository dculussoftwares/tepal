package com.dculus.tepal.core.media.changes

import android.graphics.Color
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import java.io.File

private const val FRAMES = 10
private const val TIMEOUT_MICROS = 10_000L

/** A few frames of plain green, encoded here so that no recording has to be kept in the repository. */
internal fun testVideo(directory: File): ByteArray {
    val file = File.createTempFile("tepal", ".mp4", directory)
    val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, 320, 240).apply {
        setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
        setInteger(MediaFormat.KEY_BIT_RATE, 200_000)
        setInteger(MediaFormat.KEY_FRAME_RATE, 10)
        setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
    }
    val encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
    encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
    val surface = encoder.createInputSurface()
    val muxer = MediaMuxer(file.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
    encoder.start()
    repeat(FRAMES) {
        val canvas = surface.lockCanvas(null)
        canvas.drawColor(Color.GREEN)
        surface.unlockCanvasAndPost(canvas)
        Thread.sleep(40)
    }
    encoder.signalEndOfInputStream()

    val info = MediaCodec.BufferInfo()
    var track = -1
    var samples = 0L
    do {
        val index = encoder.dequeueOutputBuffer(info, TIMEOUT_MICROS)
        if (index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
            track = muxer.addTrack(encoder.outputFormat)
            muxer.start()
        }
        if (index >= 0) {
            if (info.size > 0 && info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0) {
                info.presentationTimeUs = samples++ * 100_000
                muxer.writeSampleData(track, encoder.getOutputBuffer(index)!!, info)
            }
            encoder.releaseOutputBuffer(index, false)
        }
    } while (index < 0 || info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM == 0)

    muxer.stop()
    muxer.release()
    encoder.stop()
    encoder.release()
    surface.release()
    return file.readBytes().also { file.delete() }
}
