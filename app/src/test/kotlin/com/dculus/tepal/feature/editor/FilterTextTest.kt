package com.dculus.tepal.feature.editor

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import androidx.core.graphics.createBitmap
import androidx.core.graphics.scale
import androidx.test.core.app.ApplicationProvider
import com.dculus.tepal.R
import com.dculus.tepal.feature.editor.edit.Adjustments
import com.dculus.tepal.feature.editor.edit.CropRect
import com.dculus.tepal.feature.editor.edit.EditCodec
import com.dculus.tepal.feature.editor.edit.EditParams
import com.dculus.tepal.feature.editor.edit.EditSaver
import com.dculus.tepal.feature.editor.edit.Filter
import com.dculus.tepal.feature.editor.edit.LoadResult
import com.dculus.tepal.feature.editor.edit.SaveOutcome
import com.dculus.tepal.feature.editor.edit.TextColour
import com.dculus.tepal.feature.editor.edit.TextItem
import com.dculus.tepal.feature.editor.edit.TextPainter
import com.dculus.tepal.feature.editor.edit.drawEdited
import com.dculus.tepal.feature.editor.edit.turnedPoint
import com.dculus.tepal.feature.editor.edit.uprightPoint
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class FilterTextTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val bytes = FakeBytes()
    private val changes = FakeChanges()
    private val painter = TextPainter(
        ApplicationProvider.getApplicationContext<Application>().resources.getFont(R.font.jakarta_bold),
    )
    private val saver by lazy {
        EditSaver(folder.root, bytes, changes, { 50_000_000 }, Dispatchers.Unconfined, painter)
    }

    private fun words(
        text: String = "Tepal",
        x: Float = 0.5f,
        y: Float = 0.5f,
        size: Float = 0.12f,
        angle: Float = 0f,
        colour: TextColour = TextColour.White,
        background: Boolean = false,
        id: Int = 1,
    ) = TextItem(id, text, x, y, size, angle, colour, background)

    /** Smooth, so that shrinking it for the preview does not itself make a difference. */
    private fun picture(width: Int, height: Int): Bitmap {
        val bitmap = createBitmap(width, height)
        val paint = Paint().apply {
            shader = LinearGradient(
                0f, 0f, width.toFloat(), height.toFloat(),
                intArrayOf(Color.rgb(20, 90, 40), Color.rgb(200, 180, 90), Color.rgb(40, 70, 170)),
                null, Shader.TileMode.CLAMP,
            )
        }
        Canvas(bitmap).drawPaint(paint)
        return bitmap
    }

    /** Saves a copy, and draws what the screen shows for the same choices. */
    private fun both(source: Bitmap, params: EditParams, previewPixels: Long): Pair<Bitmap, Bitmap> = runBlocking {
        val content = source.encode(Bitmap.CompressFormat.PNG)
        val item = item(mimeType = "image/png")
        bytes.files[item.uri] = content
        val photo = (saver.load(item, previewPixels) as LoadResult.Loaded).photo
        val outcome = saver.save(item, params, saver.plan(photo, params)) {}
        assertTrue("$outcome", outcome is SaveOutcome.Saved)
        assertArrayEquals("the original changed", content, bytes.files[item.uri])

        val preview = photo.preview
        val (width, height) = if (params.turns % 2 == 0) {
            preview.width to preview.height
        } else {
            preview.height to preview.width
        }
        val kept = params.crop.toPixels(width, height)
        val screen = createBitmap(kept.width(), kept.height())
        val canvas = Canvas(screen)
        canvas.translate(-kept.left.toFloat(), -kept.top.toFloat())
        val paint = Paint(Paint.FILTER_BITMAP_FLAG)
        params.colorMatrix()?.let { paint.colorFilter = ColorMatrixColorFilter(it) }
        drawEdited(canvas, preview, params, paint, painter)
        changes.saved.last().second.decode() to screen
    }

    private fun difference(a: Int, b: Int) =
        listOf(Color::red, Color::green, Color::blue).maxOf { abs(it(a) - it(b)) }

    /** The share of pixels that differ clearly. Glyph edges move by part of a pixel when scaled. */
    private fun assertAlike(saved: Bitmap, screen: Bitmap, allowed: Double) {
        val small = saved.scale(screen.width, screen.height)
        var off = 0
        for (y in 0 until screen.height) for (x in 0 until screen.width) {
            if (difference(small.getPixel(x, y), screen.getPixel(x, y)) > 40) off++
        }
        val share = off.toDouble() / (screen.width * screen.height)
        assertTrue("$share of pixels differ", share <= allowed)
    }

    private val written = listOf(
        words(y = 0.3f, angle = 20f, background = true),
        words("வணக்கம் 👋\nمرحبا", y = 0.7f, colour = TextColour.Yellow, id = 2),
    )

    @Test
    fun `the saved copy matches the screen with filter, adjustments, text, turns and crop`() {
        for (turns in 0..3) {
            val params = EditParams(
                turns = turns,
                crop = CropRect(0.1f, 0.05f, 0.95f, 0.9f),
                adjustments = Adjustments(brightness = 8, warmth = -20),
                filter = Filter.Vivid,
                strength = 70,
                texts = written,
            )

            val (saved, screen) = both(picture(480, 360), params, 1_000_000)

            assertEquals(screen.width to screen.height, saved.width to saved.height)
            assertAlike(saved, screen, 0.001)
        }
    }

    @Test
    fun `text keeps its place and size when the screen's picture is much smaller than the copy`() {
        val params = EditParams(filter = Filter.Sepia, texts = written)

        val (saved, screen) = both(picture(1600, 1200), params, 130_000)

        assertEquals(400 to 300, screen.width to screen.height)
        assertAlike(saved, screen, 0.015)
        // A check that the comparison can fail: without the words it does.
        val bare = both(picture(1600, 1200), params.copy(texts = emptyList()), 130_000).first
        var missed = false
        try {
            assertAlike(bare, screen, 0.015)
        } catch (_: AssertionError) {
            missed = true
        }
        assertTrue(missed)
    }

    @Test
    fun `text across the joins of strips is whole`() {
        // Strips of this picture are 1024 rows, so these words lie over a join.
        val params = EditParams(texts = listOf(words("Join", y = 1024f / 3000, size = 0.3f, angle = 90f)))

        val (saved, screen) = both(picture(600, 3000), params, 5_000_000)

        assertEquals(600 to 3000, screen.width to screen.height)
        assertAlike(saved, screen, 0.0002)
        assertTrue((1000..1050).any { y -> (0 until 600).any { saved.getPixel(it, y) == Color.WHITE } })
    }

    @Test
    fun `text keeps its own colour whatever the filter`() {
        val item = words("████", size = 0.3f, colour = TextColour.Red)

        val (saved, _) = both(picture(200, 200), EditParams(filter = Filter.Mono, texts = listOf(item)), 100_000)

        assertTrue(difference(TextColour.Red.argb, saved.getPixel(100, 100)) <= 2)
        val corner = saved.getPixel(3, 3)
        assertEquals(Color.red(corner), Color.blue(corner))
    }

    @Test
    fun `adjustments come first and the filter works on their result`() {
        val source = solid(8, 8, Color.rgb(100, 80, 60))
        val params = EditParams(adjustments = Adjustments(brightness = 50), filter = Filter.Sepia)

        val (saved, _) = both(source, params, 1_000_000)

        // Brightened to 150, 120, 90 and then turned sepia.
        assertTrue(difference(Color.rgb(168, 150, 117), saved.getPixel(3, 3)) <= 2)
    }

    @Test
    fun `strength goes from no change to the whole look, and every look differs`() {
        assertNull(Filter.None.colorMatrix(100))
        assertNull(Filter.Vivid.colorMatrix(0))
        assertFalse(EditParams(filter = Filter.Vivid, strength = 0).changesPicture)
        assertTrue(EditParams(filter = Filter.Vivid, strength = 1).changesPicture)
        val full = Filter.Noir.colorMatrix(100)!!
        val half = Filter.Noir.colorMatrix(50)!!
        assertEquals((1 + full[0]) / 2, half[0], 0.0001f)
        assertEquals(1f, half[18], 0f)
        val looks = Filter.entries.drop(1).map { it.colorMatrix(100)!!.toList() }
        assertEquals(looks.size, looks.distinct().size)
        assertEquals(looks.size + 1, Filter.entries.map { it.key }.distinct().size)
    }

    @Test
    fun `saved state survives a round trip, and damaged bytes are ignored`() {
        val steps = listOf(
            EditParams(),
            EditParams(
                turns = 3, crop = CropRect(0.1f, 0.2f, 0.8f, 0.9f), adjustments = Adjustments(contrast = -50),
                filter = Filter.Fade, strength = 33, texts = written,
            ),
        )

        val saved = EditCodec.encode(steps)

        assertEquals(steps, EditCodec.decode(saved))
        assertEquals(emptyList<EditParams>(), EditCodec.decode(saved.copyOf(saved.size - 3)))
        assertEquals(emptyList<EditParams>(), EditCodec.decode(ByteArray(0)))
    }

    @Test
    fun `typed words never appear when the choices are printed`() {
        val params = EditParams(texts = listOf(words("secret")))

        assertFalse("secret" in params.toString())
    }

    @Test
    fun `text stays on the same part of the picture through rotation and crop`() {
        var params = EditParams(crop = CropRect(0.5f, 0.5f, 1f, 1f)).withText(1, "a", 400, 200)
        val item = params.texts.single()
        assertEquals(0.75f, item.x, 0.001f)
        assertEquals(0.75f, item.y, 0.001f)
        repeat(4) {
            params = params.rotatedAnticlockwise()
            assertEquals("nothing is rewritten", item, params.texts.single())
            assertTrue(params.shows(params.texts.single()))
        }
        val elsewhere = params.copy(crop = CropRect(0f, 0f, 0.4f, 0.4f))
        assertFalse(elsewhere.shows(item))
        assertTrue(elsewhere.withTextInView(1).let { it.shows(it.texts.single()) })
    }

    @Test
    fun `new text is level on a turned picture and moves follow the screen`() {
        for (turns in 0..3) {
            val params = EditParams(turns = turns).withText(1, "a", 400, 200)
            val item = params.texts.single()
            assertEquals("level", 0f, TextItem.normal(item.angle + 90f * turns), 0.001f)

            val before = turnedPoint(item.x, item.y, turns)
            val moved = item.movedBy(0.1f, 0.2f, turns)
            val after = turnedPoint(moved.x, moved.y, turns)

            assertEquals("right $turns", before.first + 0.1f, after.first, 0.001f)
            assertEquals("down $turns", before.second + 0.2f, after.second, 0.001f)
            val back = uprightPoint(after.first, after.second, turns)
            assertEquals(moved.x, back.first, 0.001f)
            assertEquals(moved.y, back.second, 0.001f)
        }
    }

    @Test
    fun `a finger finds turned words, and a long limit never splits an emoji`() {
        val item = words("A long line of words", size = 0.1f, angle = 90f)
        val items = listOf(item)

        assertEquals(item, painter.at(items, 500f, 750f, 1000, 1000, 0f))
        assertNull(painter.at(items, 750f, 500f, 1000, 1000, 0f))
        val cut = TextItem.limit("a".repeat(TextItem.MAX_LENGTH - 1) + "👋")
        assertEquals(TextItem.MAX_LENGTH - 1, cut.length)
    }
}
