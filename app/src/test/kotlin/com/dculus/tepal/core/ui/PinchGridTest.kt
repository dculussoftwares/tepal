package com.dculus.tepal.core.ui

import android.app.Application
import android.content.ComponentName
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pinch
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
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
@Config(qualifiers = "w390dp-h900dp")
class PinchGridTest {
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

    @Test
    fun `gridColumns computes expected bounds for phone and tablet`() {
        val phone = gridColumns(390.dp)
        assertEquals(3, phone.default)
        assertEquals(2, phone.min)
        assertEquals(6, phone.max)

        val tablet = gridColumns(800.dp)
        assertEquals(7, tablet.default)
        assertEquals(2, tablet.min)
        assertEquals(8, tablet.max)

        val cleanupPhone = gridColumns(390.dp, defaultMin = 2, minTileSize = 72.dp, maxCap = 6)
        assertEquals(3, cleanupPhone.default)
        assertEquals(2, cleanupPhone.min)
        assertEquals(5, cleanupPhone.max)
    }

    @Test
    fun `thumbnailBucket rounds up to shared sizes`() {
        assertEquals(192, thumbnailBucket(120))
        assertEquals(192, thumbnailBucket(192))
        assertEquals(256, thumbnailBucket(193))
        assertEquals(256, thumbnailBucket(256))
        assertEquals(384, thumbnailBucket(333))
        assertEquals(512, thumbnailBucket(512))
        assertEquals(768, thumbnailBucket(600))
        assertEquals(1080, thumbnailBucket(1080))
    }

    @Test
    fun `pinch in increases columns and pinch out decreases columns`() {
        var reportedColumns by mutableIntStateOf(0)
        compose.setContent {
            val pinch = rememberPinchGridState()
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val columns = rememberGridColumns(maxWidth)
                reportedColumns = columns.count
                LazyVerticalGrid(
                    columns = GridCells.Fixed(columns.count),
                    state = rememberLazyGridState(),
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("grid")
                        .pinchToResizeGrid(pinch, columns),
                ) {
                    items((1..24).toList(), key = { it }) { id ->
                        Box(Modifier.aspectRatio(1f)) {
                            Text("$id")
                        }
                    }
                }
            }
        }

        assertEquals(3, reportedColumns)

        // Pinch in (fingers move closer) -> more columns.
        compose.onNodeWithTag("grid").performTouchInput {
            pinch(
                start0 = Offset(width * 0.2f, height * 0.4f),
                end0 = Offset(width * 0.45f, height * 0.4f),
                start1 = Offset(width * 0.8f, height * 0.4f),
                end1 = Offset(width * 0.55f, height * 0.4f),
                durationMillis = 300,
            )
        }
        compose.waitForIdle()
        assertTrue("Expected more than 3 columns after pinch in, got $reportedColumns", reportedColumns > 3)

        val afterPinchIn = reportedColumns

        // Pinch out (fingers spread apart) -> fewer columns.
        compose.onNodeWithTag("grid").performTouchInput {
            pinch(
                start0 = Offset(width * 0.45f, height * 0.4f),
                end0 = Offset(width * 0.1f, height * 0.4f),
                start1 = Offset(width * 0.55f, height * 0.4f),
                end1 = Offset(width * 0.9f, height * 0.4f),
                durationMillis = 300,
            )
        }
        compose.waitForIdle()
        assertTrue("Expected fewer than $afterPinchIn columns after pinch out, got $reportedColumns", reportedColumns < afterPinchIn)
    }

    @Test
    fun `pinch clamps within min and max bounds`() {
        var reportedColumns by mutableIntStateOf(0)
        compose.setContent {
            val pinch = rememberPinchGridState()
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val columns = rememberGridColumns(maxWidth)
                reportedColumns = columns.count
                LazyVerticalGrid(
                    columns = GridCells.Fixed(columns.count),
                    state = rememberLazyGridState(),
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("grid")
                        .pinchToResizeGrid(pinch, columns),
                ) {
                    items((1..24).toList(), key = { it }) { id ->
                        Box(Modifier.aspectRatio(1f)) {
                            Text("$id")
                        }
                    }
                }
            }
        }

        // Repeated extreme pinch out should clamp at min (2).
        repeat(3) {
            compose.onNodeWithTag("grid").performTouchInput {
                pinch(
                    start0 = Offset(width * 0.45f, height * 0.4f),
                    end0 = Offset(width * 0.05f, height * 0.4f),
                    start1 = Offset(width * 0.55f, height * 0.4f),
                    end1 = Offset(width * 0.95f, height * 0.4f),
                    durationMillis = 250,
                )
            }
            compose.waitForIdle()
        }
        assertEquals(2, reportedColumns)

        // Repeated extreme pinch in should clamp at max (6).
        repeat(5) {
            compose.onNodeWithTag("grid").performTouchInput {
                pinch(
                    start0 = Offset(width * 0.05f, height * 0.4f),
                    end0 = Offset(width * 0.48f, height * 0.4f),
                    start1 = Offset(width * 0.95f, height * 0.4f),
                    end1 = Offset(width * 0.52f, height * 0.4f),
                    durationMillis = 250,
                )
            }
            compose.waitForIdle()
        }
        assertEquals(6, reportedColumns)
    }

    @Test
    fun `shared grid column preference carries across pages and clamps without overwriting`() {
        var saved by mutableStateOf<Int?>(null)
        var pageOneColumns by mutableIntStateOf(0)
        var pageTwoColumns by mutableIntStateOf(0)
        var showPageTwo by mutableStateOf(false)
        compose.setContent {
            val pref = GridColumnPreference(saved) { saved = it }
            CompositionLocalProvider(LocalGridColumns provides pref) {
                if (!showPageTwo) {
                    val columns = rememberGridColumns(390.dp)
                    pageOneColumns = columns.count
                    if (columns.count != 6) {
                        Box(
                            Modifier
                                .fillMaxSize()
                                .testTag("grid")
                                .pinchToResizeGrid(rememberPinchGridState(), columns),
                        )
                    }
                } else {
                    val columns = rememberGridColumns(390.dp, defaultMin = 2, minTileSize = 72.dp, maxCap = 6)
                    pageTwoColumns = columns.count
                }
            }
        }

        assertEquals(3, pageOneColumns)
        saved = 6
        compose.waitForIdle()
        assertEquals(6, pageOneColumns)

        showPageTwo = true
        compose.waitForIdle()
        // Narrower Clean Up bounds clamp display to 5 while preserving saved 6 for other pages.
        assertEquals(5, pageTwoColumns)
        assertEquals(6, saved)
    }
}
