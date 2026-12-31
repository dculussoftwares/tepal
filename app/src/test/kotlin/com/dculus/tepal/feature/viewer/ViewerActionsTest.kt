package com.dculus.tepal.feature.viewer

import android.content.ComponentName
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import com.dculus.tepal.R
import com.dculus.tepal.core.ui.TepalSizes
import com.dculus.tepal.core.ui.TepalLook
import com.dculus.tepal.core.ui.TepalTheme
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class ViewerActionsTest {
    private val compose = createAndroidComposeRule<ComponentActivity>()

    /** The empty host activity is not in the app's manifest. */
    private val host = object : ExternalResource() {
        override fun before() {
            val app = RuntimeEnvironment.getApplication()
            shadowOf(app.packageManager)
                .addActivityIfNotPresent(ComponentName(app, ComponentActivity::class.java))
        }
    }

    @get:Rule
    val rules: RuleChain = RuleChain.outerRule(host).around(compose)

    private fun text(id: Int) = compose.activity.getString(id)

    private fun bottomBar(video: Boolean = false, onEdit: (() -> Unit)? = null) = compose.setContent {
        TepalTheme(TepalLook.Tepal) { ViewerBottomBar(video, onEdit, {}, {}, {}) }
    }

    private fun more(video: Boolean = false, onAlbum: (() -> Unit)? = null) = compose.setContent {
        TepalTheme { Column { MoreActions(item(1, video = video), {}, onAlbum, {}, {}, {}) } }
    }

    private fun shown(id: Int) = compose.onNodeWithText(text(id)).assertExists()

    private fun absent(id: Int) = compose.onNodeWithText(text(id)).assertDoesNotExist()

    @Test
    fun `without an editor there is no Edit button`() {
        bottomBar()

        absent(R.string.viewer_edit)
        shown(R.string.viewer_share)
        for (label in listOf(R.string.viewer_delete, R.string.viewer_more)) {
            compose.onNodeWithContentDescription(text(label)).assertHeightIsAtLeast(TepalSizes.MinTouchTarget)
        }
    }

    @Test
    fun `with an editor photos have Edit`() {
        bottomBar(onEdit = {})

        shown(R.string.viewer_edit)
    }

    @Test
    fun `videos never have Edit`() {
        bottomBar(video = true, onEdit = {})

        absent(R.string.viewer_edit)
    }

    @Test
    fun `without add to album there is no Album action, and no later features`() {
        more()

        absent(R.string.viewer_album)
        shown(R.string.viewer_print)
        shown(R.string.viewer_use_as)
        shown(R.string.viewer_rename)
        for (later in listOf("Lock", "Slideshow", "For you")) {
            compose.onNodeWithText(later, substring = true).assertDoesNotExist()
        }
    }

    @Test
    fun `with add to album the Album action is there`() {
        more(onAlbum = {})

        shown(R.string.viewer_album)
    }

    @Test
    fun `videos can't be printed or used as a picture`() {
        more(video = true)

        absent(R.string.viewer_print)
        absent(R.string.viewer_use_as)
        shown(R.string.viewer_rename)
    }
}
