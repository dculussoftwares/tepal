package com.dculus.tepal.feature.editor

import android.app.Application
import android.content.ComponentName
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.doubleClick
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import com.dculus.tepal.R
import com.dculus.tepal.core.ui.TepalSizes
import com.dculus.tepal.core.ui.TepalTheme
import com.dculus.tepal.feature.editor.edit.AdjustTool
import com.dculus.tepal.feature.editor.edit.Filter
import com.dculus.tepal.feature.editor.edit.TextColour
import com.dculus.tepal.feature.editor.edit.LoadResult
import com.dculus.tepal.feature.editor.edit.SaveOutcome
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class ScreenTest {
    /** A bare activity to host the screen, without adding a test manifest to the app. */
    @get:Rule(order = 0)
    val hostActivity = object : ExternalResource() {
        override fun before() {
            val app = ApplicationProvider.getApplicationContext<Application>()
            shadowOf(app.packageManager)
                .addActivityIfNotPresent(ComponentName(app, ComponentActivity::class.java))
        }
    }

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val images = FakeImages()
    private var closed = 0
    private val saved = mutableListOf<Uri>()
    private lateinit var model: EditorViewModel

    private fun show(fontScale: Float = 1f, id: Long = 1) {
        model = EditorViewModel(SavedStateHandle(mapOf("id" to id)), FakeRepository(item(1)), images)
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides androidx.compose.ui.unit.Density(density.density, fontScale),
            ) {
                TepalTheme { EditorScreen(model, onClose = { closed++ }, onSaved = { saved += it }) }
            }
        }
        compose.waitForIdle()
    }

    private fun text(id: Int, vararg values: Any) = compose.activity.getString(id, *values)

    private fun button(id: Int) = compose.onNodeWithText(text(id))

    private fun back() {
        compose.waitForIdle()
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
    }

    @Test
    fun `back with no changes closes at once`() {
        show()

        compose.onNodeWithContentDescription(text(R.string.editor_back)).performClick()

        assertEquals(1, closed)
        button(R.string.editor_leave_title).assertDoesNotExist()
    }

    @Test
    fun `system back with changes asks first, and only discard leaves`() {
        show()
        button(R.string.editor_rotate).performClick()

        back()
        assertEquals("asked", true, model.state.value.askToLeave)
        button(R.string.editor_leave_title).assertExists()
        button(R.string.editor_keep).performClick()
        compose.waitForIdle()
        button(R.string.editor_leave_title).assertDoesNotExist()
        assertEquals(0, closed)

        compose.onNodeWithContentDescription(text(R.string.editor_back)).performClick()
        button(R.string.editor_discard).performClick()
        assertEquals(1, closed)
        assertEquals(0, images.saves.size)
    }

    @Test
    fun `save is disabled with nothing to save and while saving, and the copy is reported once`() {
        show()
        button(R.string.editor_save).assertIsNotEnabled()

        button(R.string.editor_rotate).performClick()
        button(R.string.editor_save).assertIsEnabled().performClick()
        compose.waitForIdle()

        button(R.string.editor_save).assertIsNotEnabled()
        button(R.string.editor_saving).assertExists()

        val uri = Uri.parse("content://copy/1")
        images.outcome.complete(SaveOutcome.Saved(uri))
        compose.waitForIdle()

        assertEquals(listOf(uri), saved)
        assertEquals(1, closed)
    }

    @Test
    fun `back while saving cancels the save and stays`() {
        show()
        button(R.string.editor_rotate).performClick()
        button(R.string.editor_save).performClick()
        compose.waitForIdle()

        back()

        assertEquals(true, images.cancelled)
        assertEquals(0, closed)
        button(R.string.editor_save).assertIsEnabled()
    }

    @Test
    fun `the crop works without dragging`() {
        show()
        button(R.string.editor_shape_original).assertIsSelected()

        compose.onNodeWithText("1:1").performClick()

        compose.onNodeWithText("1:1").assertIsSelected()
        compose.onNodeWithText(text(R.string.editor_shape, "1:1")).assertExists()
        button(R.string.editor_reset).performScrollTo().performClick()
        button(R.string.editor_shape_original).assertIsSelected()
    }

    @Test
    fun `every slider can be set and reset through accessibility`() {
        show()
        button(R.string.editor_adjust).performClick()

        listOf(
            R.string.editor_brightness,
            R.string.editor_contrast,
            R.string.editor_warmth,
            R.string.editor_colour,
        ).forEachIndexed { index, name ->
            compose.onAllNodes(androidx.compose.ui.test.hasText(text(name)))[
                // The selected tool's name is also the heading.
                if (index == 0) 1 else 0,
            ].performClick()
            val slider = compose.onNode(
                hasContentDescription(text(name)) and
                    androidx.compose.ui.test.SemanticsMatcher.keyIsDefined(SemanticsActions.SetProgress),
            )

            slider.performSemanticsAction(SemanticsActions.SetProgress) { it(20f + index) }
            compose.waitForIdle()
            assertEquals(20 + index, model.state.value.params.adjustments[model.state.value.tool])
            compose.onNodeWithText("${20 + index}").assertExists()

            val reset = slider.fetchSemanticsNode().config[SemanticsActions.CustomActions].single()
            assertEquals(text(R.string.editor_reset_named, text(name)), reset.label)
            compose.runOnUiThread { reset.action() }
            compose.waitForIdle()
            assertEquals(0, model.state.value.params.adjustments[model.state.value.tool])
        }
    }

    @Test
    fun `the slider answers a finger above and below the bar`() {
        show()
        button(R.string.editor_adjust).performClick()
        val slider = compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.SetProgress))
        for (offset in listOf(-20, 20)) {
            slider.performTouchInput {
                swipe(center + Offset(0f, offset.dp.toPx()), centerRight + Offset(0f, offset.dp.toPx()))
            }
            compose.waitForIdle()
            assertEquals(50, model.state.value.params.adjustments.brightness)
            compose.runOnUiThread { model.resetAdjustment(AdjustTool.Brightness) }
        }
    }

    @Test
    fun `double tapping the value resets that slider`() {
        show()
        button(R.string.editor_adjust).performClick()
        compose.runOnUiThread {
            model.setAdjustment(AdjustTool.Brightness, 30)
            model.endChange()
        }
        compose.waitForIdle()

        compose.onNodeWithText("30").performTouchInput { doubleClick() }
        compose.waitForIdle()

        assertEquals(0, model.state.value.params.adjustments.brightness)
    }

    @Test
    fun `there is no Erase tool`() {
        show()

        compose.onNodeWithText("Erase").assertDoesNotExist()
    }

    private fun tab(id: Int) =
        compose.onNode(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab) and hasText(text(id)))

    @Test
    fun `a filter is picked from its tile and its strength set`() {
        show()
        tab(R.string.editor_filters).performClick()

        compose.onNodeWithText(text(R.string.editor_filter_mono)).performScrollTo().performClick()
        compose.onNodeWithText(text(R.string.editor_filter_mono)).assertIsSelected()
        compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.SetProgress))
            .performSemanticsAction(SemanticsActions.SetProgress) { it(40f) }
        compose.waitForIdle()

        assertEquals(Filter.Mono, model.state.value.params.filter)
        assertEquals(40, model.state.value.params.strength)
        button(R.string.editor_save).assertIsEnabled()
    }

    @Test
    fun `text can be added, changed, moved, sized, turned and deleted with buttons alone`() {
        show()
        tab(R.string.editor_text).performClick()
        button(R.string.editor_text_add).performClick()
        button(R.string.editor_text_done).assertIsNotEnabled()
        compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.SetText))
            .performTextInput("Hello")
        button(R.string.editor_text_done).performClick()
        compose.waitForIdle()

        val added = model.state.value.selectedText!!
        assertEquals("Hello", added.words)

        fun press(id: Int) {
            compose.onNodeWithContentDescription(text(id)).performScrollTo().performClick()
            compose.waitForIdle()
        }
        press(R.string.editor_text_bigger)
        press(R.string.editor_text_turn_right)
        press(R.string.editor_text_move_left)
        press(R.string.editor_text_move_down)
        // The colours scroll sideways by themselves; the button above them brings their row into the panel.
        button(R.string.editor_text_background).performScrollTo().performClick()
        press(R.string.editor_colour_red)
        compose.waitForIdle()

        val changed = model.state.value.selectedText!!
        assertTrue(changed.size > added.size && changed.x < added.x && changed.y > added.y)
        assertEquals(15f, changed.angle, 0.01f)
        assertEquals(TextColour.Red, changed.colour)
        assertTrue(changed.background)

        press(R.string.editor_text_delete)
        assertEquals(0, model.state.value.params.texts.size)
    }

    @Test
    fun `words on the photo can be dragged, and the whole movement is one step`() {
        show()
        tab(R.string.editor_text).performClick()
        compose.runOnUiThread {
            model.write(NEW_TEXT)
            model.finishWriting("Hello")
        }
        compose.waitForIdle()
        val before = model.state.value.selectedText!!

        compose.onNodeWithContentDescription(text(R.string.editor_preview)).performTouchInput {
            swipe(center, center + Offset(60f, 40f), durationMillis = 300)
        }
        compose.waitForIdle()

        val after = model.state.value.selectedText!!
        assertTrue("$before $after", after.x > before.x && after.y > before.y)
        compose.runOnUiThread { model.undo() }
        assertEquals(before, model.state.value.selectedText)
    }

    @Test
    fun `two fingers resize and turn the chosen words, as one step`() {
        show()
        tab(R.string.editor_text).performClick()
        compose.runOnUiThread {
            model.write(NEW_TEXT)
            model.finishWriting("Hello")
        }
        compose.waitForIdle()
        val before = model.state.value.selectedText!!

        compose.onNodeWithContentDescription(text(R.string.editor_preview)).performTouchInput {
            // Apart and round a quarter turn.
            down(0, center + Offset(-40f, 0f))
            down(1, center + Offset(40f, 0f))
            for (step in 1..10) {
                val angle = Math.toRadians(step * 9.0)
                val reach = 40f + step * 4f
                val finger = Offset((reach * kotlin.math.cos(angle)).toFloat(), (reach * kotlin.math.sin(angle)).toFloat())
                updatePointerTo(0, center - finger)
                updatePointerTo(1, center + finger)
                move()
            }
            up(0)
            up(1)
        }
        compose.waitForIdle()

        val after = model.state.value.selectedText!!
        assertEquals(before.size * 2, after.size, before.size * 0.3f)
        assertEquals(90f, after.angle, 15f)
        compose.runOnUiThread { model.undo() }
        assertEquals(before, model.state.value.selectedText)
    }

    @Test
    fun `a problem has a way out`() {
        images.result = LoadResult.Unsupported
        show()

        button(R.string.editor_problem_unsupported).assertExists()
        button(R.string.editor_go_back).performClick()

        assertEquals(1, closed)
    }

    @Test
    fun `controls stay at least 48dp with text at double size`() {
        show(fontScale = 2f)

        listOf(R.string.editor_save, R.string.editor_rotate).forEach {
            button(it).assertHeightIsAtLeast(TepalSizes.ButtonHeight)
        }
        listOf(R.string.editor_crop, R.string.editor_adjust).forEach {
            compose.onNode(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab) and hasText(text(it)))
                .assertHeightIsAtLeast(TepalSizes.MinTouchTarget)
        }
        button(R.string.editor_shape_original).performScrollTo().assertHeightIsAtLeast(TepalSizes.MinTouchTarget)
        compose.onNodeWithContentDescription(text(R.string.editor_back))
            .assertHeightIsAtLeast(TepalSizes.MinTouchTarget)
    }
}
