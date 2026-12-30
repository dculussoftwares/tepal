package com.dculus.tepal.feature.video

import kotlin.math.abs
import kotlin.math.min
import kotlin.math.pow

/** What a video file says about itself. Width and height are as shown, after rotation. */
data class VideoInfo(
    val durationMillis: Long,
    val width: Int,
    val height: Int,
    val videoBitrate: Int,
    val audioBitrate: Int,
    val frameRate: Int,
    val hasAudio: Boolean,
    val isHdr: Boolean,
) {
    val shortSide: Int get() = min(width, height)
}

enum class VideoError { NoSpace, Unsupported, Damaged, Protected, Gone, NotVerified, NotSmaller, NoFrame, CopyGone, Failed }

class VideoFailure(val error: VideoError, cause: Throwable? = null) : Exception(error.name, cause)

/** Shorter than this is not worth a video, and the handles could not be told apart. */
const val MIN_TRIM_MILLIS = 1_000L

/** The part to keep, in milliseconds from the start of the video. */
data class TrimRange(val startMillis: Long, val endMillis: Long) {
    val lengthMillis: Long get() = endMillis - startMillis

    fun withStart(millis: Long) = copy(startMillis = millis.coerceIn(0, maxOf(0, endMillis - MIN_TRIM_MILLIS)))

    fun withEnd(millis: Long, duration: Long) =
        copy(endMillis = millis.coerceIn(min(duration, startMillis + MIN_TRIM_MILLIS), duration))

    /** True when this is the whole video, so there is nothing to cut. */
    fun isWhole(duration: Long) = startMillis <= 0 && endMillis >= duration

    fun canSave(duration: Long) = duration > MIN_TRIM_MILLIS && lengthMillis >= MIN_TRIM_MILLIS && !isWhole(duration)
}

/** A smaller copy that can be made. [estimatedBytes] is only a guess, and is shown as "about". */
data class SmallerChoice(val shortSide: Int, val videoBitrate: Int, val estimatedBytes: Long)

private val PRESETS = listOf(1080 to 8_000_000, 720 to 4_000_000, 480 to 2_000_000)
private const val SMOOTH_FRAME_RATE = 40
private const val SMOOTH_EXTRA = 1.5
private const val BITRATE_BY_PIXELS = 0.75
private const val MIN_BITRATE = 500_000
private const val CONTAINER_OVERHEAD = 1.02

/** A copy that saves less than a tenth is not worth making. */
private const val WORTH_IT = 0.9

fun estimatedBytes(videoBitrate: Int, audioBitrate: Int, durationMillis: Long): Long =
    ((videoBitrate.toLong() + audioBitrate) * durationMillis / 8_000 * CONTAINER_OVERHEAD).toLong()

/** Only sizes below the video's own, and only when the copy is expected to be clearly smaller. */
fun smallerChoices(info: VideoInfo, sourceBytes: Long): List<SmallerChoice> =
    PRESETS.filter { (side, _) -> side < info.shortSide }.mapNotNull { (side, preset) ->
        val smooth = if (info.frameRate > SMOOTH_FRAME_RATE) SMOOTH_EXTRA else 1.0
        // Never more bits for a pixel than the original spends, or a lean original would grow.
        val share = (side.toDouble() / info.shortSide).pow(2 * BITRATE_BY_PIXELS)
        val bitrate = min(preset * smooth, info.videoBitrate * share).toInt().coerceAtLeast(MIN_BITRATE)
        val bytes = estimatedBytes(bitrate, info.audioBitrate, info.durationMillis)
        SmallerChoice(side, bitrate, bytes).takeIf { bytes < sourceBytes * WORTH_IT }
    }

/** How far a new video's length may be from what was asked: under a frame or two of audio and video rounding. */
const val DURATION_TOLERANCE_MILLIS = 500L

/** Encoders round sizes to their block size. */
private const val SIZE_TOLERANCE = 16

/** Whether [made] is what was asked for. Null when it is; otherwise the copy must be thrown away. */
fun problemWith(
    made: VideoInfo,
    source: VideoInfo,
    madeBytes: Long,
    expectedMillis: Long,
    expectedShortSide: Int,
    mustBeUnderBytes: Long? = null,
): VideoError? = when {
    madeBytes <= 0 || made.width <= 0 || made.height <= 0 -> VideoError.NotVerified
    abs(made.durationMillis - expectedMillis) > DURATION_TOLERANCE_MILLIS -> VideoError.NotVerified
    source.hasAudio && !made.hasAudio -> VideoError.NotVerified
    abs(made.shortSide - expectedShortSide) > SIZE_TOLERANCE -> VideoError.Unsupported
    // Turned on its side would have the right short side and the wrong shape.
    (made.width > made.height) != (source.width > source.height) && source.width != source.height ->
        VideoError.NotVerified
    mustBeUnderBytes != null && madeBytes >= mustBeUnderBytes -> VideoError.NotSmaller
    else -> null
}
