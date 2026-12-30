package com.dculus.tepal.feature.editor

import android.graphics.Rect
import android.graphics.RectF
import androidx.compose.ui.geometry.Offset
import com.dculus.tepal.feature.editor.edit.Adjustments
import com.dculus.tepal.feature.editor.edit.CropHandle
import com.dculus.tepal.feature.editor.edit.CropMath
import com.dculus.tepal.feature.editor.edit.CropRect
import com.dculus.tepal.feature.editor.edit.CropShape
import com.dculus.tepal.feature.editor.edit.EditCodec
import com.dculus.tepal.feature.editor.edit.EditParams
import com.dculus.tepal.feature.editor.edit.Orientation
import com.dculus.tepal.feature.editor.edit.maxOutputPixels
import kotlin.math.abs
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class CropMathTest {
    private fun assertValid(crop: CropRect, width: Int, height: Int, context: String) {
        assertTrue("$context $crop", crop.left >= 0 && crop.top >= 0 && crop.right <= 1 && crop.bottom <= 1)
        assertTrue("$context $crop", crop.width > 0 && crop.height > 0)
        val pixels = crop.toPixels(width, height)
        assertTrue("$context $pixels", Rect(0, 0, width, height).contains(pixels))
        assertTrue("$context $pixels", pixels.width() >= 1 && pixels.height() >= 1)
    }

    private fun ratioOf(crop: CropRect, width: Int, height: Int) = crop.width * width / (crop.height * height)

    @Test
    fun `no drag of any handle can leave the picture or empty the frame`() {
        val random = Random(7)
        val sizes = listOf(4000 to 3000, 3000 to 4000, 20, 20 to 20, 1 to 1, 12000 to 900)
            .filterIsInstance<Pair<Int, Int>>()
        for ((width, height) in sizes) for (shape in CropShape.entries) for (turned in listOf(false, true)) {
            val ratio = shape.lockedRatio(turned, width, height)
            var crop = CropMath.largest(ratio)
            repeat(300) {
                val handle = CropHandle.entries.random(random)
                val dx = random.nextFloat() * 4 - 2
                val dy = random.nextFloat() * 4 - 2
                crop = CropMath.drag(crop, handle, dx, dy, ratio, width, height)
                val context = "$width x $height $shape $handle $dx $dy"
                assertValid(crop, width, height, context)
                if (ratio != null) assertEquals(context, ratio, crop.width / crop.height, ratio * 0.01f)
            }
        }
    }

    @Test
    fun `fixed shapes are the largest centred frame of that ratio`() {
        val expected = mapOf(
            CropShape.Square to 1f,
            CropShape.FourThree to 4f / 3,
            CropShape.SixteenNine to 16f / 9,
            CropShape.Original to 3000f / 4000,
        )
        for ((shape, ratio) in expected) {
            val crop = EditParams().withShape(shape, 3000, 4000).crop

            assertEquals("$shape", ratio, ratioOf(crop, 3000, 4000), 0.001f)
            assertEquals("$shape centred", 1f, crop.left + crop.right, 0.001f)
            assertEquals("$shape centred", 1f, crop.top + crop.bottom, 0.001f)
            assertTrue("$shape fills a side", crop.width > 0.999f || crop.height > 0.999f)
        }
    }

    @Test
    fun `picking a ratio again turns it, and free keeps the frame as it is`() {
        val wide = EditParams().withShape(CropShape.FourThree, 4000, 3000)
        val tall = wide.withShape(CropShape.FourThree, 4000, 3000)

        assertEquals(3f / 4, ratioOf(tall.crop, 4000, 3000), 0.001f)
        assertEquals(tall.crop, tall.withShape(CropShape.Free, 4000, 3000).crop)
        assertFalse(wide.withShape(CropShape.Square, 4000, 3000).shapeTurned)
    }

    @Test
    fun `free drags change one side only`() {
        val crop = CropMath.drag(CropRect.Full, CropHandle.Right, -0.25f, -0.25f, null, 100, 100)

        assertEquals(CropRect(0f, 0f, 0.75f, 1f), crop)
    }

    @Test
    fun `moving keeps the size and stops at the edge`() {
        val start = CropRect(0.25f, 0.25f, 0.75f, 0.75f)

        val moved = CropMath.drag(start, CropHandle.Move, 2f, -2f, 1f, 100, 100)

        assertEquals(CropRect(0.5f, 0f, 1f, 0.5f), moved)
    }

    @Test
    fun `turning four times brings the same frame back, and keeps the same pixels on the way`() {
        var params = EditParams(crop = CropRect(0.1f, 0.2f, 0.6f, 0.9f))
        val first = params
        repeat(4) { turn ->
            val before = Orientation(turns = params.turns)
            val next = params.rotatedAnticlockwise()
            val (w1, h1) = before.size(1000, 600)
            val (w2, h2) = Orientation(turns = next.turns).size(1000, 600)
            val source = before.sourceRect(params.crop.toPixels(w1, h1), 1000, 600)
            val after = Orientation(turns = next.turns).sourceRect(next.crop.toPixels(w2, h2), 1000, 600)
            assertTrue("turn $turn $source $after", abs(source.left - after.left) <= 1 && abs(source.top - after.top) <= 1)
            params = next
        }
        assertEquals(0, params.turns)
        assertEquals(first.crop.left, params.crop.left, 0.0001f)
        assertEquals(first.crop.bottom, params.crop.bottom, 0.0001f)
    }

    @Test
    fun `the source area of a turned crop is where the matrix maps from`() {
        for (mirrored in listOf(false, true)) for (turns in 0..3) {
            val orientation = Orientation(mirrored, turns)
            val (width, height) = orientation.size(60, 40)
            val turned = Rect(3, 5, width - 7, height - 11)
            val source = orientation.sourceRect(turned, 60, 40)

            val mapped = RectF(source).also { orientation.matrix(60, 40).mapRect(it) }

            assertEquals("$orientation", RectF(turned), mapped)
        }
    }

    @Test
    fun `a change is only counted when the picture would differ`() {
        assertFalse(EditParams().changesPicture)
        assertFalse(EditParams(shape = CropShape.Free).changesPicture)
        assertFalse(EditParams().withShape(CropShape.Original, 40, 30).changesPicture)
        assertTrue(EditParams(turns = 1).changesPicture)
        assertTrue(EditParams().withShape(CropShape.Square, 40, 30).changesPicture)
        assertTrue(EditParams(adjustments = Adjustments(colour = -1)).changesPicture)
        assertFalse(EditParams().rotatedAnticlockwise().let { it.rotatedAnticlockwise() }.turns == 0)
        assertNull(Adjustments.None.colorMatrix())
    }

    @Test
    fun `everything chosen survives being written down and read back`() {
        val params = EditParams(3, CropRect(0.1f, 0.2f, 0.3f, 0.4f), CropShape.SixteenNine, true, Adjustments(1, -2, 3, -4))

        assertEquals(listOf(params), EditCodec.decode(EditCodec.encode(listOf(params))))
    }

    @Test
    fun `handles are found at corners and edges, the middle moves and outside is nothing`() {
        val frame = androidx.compose.ui.geometry.Rect(100f, 100f, 300f, 300f)

        assertEquals(CropHandle.TopLeft, handleAt(Offset(90f, 90f), frame, 30f))
        assertEquals(CropHandle.Right, handleAt(Offset(310f, 200f), frame, 30f))
        assertEquals(CropHandle.Bottom, handleAt(Offset(200f, 295f), frame, 30f))
        assertEquals(CropHandle.Move, handleAt(Offset(200f, 200f), frame, 30f))
        assertNull(handleAt(Offset(20f, 200f), frame, 30f))
        // A frame smaller than the reach can still be moved.
        val small = androidx.compose.ui.geometry.Rect(100f, 100f, 130f, 130f)
        assertEquals(CropHandle.Move, handleAt(Offset(115f, 115f), small, 30f))
    }

    @Test
    fun `the memory budget follows free memory and never exceeds a quarter of the device`() {
        val mb = 1024L * 1024

        assertEquals(150 * mb, maxOutputPixels(1200 * mb, 200 * mb, 8000 * mb))
        assertEquals(125 * mb, maxOutputPixels(7000 * mb, 200 * mb, 2000 * mb))
        assertEquals(12 * mb, maxOutputPixels(100 * mb, 200 * mb, 2000 * mb))
    }
}
