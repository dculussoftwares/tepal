package com.dculus.tepal.feature.recap

import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.dculus.tepal.R
import com.dculus.tepal.core.ui.TepalLook
import com.dculus.tepal.core.ui.TepalTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w390dp-h844dp")
class RecapScreenTest {
    @get:Rule(order = 0)
    val activity = object : ExternalResource() {
        override fun before() {
            val app = RuntimeEnvironment.getApplication()
            shadowOf(app.packageManager).addActivityIfNotPresent(ComponentName(app, ComponentActivity::class.java))
        }
    }

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private fun text(id: Int) = context.getString(id)

    private val content = RecapState.Content(sample, listOf(2026, 2025), listOf(12), false, true, true)

    private val shared = mutableListOf<CardKind>()

    private fun show(state: RecapState, look: TepalLook = TepalLook.Day, choices: CardChoices = CardChoices()) =
        compose.setContent {
            TepalTheme(look) {
                RecapContent(
                    state,
                    choices,
                    busy = false,
                    painter = CardPainter(context),
                    pictures = { emptyMap<Picture, Bitmap>() },
                    actions = RecapActions(onShare = { card, _, _ -> shared += card.kind }),
                )
            }
        }

    @Test
    fun `the card is shown with its words and shares what is shown`() {
        show(content, TepalLook.Night)
        compose.onNodeWithText("Your 2026").assertExists()
        compose.onNodeWithContentDescription("My 2026", substring = true).assertExists()
        compose.onNodeWithText(text(R.string.recap_shows_people)).assertExists()
        compose.onNodeWithText(text(R.string.recap_share)).performScrollTo().assertIsEnabled().performClick()
        assertEquals(listOf(CardKind.Year), shared)
        compose.onNodeWithText(text(R.string.recap_partial)).assertExists()
        compose.onNodeWithText(text(R.string.recap_no_whatsapp)).assertExists()
    }

    @Test
    fun `too little to show says what is needed`() {
        show(RecapState.Empty, TepalLook.Tepal)
        compose.onNodeWithText(text(R.string.recap_nothing)).assertExists()
        compose.onNodeWithText(text(R.string.recap_share)).assertDoesNotExist()
    }

    @Test
    fun `nothing can be shared while the pictures load`() {
        compose.setContent {
            TepalTheme {
                RecapContent(
                    content,
                    CardChoices(),
                    busy = false,
                    painter = CardPainter(context),
                    pictures = { kotlinx.coroutines.awaitCancellation() },
                    actions = RecapActions(),
                )
            }
        }
        compose.onNodeWithText(text(R.string.recap_share)).performScrollTo().assertIsNotEnabled()
    }
}
