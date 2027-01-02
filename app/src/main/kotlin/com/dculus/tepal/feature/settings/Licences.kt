package com.dculus.tepal.feature.settings

import android.content.Context
import androidx.annotation.RawRes
import com.dculus.tepal.R
import com.mikepenz.aboutlibraries.Libs

/**
 * One thing Tepal includes. [licenceText] is null when no text for its licence is bundled.
 */
internal data class Licence(
    val id: String,
    val name: String,
    val detail: String,
    @param:RawRes val licenceText: Int?,
)

/** What docs/REUSE.md lists as borrowed, then every library in the build. Reads files; call off the main thread. */
internal fun Context.readLicences(): List<Licence> {
    val borrowed = listOf(
        Licence(
            "font",
            getString(R.string.licences_font),
            getString(R.string.licences_font_note),
            R.raw.licence_ofl_jakarta,
        ),
        Licence(
            "lumen",
            getString(R.string.licences_workflows),
            getString(R.string.licences_workflows_note),
            R.raw.licence_mit_lumen,
        ),
        Licence(
            "geonames",
            getString(R.string.licences_geonames),
            getString(R.string.licences_geonames_note),
            R.raw.licence_cc_by_geonames,
        ),
        Licence(
            "auraface",
            getString(R.string.licences_auraface),
            getString(R.string.licences_auraface_note),
            R.raw.licence_apache_2_0,
        ),
        Licence(
            "yunet",
            getString(R.string.licences_yunet),
            getString(R.string.licences_yunet_note),
            R.raw.licence_mit_yunet,
        ),
        Licence(
            "paddleocr",
            getString(R.string.licences_paddleocr),
            getString(R.string.licences_paddleocr_note),
            R.raw.licence_apache_2_0,
        ),
        Licence(
            "pe-core",
            getString(R.string.licences_pe_core),
            getString(R.string.licences_pe_core_note),
            R.raw.licence_apache_2_0,
        ),
        Licence(
            "clip",
            getString(R.string.licences_clip),
            getString(R.string.licences_clip_note),
            R.raw.licence_mit_clip,
        ),
        Licence(
            "coco",
            getString(R.string.licences_coco),
            getString(R.string.licences_coco_note),
            R.raw.licence_cc_by_coco,
        ),
        Licence(
            "realesrgan",
            getString(R.string.licences_realesrgan),
            getString(R.string.licences_realesrgan_note),
            R.raw.licence_bsd_3_real_esrgan,
        ),
    )
    val json = resources.openRawResource(R.raw.aboutlibraries).bufferedReader().use { it.readText() }
    return borrowed + librariesIn(json)
}

internal fun librariesIn(json: String): List<Licence> =
    Libs.Builder().withJson(json).build().libraries
        .map { library ->
            val licences = library.licenses
            Licence(
                id = library.uniqueId,
                name = library.name,
                detail = listOfNotNull(
                    library.artifactVersion,
                    licences.joinToString { it.name }.ifEmpty { null },
                ).joinToString(" · "),
                licenceText = licences.firstNotNullOfOrNull { licenceTexts[it.spdxId] },
            )
        }
        // Several artifacts share a name, such as "Activity".
        .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER, Licence::name).thenBy(Licence::id))

private val licenceTexts = mapOf(
    "Apache-2.0" to R.raw.licence_apache_2_0,
    "BSD-3-Clause" to R.raw.licence_bsd_3_protobuf,
    // Only the Checker Framework annotations; the text names their authors.
    "MIT" to R.raw.licence_mit_checker,
    "ASDKL" to R.raw.licence_android_sdk,
    "PCSDKToS" to R.raw.licence_play_core,
)
