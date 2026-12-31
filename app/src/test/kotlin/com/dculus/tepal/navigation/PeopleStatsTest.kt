package com.dculus.tepal.navigation

import android.app.Application
import android.content.ComponentName
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.test.core.app.ApplicationProvider
import com.dculus.tepal.core.stats.ErrorType
import com.dculus.tepal.core.stats.Feature
import com.dculus.tepal.core.stats.Screen
import com.dculus.tepal.core.stats.Stats
import com.dculus.tepal.core.stats.StatsEvent
import com.dculus.tepal.feature.people.PeopleRoute
import com.dculus.tepal.feature.people.PeopleSettingsRoute
import com.dculus.tepal.feature.people.PersonRoute
import com.dculus.tepal.feature.settings.SettingsRoute
import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

/** Nothing about face groups may be counted: no screen of theirs, no person, not that the feature is used. */
@RunWith(RobolectricTestRunner::class)
class PeopleStatsTest {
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

    private val counted = mutableListOf<StatsEvent>()
    private lateinit var before: (StatsEvent) -> Unit

    @Before
    fun record() {
        before = Stats.sink
        Stats.sink = { counted += it }
    }

    @After
    fun restore() {
        Stats.sink = before
    }

    @Test
    fun `no People screen is counted`() {
        lateinit var controller: NavHostController
        compose.setContent {
            controller = rememberNavController()
            TrackScreens(controller)
            NavHost(controller, startDestination = PhotosRoute) {
                composable<PhotosRoute> {}
                composable<PeopleRoute> {}
                composable<PeopleSettingsRoute> {}
                composable<PersonRoute> {}
                composable<SettingsRoute> {}
            }
        }
        listOf(PeopleRoute, PeopleSettingsRoute, PersonRoute(7), SettingsRoute).forEach { route ->
            compose.runOnUiThread { controller.navigate(route) }
            compose.waitForIdle()
        }

        // The screens around them are counted, so the recording works.
        assertEquals(listOf(Screen.Photos, Screen.Settings).map(StatsEvent::ScreenOpened), counted)
    }

    @Test
    fun `there is nothing to count them with`() {
        val names = (Screen.entries + Feature.entries + ErrorType.entries).map { it.name.lowercase() }

        assertEquals(emptyList<String>(), names.filter { "people" in it || "person" in it || "face" in it })
    }

    @Test
    fun `the People screens do not report`() {
        val sources = File("src/main/kotlin/com/dculus/tepal/feature/people").walk().filter { it.extension == "kt" }
        val files = sources.toList()

        assertTrue(files.isNotEmpty())
        assertEquals(emptyList<String>(), files.filter { "core.stats" in it.readText() }.map { it.name })
    }
}
