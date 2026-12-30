package com.dculus.tepal

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Test
import org.w3c.dom.Element

/** Reads the merged manifests, so a permission added by any library is caught too. */
class ManifestGuardTest {
    private val banned = listOf("INTERNET", "MANAGE_EXTERNAL_STORAGE", "AD_ID")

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
    fun `no banned permission is requested`() {
        val found = manifests.flatMap { it.permissions() }
            .filter { permission -> banned.any { permission.endsWith(".$it") } }

        assertEquals(emptyList<String>(), found)
    }

    private fun Element.permissions(): List<String> =
        listOf("uses-permission", "uses-permission-sdk-23").flatMap { tag ->
            val nodes = getElementsByTagName(tag)
            (0 until nodes.length).map { (nodes.item(it) as Element).getAttribute("android:name") }
        }
}
