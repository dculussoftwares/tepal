package com.dculus.tepal.core.clearer

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.ColorSpace
import android.graphics.Rect
import java.nio.ByteBuffer
import java.util.concurrent.Executors
import kotlin.math.abs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class EnlargerTest {
    private val threads = Executors.newFixedThreadPool(3)
    private val enlarger = Enlarger(FakeModel::open, 3, threads.asCoroutineDispatcher(), { 0 })

    @Before
    fun reset() = FakeModel.reset()

    @After
    fun stop() = threads.shutdown()

    private fun Bitmap.whole() = Rect(0, 0, width, height)

    private fun Bitmap.raw() = ByteArray(byteCount).also { copyPixelsToBuffer(ByteBuffer.wrap(it)) }

    /** What the fake model makes of a whole photo whose edges are repeated. */
    private fun expected(photo: Bitmap): (Int, Int, Int) -> Float {
        val raw = photo.raw()
        fun value(x: Int, y: Int, colour: Int) =
            (raw[(y.coerceIn(0, photo.height - 1) * photo.width + x.coerceIn(0, photo.width - 1)) * 4 + colour].toInt() and 0xFF)
        return { x, y, c ->
            value(x / 2, y / 2, c) * 0.5f + value(x / 2 - 20, y / 2, c) * 0.25f + value(x / 2, y / 2 - 20, c) * 0.25f
        }
    }

    private fun assertSame(photo: Bitmap, made: Bitmap, left: Int = 0, top: Int = 0) {
        val want = expected(photo)
        val raw = made.raw()
        var worst = 0f
        for (y in 0 until made.height) for (x in 0 until made.width) for (c in 0..2) {
            worst = maxOf(worst, abs(want(x + left * 2, y + top * 2, c) - (raw[(y * made.width + x) * 4 + c].toInt() and 0xFF)))
        }
        // One for rounding, and as much again each time a tile fades into another: twice where four meet.
        assertTrue("off by $worst", worst <= 3f)
    }

    @Test
    fun `a photo made in tiles is the same as one made in one piece`() = runBlocking {
        for ((width, height) in listOf(640 to 430, 209 to 50, 1 to 1, 30 to 700)) {
            val photo = scene(width, height)
            val made = enlarger.enlarge(photo, photo.whole(), emptyList())
            assertEquals(width * 2 to height * 2, made.width to made.height)
            assertSame(photo, made)
        }
        assertEquals(FakeModel.opened.get(), FakeModel.closed.get())
    }

    @Test
    fun `a part comes out as it will in the whole photo`() = runBlocking {
        val photo = scene(700, 500)
        assertSame(photo, enlarger.enlarge(photo, Rect(130, 90, 338, 350), emptyList()), 130, 90)
    }

    @Test
    fun `wide colours keep their colour space and values`() = runBlocking {
        val photo = scene(300, 220, ColorSpace.Named.DISPLAY_P3)
        val made = enlarger.enlarge(photo, photo.whole(), emptyList())
        assertEquals(ColorSpace.get(ColorSpace.Named.DISPLAY_P3), made.colorSpace)
        assertSame(photo, made)
    }

    @Test
    fun `the result is solid everywhere`() = runBlocking {
        val photo = scene(420, 420)
        val made = enlarger.enlarge(photo, photo.whole(), emptyList())
        assertTrue((0 until made.width).all { Color.alpha(made.getPixel(it, 407)) == 255 })
    }

    @Test
    fun `tiles are counted in order, and no more than allowed run at once`() = runBlocking {
        val photo = scene(1000, 640)
        val counted = ArrayList<Int>()
        enlarger.enlarge(photo, photo.whole(), emptyList()) { counted += it.done; assertEquals(20, it.total) }
        assertEquals((1..20).toList(), counted)
        assertEquals(20, FakeModel.runs.get())
        assertTrue(FakeModel.most.get() <= 3)
    }

    @Test
    fun `cancelling stops between tiles and closes the models`() {
        val photo = scene(1000, 640)
        assertThrows(CancellationException::class.java) {
            runBlocking {
                enlarger.enlarge(photo, photo.whole(), emptyList()) { if (it.done == 2) cancel() }
            }
        }
        assertTrue("${FakeModel.runs.get()}", FakeModel.runs.get() < 8)
        assertEquals(3, FakeModel.opened.get())
        assertEquals(3, FakeModel.closed.get())
    }

    @Test
    fun `a model that fails does not leave others open`() {
        FakeModel.onRun = { if (FakeModel.runs.get() == 4) throw OutOfMemoryError() }
        val photo = scene(1000, 640)
        assertThrows(OutOfMemoryError::class.java) {
            runBlocking { enlarger.enlarge(photo, photo.whole(), emptyList()) }
        }
        assertEquals(FakeModel.opened.get(), FakeModel.closed.get())
    }
}
