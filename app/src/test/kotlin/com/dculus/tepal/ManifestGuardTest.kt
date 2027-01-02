package com.dculus.tepal

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Test
import org.w3c.dom.Element

/** Reads the merged manifests, so a permission added by any library is caught too. */
class ManifestGuardTest {
    /** Every permission the app may ship with. A new one, from us or a library, has to be added here on purpose. */
    private val allowed = setOf(
        "android.permission.READ_MEDIA_IMAGES",
        "android.permission.READ_MEDIA_VIDEO",
        "android.permission.READ_MEDIA_VISUAL_USER_SELECTED",
        "android.permission.READ_EXTERNAL_STORAGE",
        "android.permission.ACCESS_MEDIA_LOCATION",
        "android.permission.MANAGE_MEDIA",
        // Firebase, after consent only.
        "android.permission.INTERNET",
        "android.permission.ACCESS_NETWORK_STATE",
        "android.permission.WAKE_LOCK",
        // Face groups: WorkManager carries on after a restart, and Play unpacks the downloaded face model.
        "android.permission.RECEIVE_BOOT_COMPLETED",
        "android.permission.FOREGROUND_SERVICE",
        "android.permission.FOREGROUND_SERVICE_DATA_SYNC",
        // AndroidX's own, held by this app alone.
        "com.dculus.tepal.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION",
    )

    /** Firebase's switches: all off, so only core/stats can turn anything on. */
    private val off = listOf(
        "firebase_data_collection_default_enabled",
        "firebase_analytics_collection_enabled",
        "firebase_crashlytics_collection_enabled",
        "google_analytics_default_allow_analytics_storage",
        "google_analytics_default_allow_ad_storage",
        "google_analytics_default_allow_ad_user_data",
        "google_analytics_default_allow_ad_personalization_signals",
        "google_analytics_adid_collection_enabled",
        "google_analytics_ssaid_collection_enabled",
        "google_analytics_automatic_screen_reporting_enabled",
    )

    private val manifests: List<Element> =
        checkNotNull(System.getProperty("tepal.mergedManifests")) { "Run this test through Gradle" }
            .split(File.pathSeparator)
            .map { path ->
                DocumentBuilderFactory.newInstance().newDocumentBuilder()
                    .parse(File(path))
                    .documentElement
            }

    @Test
    fun `checks the merged manifest of both debug and release`() {
        // Only a merged manifest carries the package name; the source one does not.
        assertEquals(List(2) { "com.dculus.tepal" }, manifests.map { it.getAttribute("package") })
    }

    @Test
    fun `exactly the allowed permissions are requested`() {
        manifests.forEach { assertEquals(allowed, it.permissions().toSet()) }
    }

    @Test
    fun `the widgets add receivers only Android can reach, and one page for the home screen app`() {
        manifests.forEach { manifest ->
            fun exported(tag: String) = manifest.getElementsByTagName(tag).let { nodes ->
                (0 until nodes.length).map { nodes.item(it) as Element }
                    .filter { "feature.memories" in it.getAttribute("android:name") }
                    .associate { it.getAttribute("android:name").substringAfterLast('.') to it.getAttribute("android:exported") }
            }

            assertEquals(mapOf("OnThisDayWidget" to "false", "AlbumWidget" to "false"), exported("receiver"))
            assertEquals(mapOf("WidgetSetupActivity" to "true"), exported("activity"))
        }
    }

    @Test
    fun `Firebase cannot start by itself`() {
        manifests.forEach { manifest ->
            val providers = manifest.named("provider")
            assertEquals(emptyList<String>(), providers.filter { "firebase" in it.lowercase() })
        }
    }

    @Test
    fun `WorkManager cannot start by itself`() {
        manifests.forEach { manifest ->
            assertEquals(emptyList<String>(), manifest.named("meta-data").filter { "WorkManagerInitializer" in it })
        }
    }

    @Test
    fun `everything Firebase could collect is off until asked for`() {
        manifests.forEach { manifest ->
            val data = manifest.getElementsByTagName("meta-data")
            val values = (0 until data.length).map { data.item(it) as Element }
                .associate { it.getAttribute("android:name") to it.getAttribute("android:value") }

            assertEquals(off.associateWith { "false" }, off.associateWith { values[it] })
        }
    }

    private fun Element.permissions(): List<String> =
        named("uses-permission") + named("uses-permission-sdk-23")

    private fun Element.named(tag: String): List<String> {
        val nodes = getElementsByTagName(tag)
        return (0 until nodes.length).map { (nodes.item(it) as Element).getAttribute("android:name") }
    }
}
