package com.dculus.tepal.core.ui

import android.app.Application
import android.content.ComponentName
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import com.dculus.tepal.R
import com.dculus.tepal.core.media.AlbumKey
import com.dculus.tepal.core.media.MediaState
import com.dculus.tepal.core.places.PlaceIndex
import com.dculus.tepal.core.ui.selection.SelectionState
import com.dculus.tepal.feature.albums.AddPhotosScreen
import com.dculus.tepal.feature.albums.AddPhotosViewModel
import com.dculus.tepal.feature.albums.AlbumContent
import com.dculus.tepal.feature.albums.AlbumUiState
import com.dculus.tepal.feature.albums.AlbumsContent
import com.dculus.tepal.feature.albums.AlbumsUiState
import com.dculus.tepal.feature.bin.BinActions
import com.dculus.tepal.feature.bin.BinContent
import com.dculus.tepal.feature.bin.BinState
import com.dculus.tepal.feature.cleanup.CleanUpContent
import com.dculus.tepal.feature.cleanup.CleanUpState
import com.dculus.tepal.feature.photos.FakeRepository
import com.dculus.tepal.feature.places.PlaceScreen
import com.dculus.tepal.feature.places.PlacesScreen
import com.dculus.tepal.feature.search.SearchActions
import com.dculus.tepal.feature.search.SearchContent
import com.dculus.tepal.feature.search.SearchUiState
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Every screen that waits for the library says so. Photos is covered with its own tests. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w400dp-h900dp")
class LoadingPageTest {
    // A bare activity to draw into; the app's manifest does not declare one.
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

    private fun assertSaysLoading(text: Int = R.string.loading_photos, content: @Composable () -> Unit) {
        compose.mainClock.autoAdvance = false
        compose.setContent { TepalTheme { content() } }
        val node = compose.onNode(hasText(compose.activity.getString(text)))
        node.assertDoesNotExist()
        compose.mainClock.advanceTimeBy(1_000)
        node.assertExists()
    }

    private fun assertSaysFailed(content: @Composable () -> Unit) {
        compose.setContent { TepalTheme { content() } }
        compose.onNode(hasText(compose.activity.getString(R.string.photos_failed_title))).assertExists()
        compose.onNode(hasText(compose.activity.getString(R.string.loading_photos))).assertDoesNotExist()
    }

    @Test
    fun albums() = assertSaysLoading {
        AlbumsContent(AlbumsUiState.Loading, {}, {}, {}, {}, {}, {})
    }

    @Test
    fun `an album`() = assertSaysLoading {
        AlbumContent(AlbumUiState.Loading, SelectionState(), false, false, {}, {}, {})
    }

    @Test
    fun `adding photos to an album`() {
        val model = AddPhotosViewModel(AlbumKey("external_primary", "Pictures/A/"), FakeRepository(), SavedStateHandle())
        assertSaysLoading { AddPhotosScreen(model, {}, {}) }
    }

    @Test
    fun search() = assertSaysLoading {
        SearchContent(SearchUiState.Loading, "", {}, SelectionState(), SearchActions())
    }

    @Test
    fun `clean up`() = assertSaysLoading {
        CleanUpContent(CleanUpState.Loading, SelectionState(), {}, { _, _ -> }, {})
    }

    @Test
    fun bin() = assertSaysLoading { BinContent(BinState(), SelectionState(), BinActions()) }

    @Test
    fun places() = assertSaysLoading { PlacesScreen(PlaceIndex(), {}, {}) }

    @Test
    fun `one place`() = assertSaysLoading { PlaceScreen(PlaceIndex(), 1, SelectionState(), {}, {}) }

    @Test
    fun `places that cannot be read do not load for ever`() = assertSaysFailed {
        PlacesScreen(PlaceIndex(failed = true), {}, {})
    }

    @Test
    fun `a place that cannot be read does not load for ever`() = assertSaysFailed {
        PlaceScreen(PlaceIndex(failed = true), 1, SelectionState(), {}, {})
    }

    @Test
    fun `adding photos when they cannot be read does not load for ever`() {
        val repository = FakeRepository().apply { library.value = MediaState.Failed }
        val model = AddPhotosViewModel(AlbumKey("external_primary", "Pictures/A/"), repository, SavedStateHandle())
        assertSaysFailed { AddPhotosScreen(model, {}, {}) }
    }

    @Test
    fun `fits inside a page that scrolls`() = assertSaysLoading(R.string.loading) {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            LoadingPage(text = compose.activity.getString(R.string.loading))
        }
    }
}
