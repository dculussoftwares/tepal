package com.dculus.tepal.feature.video

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

internal fun info(
    duration: Long = 60_000,
    width: Int = 1920,
    height: Int = 1080,
    videoBitrate: Int = 17_000_000,
    audioBitrate: Int = 128_000,
    frameRate: Int = 30,
    hasAudio: Boolean = true,
    isHdr: Boolean = false,
) = VideoInfo(duration, width, height, videoBitrate, audioBitrate, frameRate, hasAudio, isHdr)

class VideoRulesTest {
    @Test
    fun `the handles never come closer than one second`() {
        val range = TrimRange(0, 10_000)
        assertEquals(9_000, range.withStart(9_900).startMillis)
        assertEquals(1_000, TrimRange(0, 10_000).withEnd(100, 10_000).endMillis)
        assertEquals(10_000, range.withEnd(99_000, 10_000).endMillis)
        assertEquals(0, range.withStart(-5).startMillis)
    }

    @Test
    fun `there is nothing to save for the whole video or a video of under a second`() {
        assertFalse(TrimRange(0, 10_000).canSave(10_000))
        assertTrue(TrimRange(1, 10_000).canSave(10_000))
        assertTrue(TrimRange(0, 9_000).canSave(10_000))
        assertFalse(TrimRange(0, 800).canSave(800))
        assertEquals(800, TrimRange(0, 800).withEnd(10, 800).endMillis)
    }

    @Test
    fun `only sizes below the video's own are offered`() {
        val size = 130_000_000L
        assertEquals(listOf(720, 480), smallerChoices(info(), size).map { it.shortSide })
        assertEquals(listOf(1080, 720, 480), smallerChoices(info(width = 2160, height = 3840), 400_000_000).map { it.shortSide })
        assertEquals(emptyList<SmallerChoice>(), smallerChoices(info(width = 640, height = 480), size))
    }

    @Test
    fun `every offered copy is estimated clearly smaller, also for a lean original`() {
        val lean = info(videoBitrate = 3_000_000)
        val size = estimatedBytes(3_000_000, 128_000, 60_000)
        val choices = smallerChoices(lean, size)

        assertTrue(choices.isNotEmpty())
        assertTrue(choices.all { it.estimatedBytes < size * 0.9 && it.videoBitrate < 3_000_000 })
    }

    @Test
    fun `no choice is offered when nothing would be smaller`() {
        assertEquals(emptyList<SmallerChoice>(), smallerChoices(info(videoBitrate = 500_000), 3_000_000))
    }

    @Test
    fun `a faultless copy passes`() {
        assertNull(problemWith(info(10_200), info(), 100, 10_000, 1080))
    }

    @Test
    fun `a copy with the wrong length, no sound, the wrong size or no saving is refused`() {
        val source = info()
        assertEquals(VideoError.NotVerified, problemWith(info(10_600), source, 100, 10_000, 1080))
        assertEquals(VideoError.NotVerified, problemWith(info(hasAudio = false), source, 100, 60_000, 1080))
        assertEquals(VideoError.NotVerified, problemWith(info(), source, 0, 60_000, 1080))
        assertEquals(VideoError.Unsupported, problemWith(info(width = 1280, height = 720), source, 100, 60_000, 1080))
        assertEquals(VideoError.NotVerified, problemWith(info(width = 1080, height = 1920), source, 100, 60_000, 1080))
        assertEquals(VideoError.NotSmaller, problemWith(info(), source, 100, 60_000, 1080, mustBeUnderBytes = 100))
    }

    @Test
    fun `a video without sound may stay without`() {
        assertNull(problemWith(info(hasAudio = false), info(hasAudio = false), 100, 60_000, 1080))
    }
}
