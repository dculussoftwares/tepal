package com.dculus.tepal.feature.settings

import android.app.Application
import android.content.ComponentName
import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.dculus.tepal.R
import com.dculus.tepal.core.data.Settings
import com.dculus.tepal.core.data.ThemeChoice
import com.dculus.tepal.core.describe.DescribeState
import com.dculus.tepal.core.faces.facesOn
import com.dculus.tepal.core.faces.FacesState
import com.dculus.tepal.core.media.PhotoAccess
import com.dculus.tepal.core.ui.TepalSizes
import com.dculus.tepal.core.ui.TepalTheme
import org.junit.Assert.assertEquals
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
class SettingsScreensTest {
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

    private fun show(
        access: PhotoAccess = PhotoAccess.All,
        settings: Settings = Settings(),
        managesMedia: Boolean? = false,
        faces: FacesLine = FacesLine(FacesState.Off, 0),
        textBytes: Long = 0,
        describe: DescribeState = DescribeState.Unknown,
    ) = compose.setContent {
        TepalTheme {
            SettingsContent(
                SettingsUi(settings, access, managesMedia, "1.2.3", faces = faces, textBytes = textBytes, describe = describe),
                SettingsActions(
                    onBack = { done += "back" },
                    onChangeAccess = { done += "access" },
                    onWhatsApp = { done += "whatsapp $it" },
                    onOpenBin = { done += "bin" },
                    onManageMedia = { done += "manage" },
                    onTheme = { done += "theme $it" },
                    onStatistics = { done += "statistics $it" },
                    onCrashReports = { done += "crashes $it" },
                    onSource = { done += "source" },
                    onPrivacy = { done += "privacy" },
                    onLicences = { done += "licences" },
                    onFaces = { done += "faces" },
                    onRemoveText = { done += "remove text" },
                    onDescribe = { done += "describe" },
                ),
            )
        }
    }

    private fun text(id: Int) = compose.activity.getString(id)

    private fun node(id: Int) = compose.onNode(hasText(text(id)) and (hasClickAction() or isToggleable()))

    @Test
    fun `statistics and crash reports are off and change one at a time`() {
        show()

        node(R.string.consent_statistics).performScrollTo().assertIsOff().performClick()
        node(R.string.consent_crashes).performScrollTo().assertIsOff().performClick()

        assertEquals(listOf("statistics true", "crashes true"), done)
    }

    @Test
    fun `the download for text in photos has a row only when it is there, and is removed after a question`() {
        show(textBytes = 9_700_000)

        node(R.string.phototext_settings).performScrollTo().performClick()
        assertEquals(emptyList<String>(), done)
        compose.onNode(hasText(text(R.string.phototext_remove)) and hasClickAction() and !hasText(text(R.string.phototext_settings)))
            .performClick()

        assertEquals(listOf("remove text"), done)
    }

    @Test
    fun `without that download there is no row for it`() {
        show()

        compose.onNode(hasText(text(R.string.phototext_settings))).assertDoesNotExist()
    }

    @Test
    fun `the bin row opens the bin`() {
        show()

        node(R.string.settings_bin).performClick()

        assertEquals(listOf("bin"), done)
    }

    @Test
    fun `access is named and can be changed`() {
        show(access = PhotoAccess.Partial)

        compose.onNode(hasText(text(R.string.settings_access_some))).assertExists()
        node(R.string.settings_access).performClick()

        assertEquals(listOf("access"), done)
    }

    @Test
    fun `each switch row is one switch that says whether it is on`() {
        show(settings = Settings(whatsAppInPhotos = true), managesMedia = false)

        node(R.string.settings_whatsapp).assertIsOn().assertHeightIsAtLeast(TepalSizes.MinTouchTarget)
        node(R.string.settings_manage_media).assertIsOff()
        node(R.string.settings_whatsapp).performClick()
        // Only Android can change this one: the tap opens its screen and the switch stays as Android says.
        node(R.string.settings_manage_media).performClick()

        assertEquals(listOf("whatsapp false", "manage"), done)
        compose.onNode(
            SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Switch) and
                hasText(text(R.string.settings_whatsapp)),
        ).assertExists()
    }

    @Test
    fun `Android 11 has no media management row`() {
        show(managesMedia = null)

        compose.onNode(hasText(text(R.string.settings_manage_media))).assertDoesNotExist()
    }

    @Test
    fun `a theme is picked from the list`() {
        show(settings = Settings(theme = ThemeChoice.Day))

        node(R.string.theme_title).performClick()
        compose.onNode(hasText(text(R.string.theme_day)) and hasClickAction() and isToggleable().not()
            and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton)).assertIsSelected()
        compose.onNode(hasText(text(R.string.theme_night)) and hasClickAction()).performClick()

        assertEquals(listOf("theme Night"), done)
    }

    @Test
    fun `the face groups row says they are off and opens them`() {
        show()

        compose.onNode(hasText(text(R.string.settings_faces_off))).assertExists()
        node(R.string.settings_faces).performScrollTo().performClick()

        assertEquals(listOf("faces"), done)
    }

    @Test
    fun `the face groups row counts the people who have a name`() {
        show(faces = FacesLine(facesOn(), 6))

        compose.onNode(hasText("On, 6 people named")).assertExists()
    }

    @Test
    fun `one named person is one person`() {
        show(faces = FacesLine(facesOn(), 1))

        compose.onNode(hasText("On, 1 person named")).assertExists()
    }

    @Test
    fun `the search by description row says how far it is and opens its page`() {
        show(describe = DescribeState.On(1_200, 20_000, DescribeState.On.Activity.Running))

        compose.onNode(hasText("1,200 of 20,000 photos checked")).assertExists()
        node(R.string.describe_title).performScrollTo().performClick()

        assertEquals(listOf("describe"), done)
    }

    @Test
    fun `about shows the version and opens the source and licences`() {
        show()

        compose.onNode(hasText("1.2.3")).assertExists()
        node(R.string.settings_source).performScrollTo().performClick()
        node(R.string.settings_privacy).performScrollTo().performClick()
        node(R.string.settings_licences).performScrollTo().performClick()

        assertEquals(listOf("source", "privacy", "licences"), done)
    }

    @Test
    fun `the title and sections are headings`() {
        show()

        listOf(R.string.settings_title, R.string.settings_app, R.string.settings_about).forEach {
            compose.onNode(isHeading() and hasText(text(it))).assertExists()
        }
    }

    @Test
    fun `the licence list holds what was borrowed and what the build uses, and shows a licence's text`() {
        val licences = compose.activity.readLicences()

        assertEquals(listOf("font", "lumen"), licences.take(2).map { it.id })
        assertTrue(licences.any { it.id == "io.coil-kt.coil3:coil-compose" && "Apache" in it.detail })
        assertTrue("every entry has a licence text", licences.all { it.licenceText != null })

        compose.setContent { TepalTheme { LicencesContent(Result.success(licences), onBack = {}) } }
        compose.onNode(hasText(text(R.string.licences_font))).performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodes(hasText("SIL OPEN FONT LICENSE", substring = true)).fetchSemanticsNodes().isNotEmpty()
        }
    }
}
