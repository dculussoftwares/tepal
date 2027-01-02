package com.dculus.tepal.feature.phototext

import android.app.Application
import android.content.ClipData
import android.content.ComponentName
import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.Clipboard
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.NativeClipboard
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ApplicationProvider
import com.dculus.tepal.R
import com.dculus.tepal.core.models.PackState
import com.dculus.tepal.core.models.PackState.Failed.Reason
import com.dculus.tepal.core.models.PackState.Getting.Wait
import com.dculus.tepal.core.ui.TepalSizes
import com.dculus.tepal.core.ui.TepalTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w400dp-h900dp")
class PhotoTextScreenTest {
    // A bare activity to draw into; the app's manifest does not declare one.
    @get:Rule(order = 0)
    val activity = object : ExternalResource() {
        override fun before() {
            val app = ApplicationProvider.getApplicationContext<Application>()
            shadowOf(app.packageManager).addActivityIfNotPresent(ComponentName(app, ComponentActivity::class.java))
        }
    }

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val done = mutableListOf<String>()

    private fun show(step: PhotoTextStep, chosen: Set<Int>? = null, fontScale: Float = 1f) = compose.setContent {
        CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
            TepalTheme {
                PhotoTextContent(
                    PhotoTextUi(photo(), step, chosen),
                    PhotoTextActions(
                        onBack = { done += "back" },
                        onDownload = { done += "download" },
                        onConfirm = { done += "confirm" },
                        onRetry = { done += "retry" },
                        onCopy = { done += "copy $it" },
                        onChoose = { done += "choose $it" },
                        onToggle = { done += "toggle $it" },
                        onStopChoosing = { done += "stop" },
                    ),
                )
            }
        }
    }

    private fun text(id: Int, vararg values: Any) = compose.activity.getString(id, *values)

    private fun button(id: Int) = compose.onNodeWithText(text(id))

    private val found = PhotoTextStep.Found(FoundText(bill))

    @Test
    fun `the question names the size and the languages before anything is downloaded`() {
        show(PhotoTextStep.Ask)
        compose.onNode(hasText("MB", substring = true)).assertExists()
        compose.onNode(hasText(text(R.string.phototext_languages))).assertExists()
        button(R.string.phototext_not_now).performClick()
        button(R.string.phototext_download).performClick()
        assertEquals(listOf("back", "download"), done)
    }

    @Test
    fun `Google Play's own question can be answered`() {
        show(PhotoTextStep.Getting(PackState.Getting(0, 100, Wait.Confirmation)))
        button(R.string.phototext_confirm).performClick()
        assertEquals(listOf("confirm"), done)
    }

    @Test
    fun `waiting for Wi-Fi is said`() {
        show(PhotoTextStep.Getting(PackState.Getting(0, 0, Wait.Wifi)))
        button(R.string.phototext_wait_wifi).assertIsDisplayed()
    }

    @Test
    fun `a copy that is not from Google Play gets no useless button`() {
        show(PhotoTextStep.GetFailed(Reason.NotFromPlay))
        button(R.string.phototext_failed_play_title).assertIsDisplayed()
        button(R.string.phototext_try_again).assertDoesNotExist()
    }

    @Test
    fun `a failed download can be tried again`() {
        show(PhotoTextStep.GetFailed(Reason.NoSpace))
        button(R.string.phototext_try_again).performClick()
        assertEquals(listOf("retry"), done)
    }

    @Test
    fun `finds come first, each with its copy button, then everything`() {
        show(found)
        compose.onNodeWithContentDescription(text(R.string.phototext_copy_this, "₹240.00"))
            .assertHeightIsAtLeast(TepalSizes.MinTouchTarget).performClick()
        button(R.string.phototext_copy_all).performClick()
        button(R.string.phototext_select).performClick()
        assertEquals(listOf("copy ₹240.00", "copy ${found.text.whole}", "choose null"), done)
    }

    @Test
    fun `a phone number opens the phone app and never calls by itself`() {
        show(found)
        compose.onNode(hasText("98400 12345")).performClick()
        val intent = shadowOf(compose.activity).nextStartedActivity
        assertEquals(Intent.ACTION_DIAL, intent.action)
        assertEquals("tel:9840012345", intent.dataString)
        assertEquals(emptyList<String>(), done)
    }

    @Test
    fun `addresses open as what they are`() {
        assertEquals("https://www.a.in", Find(FindKind.Web, "www.a.in").opening()!!.second.dataString)
        assertEquals("http://a.in", Find(FindKind.Web, "http://a.in").opening()!!.second.dataString)
        assertEquals(Intent.ACTION_SENDTO, Find(FindKind.Email, "a@b.in").opening()!!.second.action)
        assertNull(Find(FindKind.Total, "₹1").opening())
    }

    @Test
    fun `lines are check boxes, and only chosen ones are copied`() {
        show(found, chosen = setOf(0))
        compose.onNode(hasText("Tea House") and isToggleable()).assertIsOn()
        compose.onNode(hasText("₹240.00") and isToggleable()).performScrollTo().assertIsOff().performClick()
        compose.onNodeWithText(compose.activity.resources.getQuantityString(R.plurals.phototext_copy_lines, 1, 1)).performClick()
        button(R.string.phototext_cancel).performClick()
        assertEquals(listOf("toggle 3", "copy Tea House", "stop"), done)
    }

    @Test
    fun `with nothing chosen there is nothing to copy`() {
        show(found, chosen = emptySet())
        button(R.string.phototext_copy_none).assertIsNotEnabled()
    }

    @Test
    fun `the buttons stay in view with large text`() {
        show(found, fontScale = 2f)
        button(R.string.phototext_copy_all).assertIsDisplayed()
        button(R.string.phototext_select).assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w800dp-h360dp-land")
    fun `the buttons stay in view on a phone held sideways`() {
        show(found, fontScale = 1.3f)
        button(R.string.phototext_copy_all).assertIsDisplayed()
        compose.onNodeWithContentDescription(text(R.string.back)).assertIsDisplayed()
    }

    @Test
    fun `no text and a lost photo are told apart`() {
        show(PhotoTextStep.Problem(PhotoTextProblem.Gone))
        button(R.string.phototext_gone_title).assertIsDisplayed()
        button(R.string.phototext_try_again).assertDoesNotExist()
    }

    @Test
    fun `a tap finds its line, also a little beside it and when zoomed`() {
        val photo = Rect(Offset(-300f, -400f), Offset(300f, 400f))
        val lines = bill.lines
        // Line 2 is at 20 to 25 percent of the height, on the left.
        assertEquals(2, lineAt(lines, photo, Offset(-300f + 0.2f * 600, -400f + 0.22f * 800), 24f))
        assertEquals(3, lineAt(lines, photo, Offset(-300f + 0.7f * 600, -400f + 0.265f * 800), 24f))
        assertNull(lineAt(lines, photo, Offset(0f, 300f), 24f))
        assertNull(lineAt(lines, Rect.Zero, Offset.Zero, 24f))
    }

    @Test
    fun `everything copied is marked private`() {
        var got: ClipEntry? = null
        val real = object : Clipboard {
            override suspend fun getClipEntry() = got
            override suspend fun setClipEntry(clipEntry: ClipEntry?) {
                got = clipEntry
            }
            override val nativeClipboard: NativeClipboard get() = error("not needed")
        }
        runBlocking { PrivateClipboard(real).copy("PIN 1234") }
        assertEquals("PIN 1234", got!!.clipData.getItemAt(0).text)
        assertTrue(got!!.clipData.description.extras.getBoolean("android.content.extra.IS_SENSITIVE"))
        runBlocking { PrivateClipboard(real).setClipEntry(ClipEntry(ClipData.newPlainText("", "part"))) }
        assertTrue(got!!.clipData.description.extras.getBoolean("android.content.extra.IS_SENSITIVE"))
    }
}
