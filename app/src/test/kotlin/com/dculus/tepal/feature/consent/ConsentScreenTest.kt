package com.dculus.tepal.feature.consent

import android.app.Application
import android.content.ComponentName
import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.dculus.tepal.R
import com.dculus.tepal.core.stats.ConsentChoices
import com.dculus.tepal.core.stats.PRIVACY_POLICY_URL
import com.dculus.tepal.core.ui.TepalTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class ConsentScreenTest {
    // A bare activity to draw into; the app's manifest does not declare one.
    @get:Rule(order = 0)
    val activity = object : ExternalResource() {
        override fun before() {
            shadowOf(application.packageManager)
                .addActivityIfNotPresent(ComponentName(application, ComponentActivity::class.java))
        }
    }

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val application: Application = ApplicationProvider.getApplicationContext()
    private val saved = mutableListOf<ConsentChoices>()

    private fun text(id: Int) = application.getString(id)

    private fun show() = compose.setContent { TepalTheme { ConsentScreen(onSave = { saved += it }) } }

    private fun switch(label: Int) = compose.onNode(isToggleable() and hasText(text(label)))

    private fun press(label: Int) = compose.onNode(hasText(text(label))).performScrollTo().performClick()

    @Test
    fun `both choices start on`() {
        show()

        switch(R.string.consent_statistics).assertIsOn()
        switch(R.string.consent_crashes).assertIsOn()
    }

    @Test
    fun `saving without touching a switch agrees to both`() {
        show()
        press(R.string.consent_save)

        assertEquals(listOf(ConsentChoices(usageStatistics = true, crashReports = true)), saved)
    }

    @Test
    fun `each switch is its own choice`() {
        show()
        switch(R.string.consent_crashes).performScrollTo().performClick()
        press(R.string.consent_save)

        assertEquals(listOf(ConsentChoices(usageStatistics = true)), saved)
    }

    @Test
    fun `not now refuses both, whatever the switches say`() {
        show()
        press(R.string.consent_not_now)

        assertEquals(listOf(ConsentChoices()), saved)
    }

    @Test
    fun `the privacy policy opens in another app`() {
        show()
        press(R.string.consent_policy)

        val intent = shadowOf(compose.activity).nextStartedActivity
        assertEquals(Intent.ACTION_VIEW, intent.action)
        assertEquals(PRIVACY_POLICY_URL, intent.dataString)
    }
}
