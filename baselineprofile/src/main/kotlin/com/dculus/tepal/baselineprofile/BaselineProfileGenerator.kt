package com.dculus.tepal.baselineprofile

import androidx.benchmark.macro.MacrobenchmarkScope
import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Direction
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

private const val APP = "com.dculus.tepal"
private const val WAIT = 10_000L

/**
 * Run `./gradlew :app:generateReleaseBaselineProfile` with one device connected (Android 13 or later, in English) that
 * has a few hundred photos.
 */
@RunWith(AndroidJUnit4::class)
class BaselineProfileGenerator {
    @get:Rule
    val rule = BaselineProfileRule()

    @Test
    fun startScrollAndOpen() = rule.collect(packageName = APP, includeInStartupProfile = true) {
        listOf("READ_MEDIA_IMAGES", "READ_MEDIA_VIDEO", "ACCESS_MEDIA_LOCATION").forEach {
            device.executeShellCommand("pm grant $APP android.permission.$it")
        }
        pressHome()
        startActivityAndWait()
        // Asked once per installation. Nothing may be sent while a profile is recorded.
        device.wait(Until.findObject(By.text("Not now")), 1_000)?.click()
        photo()
        scroll()
        photo().click()
        device.wait(Until.hasObject(By.desc("Back")), WAIT)
        device.pressBack()

        find(By.text("Months")).click()
        device.waitForIdle()
        find(By.text("Days")).click()
        photo()

        find(By.text("Albums")).click()
        find(By.text("Camera")).click()
        photo()
        scroll()
    }

    private fun MacrobenchmarkScope.find(what: androidx.test.uiautomator.BySelector): UiObject2 =
        checkNotNull(device.wait(Until.findObject(what), WAIT)) { "Not on screen: $what" }

    private fun MacrobenchmarkScope.photo() = find(By.descStartsWith("Photo,"))

    private fun MacrobenchmarkScope.scroll() {
        repeat(3) {
            val grid = find(By.scrollable(true))
            // Clear of the edges, where a swipe would be a system gesture.
            grid.setGestureMargin(device.displayWidth / 5)
            grid.fling(if (it < 2) Direction.DOWN else Direction.UP)
            device.waitForIdle()
        }
    }
}
