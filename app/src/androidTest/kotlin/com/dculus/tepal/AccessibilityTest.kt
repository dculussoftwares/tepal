package com.dculus.tepal

import android.Manifest
import android.os.Build
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.accessibility.enableAccessibilityChecks
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.tryPerformAccessibilityChecks
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith

/**
 * Android's accessibility checks (labels, touch target sizes, contrast) on the screens that need no photos of the
 * test's own. The checks need Android 14.
 */
@RunWith(AndroidJUnit4::class)
@SdkSuppress(minSdkVersion = Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
class AccessibilityTest {
    // Granted before the activity starts, so the tabs are there rather than the welcome screen.
    @get:Rule(order = 0)
    val access = object : ExternalResource() {
        override fun before() {
            val instrumentation = InstrumentationRegistry.getInstrumentation()
            val app = instrumentation.targetContext.packageName
            listOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO)
                .forEach { instrumentation.uiAutomation.grantRuntimePermission(app, it) }
        }
    }

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<MainActivity>()

    @Before
    fun checkEverything() {
        compose.enableAccessibilityChecks()
    }

    private fun text(id: Int) = compose.activity.getString(id)

    private fun check() {
        compose.waitForIdle()
        compose.onAllNodes(isRoot()).onFirst().tryPerformAccessibilityChecks()
    }

    private fun press(label: Int) {
        compose.onNode(hasText(text(label)) or hasContentDescription(text(label))).performClick()
    }

    @Test
    fun toolsAndCleanUpPass() {
        if (compose.onAllNodes(hasText(text(R.string.consent_not_now))).fetchSemanticsNodes().isNotEmpty()) {
            press(R.string.consent_not_now)
        }
        press(R.string.tab_tools)
        compose.waitForIdle()
        check()
        press(R.string.cleanup_title)
        compose.waitForIdle()
        check()
    }

    @Test
    fun searchByDescriptionPasses() {
        if (compose.onAllNodes(hasText(text(R.string.consent_not_now))).fetchSemanticsNodes().isNotEmpty()) {
            press(R.string.consent_not_now)
        }
        press(R.string.tab_search)
        compose.waitForIdle()
        press(R.string.describe_card_see)
        compose.waitForIdle()
        check()
    }

    @Test
    fun consentPhotosAlbumsSearchSettingsAndLicencesPass() {
        // Asked once per installation, so not again when the test is repeated.
        if (compose.onAllNodes(hasText(text(R.string.consent_not_now))).fetchSemanticsNodes().isNotEmpty()) {
            check()
            press(R.string.consent_not_now)
        }
        check()
        press(R.string.tab_albums)
        check()
        press(R.string.tab_search)
        check()
        press(R.string.settings_title)
        check()
        press(R.string.theme_title)
        check()
        // The sheet's choice, not the row behind it that shows the same words.
        compose.onNode(hasText(text(R.string.theme_system)) and isSelectable()).performClick()
        // Below the edge on a small screen.
        compose.onNode(hasText(text(R.string.settings_licences))).performScrollTo().performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodes(hasText(text(R.string.licences_font))).fetchSemanticsNodes().isNotEmpty()
        }
        check()
    }
}
