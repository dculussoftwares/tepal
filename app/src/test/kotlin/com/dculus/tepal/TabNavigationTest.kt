package com.dculus.tepal

import android.Manifest.permission.READ_MEDIA_IMAGES
import android.Manifest.permission.READ_MEDIA_VIDEO
import android.app.Application
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.dculus.tepal.core.stats.ConsentChoices
import com.dculus.tepal.core.ui.TepalSizes
import org.junit.Rule
import org.junit.rules.ExternalResource
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class TabNavigationTest {
    // With access and an answered consent question, nothing is in front of the tabs.
    @get:Rule(order = 0)
    val access = object : ExternalResource() {
        override fun before() {
            val application = ApplicationProvider.getApplicationContext<Application>()
            shadowOf(application).grantPermissions(READ_MEDIA_IMAGES, READ_MEDIA_VIDEO)
            // Through the app's own controller, which has already read the store.
            (application as TepalApp).consent.save(ConsentChoices())
        }
    }

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<MainActivity>()

    private val isTab = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)

    private fun tab(label: Int) = compose.onNode(isTab and hasText(text(label)))

    private fun title(label: Int) = compose.onNode(isHeading() and hasText(text(label)))

    private fun text(id: Int) = compose.activity.getString(id)

    @Test
    fun `there are exactly four tabs, Photos, Albums, Search and Tools`() {
        compose.onAllNodes(isTab).assertCountEquals(4)
        tab(R.string.tab_photos).assertHeightIsAtLeast(TepalSizes.MinTouchTarget)
        tab(R.string.tab_albums).assertHeightIsAtLeast(TepalSizes.MinTouchTarget)
        tab(R.string.tab_search).assertHeightIsAtLeast(TepalSizes.MinTouchTarget)
        tab(R.string.tab_tools).assertHeightIsAtLeast(TepalSizes.MinTouchTarget)
    }

    @Test
    fun `opens on Photos`() {
        title(R.string.tab_photos).assertExists()
        title(R.string.tab_albums).assertDoesNotExist()
        tab(R.string.tab_photos).assertIsSelected()
        tab(R.string.tab_albums).assertIsNotSelected()
    }

    @Test
    fun `switching tabs changes the screen and the selected tab`() {
        tab(R.string.tab_albums).performClick()

        title(R.string.tab_albums).assertExists()
        title(R.string.tab_photos).assertDoesNotExist()
        tab(R.string.tab_albums).assertIsSelected()
        tab(R.string.tab_photos).assertIsNotSelected()

        tab(R.string.tab_photos).performClick()

        title(R.string.tab_photos).assertExists()
        tab(R.string.tab_photos).assertIsSelected()
        tab(R.string.tab_albums).assertIsNotSelected()
    }

    @Test
    fun `the selected tab survives the activity being recreated`() {
        tab(R.string.tab_albums).performClick()

        compose.activityRule.scenario.recreate()

        title(R.string.tab_albums).assertExists()
        tab(R.string.tab_albums).assertIsSelected()
    }
}
