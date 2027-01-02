package com.dculus.tepal.feature.privateshare

import android.graphics.Bitmap
import android.graphics.Color
import androidx.core.graphics.createBitmap
import com.dculus.tepal.core.faces.FaceBox
import java.io.File
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class BlurTest {
    private val oval = Oval(0.5f, 0.5f, 0.3f, 0.3f)

    private fun board(colour: (Int, Int) -> Int): Bitmap = createBitmap(120, 120).apply {
        for (y in 0 until height) for (x in 0 until width) setPixel(x, y, colour(x, y))
    }

    private fun Bitmap.pixels() = IntArray(width * height).also { getPixels(it, 0, width, 0, 0, width, height) }

    @Test
    fun `fine detail is gone, whatever it was, so it cannot be brought back`() {
        // Two different patterns with the same average in every block.
        val one = board { x, _ -> if (x % 2 == 0) Color.BLACK else Color.WHITE }
        val other = board { _, y -> if (y % 2 == 0) Color.BLACK else Color.WHITE }
        one.hide(oval)
        other.hide(oval)

        for (x in 45..75) for (y in 45..75) {
            assertTrue(Math.abs(Color.red(one.getPixel(x, y)) - Color.red(other.getPixel(x, y))) <= 1)
        }
    }

    @Test
    fun `only the oval changes`() {
        val picture = board { x, _ -> if (x % 2 == 0) Color.BLACK else Color.WHITE }
        val before = picture.pixels()

        picture.hide(oval)

        assertNotEquals(before[60 * 120 + 30], picture.getPixel(30, 60))
        for ((x, y) in listOf(0 to 0, 24 to 24, 110 to 60, 60 to 10)) {
            assertEquals(before[y * 120 + x], picture.getPixel(x, y))
        }
    }

    @Test
    fun `an oval over the edge, or with no size, does no harm`() {
        val picture = board { _, _ -> Color.GREEN }
        val before = picture.pixels()

        picture.hide(Oval(0f, 0f, 0.4f, 0.4f))
        picture.hide(Oval(2f, 2f, 0.1f, 0.1f))
        picture.hide(Oval(0.5f, 0.5f, 0f, 0f))

        assertArrayEquals(before, picture.pixels())
    }

    @Test
    fun `a tap leaves a face clear, blurs it again, adds a spot and takes it away`() {
        val faces = listOf(FaceBox(0.1f, 0.1f, 0.3f, 0.3f))

        val clear = tap(faces, Marks(), 0.2f, 0.2f, 100, 100)
        assertEquals(Marks(clear = setOf(0)), clear)
        assertEquals(emptyList<Oval>(), ovals(faces, clear, 100, 100))
        assertEquals(Marks(), tap(faces, clear, 0.2f, 0.2f, 100, 100))

        val spot = tap(faces, Marks(), 0.7f, 0.7f, 100, 200)
        assertEquals(listOf(Spot(0.7f, 0.7f)), spot.spots)
        // Round on the picture, whatever its shape.
        val made = ovals(faces, spot, 100, 200).last()
        assertEquals(made.radiusX * 100, made.radiusY * 200, 0.001f)
        assertEquals(Marks(), tap(faces, spot, 0.71f, 0.7f, 100, 200))
    }

    @Test
    fun `the oval is larger than the found face`() {
        val made = ovalOf(FaceBox(0.4f, 0.4f, 0.6f, 0.6f))

        assertTrue(made.radiusX > 0.1f && made.radiusY > 0.1f)
        assertTrue(made.holds(0.5f, 0.37f))
        assertFalse(made.holds(0.9f, 0.5f))
    }

    @Test
    fun `names are numbered, or kept with the copy's own ending`() {
        assertEquals("photo-2.jpg", shareName(null, 2, "jpg", emptySet()))
        assertEquals("IMG_7.jpg", shareName("IMG_7.HEIC", 1, "jpg", emptySet()))
        assertEquals("IMG_7-2.jpg", shareName("IMG_7.heic", 2, "jpg", setOf("img_7.jpg")))
        assertEquals("a.jpg", shareName("../a.png", 1, "jpg", emptySet()).let { File(it).name })
        assertEquals("photo.jpg", shareName(".jpg", 1, "jpg", emptySet()))
    }

    @Test
    fun `the app's own face finder is the same model as the face groups' one`() {
        assertArrayEquals(
            File("../facemodel/src/main/assets/faces/face_finder.tflite").readBytes(),
            File("src/main/assets/share/face_finder.tflite").readBytes(),
        )
    }
}
