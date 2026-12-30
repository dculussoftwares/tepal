package com.dculus.tepal.feature.video

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

internal const val CLIP_FRAME_RATE = 30
private const val SAMPLE_RATE = 44_100
private const val AAC_SAMPLES = 1_024
private const val BAR = 8
private const val BAR_STEP = 3
private const val TIMEOUT_MICROS = 10_000L

private class Sample(val bytes: ByteArray, val info: MediaCodec.BufferInfo)

private class Track(val format: MediaFormat, val samples: List<Sample>)

/**
 * A real MP4 with picture and sound, made on the phone. A white bar moves three pixels right with every frame, so
 * any picture taken from the clip, or from a copy of it, says which frame it is. A key frame comes every second.
 */
internal fun writeClip(
    file: File,
    width: Int,
    height: Int,
    seconds: Int,
    rotation: Int = 0,
    bitrate: Int = 6_000_000,
    sound: Boolean = true,
) {
    val video = video(width, height, seconds, bitrate)
    val audio = if (sound) audio(seconds) else null
    val muxer = MediaMuxer(file.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
    muxer.setOrientationHint(rotation)
    muxer.setLocation(12.5f, 77.5f)
    val tracks = listOfNotNull(video, audio).map { it to muxer.addTrack(it.format) }
    muxer.start()
    tracks.forEach { (track, index) ->
        track.samples.forEach { muxer.writeSampleData(index, ByteBuffer.wrap(it.bytes), it.info) }
    }
    muxer.stop()
    muxer.release()
}

/** The number of the frame in [picture], which shows the clip turned by [rotation]. */
internal fun frameNumber(picture: Bitmap, rotation: Int = 0): Int {
    // Along the coded frame's width, near its lower edge where there is nothing but the bar.
    val codedWidth = if (rotation == 90) picture.height else picture.width
    val scale = codedWidth.toFloat()
    val bright = (0 until codedWidth).filter { x ->
        val pixel = if (rotation == 90) {
            picture.getPixel(picture.width / 8, x)
        } else {
            picture.getPixel(x, picture.height * 7 / 8)
        }
        Color.red(pixel) > 180 && Color.green(pixel) > 180 && Color.blue(pixel) > 180
    }
    check(bright.isNotEmpty() && scale > 0) { "no bar in the picture" }
    return ((bright.average() - BAR / 2) / BAR_STEP).roundToInt()
}

private fun video(width: Int, height: Int, seconds: Int, bitrate: Int): Track {
    val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
        setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
        setInteger(MediaFormat.KEY_BIT_RATE, bitrate)
        setInteger(MediaFormat.KEY_FRAME_RATE, CLIP_FRAME_RATE)
        setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
    }
    val encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
    encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
    val surface = encoder.createInputSurface()
    encoder.start()

    val paint = Paint()
    val random = Random(1)
    val samples = mutableListOf<Sample>()
    var made: MediaFormat? = null
    fun drain(toTheEnd: Boolean) {
        val info = MediaCodec.BufferInfo()
        while (true) {
            val index = encoder.dequeueOutputBuffer(info, if (toTheEnd) TIMEOUT_MICROS else 0)
            if (index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) made = encoder.outputFormat
            if (index >= 0) {
                if (info.size > 0 && info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0) {
                    info.presentationTimeUs = samples.size * 1_000_000L / CLIP_FRAME_RATE
                    samples += sample(encoder.getOutputBuffer(index)!!, info)
                }
                encoder.releaseOutputBuffer(index, false)
                if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return
            } else if (index == MediaCodec.INFO_TRY_AGAIN_LATER && !toTheEnd) {
                return
            }
        }
    }
    repeat(seconds * CLIP_FRAME_RATE) { frame ->
        val canvas: Canvas = surface.lockCanvas(null)
        canvas.drawColor(Color.rgb(20, 90, 40))
        // Blocks that change every frame, so the clip is not so easy to compress that no copy can be smaller.
        repeat(120) {
            paint.color = Color.rgb(random.nextInt(140), random.nextInt(140), random.nextInt(140))
            val x = random.nextInt(width).toFloat()
            val y = random.nextInt(height / 2).toFloat()
            canvas.drawRect(x, y, x + 24, y + 24, paint)
        }
        paint.color = Color.WHITE
        val left = (frame * BAR_STEP).toFloat()
        canvas.drawRect(left, 0f, left + BAR, height.toFloat(), paint)
        surface.unlockCanvasAndPost(canvas)
        Thread.sleep(15)
        drain(toTheEnd = false)
    }
    encoder.signalEndOfInputStream()
    drain(toTheEnd = true)
    encoder.stop()
    encoder.release()
    surface.release()
    return Track(made!!, samples)
}

private fun audio(seconds: Int): Track {
    val format = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, SAMPLE_RATE, 1).apply {
        setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
        setInteger(MediaFormat.KEY_BIT_RATE, 96_000)
        setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, AAC_SAMPLES * 2)
    }
    val encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
    encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
    encoder.start()
    val total = seconds * SAMPLE_RATE / AAC_SAMPLES
    var sent = 0
    var made: MediaFormat? = null
    val samples = mutableListOf<Sample>()
    val info = MediaCodec.BufferInfo()
    while (true) {
        if (sent <= total) {
            val input = encoder.dequeueInputBuffer(TIMEOUT_MICROS)
            if (input >= 0) {
                val time = sent * AAC_SAMPLES * 1_000_000L / SAMPLE_RATE
                if (sent == total) {
                    encoder.queueInputBuffer(input, 0, 0, time, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                } else {
                    val buffer = encoder.getInputBuffer(input)!!.order(ByteOrder.nativeOrder())
                    repeat(AAC_SAMPLES) {
                        val at = sent * AAC_SAMPLES + it
                        buffer.putShort((sin(2 * PI * 440 * at / SAMPLE_RATE) * 8_000).toInt().toShort())
                    }
                    encoder.queueInputBuffer(input, 0, AAC_SAMPLES * 2, time, 0)
                }
                sent++
            }
        }
        val index = encoder.dequeueOutputBuffer(info, TIMEOUT_MICROS)
        if (index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) made = encoder.outputFormat
        if (index >= 0) {
            if (info.size > 0 && info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0) {
                samples += sample(encoder.getOutputBuffer(index)!!, info)
            }
            encoder.releaseOutputBuffer(index, false)
            if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
        }
    }
    encoder.stop()
    encoder.release()
    return Track(made!!, samples)
}

private fun sample(buffer: ByteBuffer, info: MediaCodec.BufferInfo): Sample {
    val bytes = ByteArray(info.size)
    buffer.position(info.offset)
    buffer.get(bytes)
    val copy = MediaCodec.BufferInfo().apply { set(0, bytes.size, info.presentationTimeUs, info.flags) }
    return Sample(bytes, copy)
}
