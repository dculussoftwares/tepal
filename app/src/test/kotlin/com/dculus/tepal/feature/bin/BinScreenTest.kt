package com.dculus.tepal.feature.bin

import android.app.Application
import android.content.ComponentName
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.dculus.tepal.R
import com.dculus.tepal.core.ui.TepalTheme
import com.dculus.tepal.core.ui.selection.SelectionState
import com.dculus.tepal.core.ui.selection.items
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w390dp-h900dp")
class BinScreenTest {
    @get:Rule(order = 0)
    val activity = object : ExternalResource() {
        override fun before() {
            val app = ApplicationProvider.getApplicationContext<Application>()
            shadowOf(app.packageManager)
                .addActivityIfNotPresent(ComponentName(app, ComponentActivity::class.java))
        }
    }

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val selection = SelectionState()
    private val pressed = mutableListOf<String>()
    private var state by mutableStateOf(BinState(items = items(1L..3L), totalBytes = 300))

    private fun show() = compose.setContent {
        TepalTheme {
            BinContent(
                state,
                selection,
                BinActions(
                    onBack = { pressed += "back" },
                    onRestore = { pressed += "restore" },
                    onDelete = { pressed += "delete" },
                    onConfirm = { pressed += "confirm" },
                ),
            )
        }
    }

    private fun text(id: Int) = compose.activity.getString(id)

    private fun button(label: String) = compose.onNode(hasClickAction() and hasText(label))

    @Test
    fun `the buttons act on everything until something is tapped`() {
        show()
        button(text(R.string.bin_restore_all)).performClick()
        button(text(R.string.bin_empty)).performClick()

        compose.onAllNodesWithContentDescription("Photo,", substring = true)[1].performClick()
        button("Restore 1").performClick()
        button("Delete 1").performClick()
        compose.onNode(hasText("1 selected", substring = true)).assertExists()

        assertEquals(listOf("restore", "delete", "restore", "delete"), pressed)
        assertEquals(setOf(2L), selection.ids)
    }

    @Test
    fun `an empty bin has no buttons but the way back`() {
        state = BinState(items = emptyList())
        show()

        button(text(R.string.bin_empty)).assertDoesNotExist()
        button(text(R.string.bin_back_to_albums)).performClick()

        assertEquals(listOf("back"), pressed)
    }

    @Test
    fun `partial access is said, full or partial`() {
        show()
        compose.onNode(hasText(text(R.string.bin_partial))).assertDoesNotExist()

        state = state.copy(partial = true)
        compose.onNode(hasText(text(R.string.bin_partial))).assertExists()

        state = state.copy(items = emptyList())
        compose.onNode(hasText(text(R.string.bin_partial))).assertExists()
    }

    @Test
    fun `our question for deleting for good warns it cannot be undone`() {
        state = state.copy(confirm = BinConfirm(items(1L..3L), everything = true))
        show()

        compose.onNode(hasText(text(R.string.bin_ask_empty))).assertExists()
        compose.onNode(hasText("can’t be restored", substring = true)).assertExists()
        button(text(R.string.bin_delete_forever)).performClick()

        assertEquals(listOf("confirm"), pressed)
    }

    @Test
    fun `each item says how long it has`() {
        val soon = System.currentTimeMillis() / 1000
        state = BinState(
            items = listOf(
                items(1L..1L).single().copy(binExpiresAtSeconds = soon),
                items(2L..2L).single().copy(binExpiresAtSeconds = null),
            ),
        )
        show()

        compose.onNode(hasContentDescription("last day", substring = true)).assertExists()
        compose.onNode(hasContentDescription("left", substring = true)).assertDoesNotExist()
    }
}
