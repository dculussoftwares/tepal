package com.dculus.tepal.feature.viewer

import android.provider.MediaStore
import android.text.format.Formatter
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.dculus.tepal.R
import com.dculus.tepal.core.media.MediaItem
import com.dculus.tepal.core.ui.PillButton
import com.dculus.tepal.core.ui.PillButtonColors
import com.dculus.tepal.core.ui.TepalColors
import com.dculus.tepal.core.ui.TepalSheet
import com.dculus.tepal.core.ui.TepalViewerSizes
import java.util.Locale

@Composable
fun DetailsSheet(model: ViewerViewModel, item: MediaItem, saving: Boolean) {
    val details by produceState<MediaDetails?>(null, item.uri, item.modifiedAtSeconds) { value = model.details(item) }
    val at = details?.coordinates
    val place by produceState<String?>(null, at) { value = at?.let { model.placeName(it) } }
    TepalSheet(model::dismissSheet, scrim = Color.Transparent, overMedia = true) {
        DetailsContent(
            item = item,
            details = details,
            onRemoveLocation = model::removeLocation
                .takeIf { details?.coordinates != null && model.canRemoveLocation(item) },
            saving = saving,
            placeName = place,
        )
    }
}

/** Rows with nothing to say are left out. [details] is null while the file is being read. */
@Composable
fun ColumnScope.DetailsContent(
    item: MediaItem,
    details: MediaDetails?,
    onRemoveLocation: (() -> Unit)?,
    saving: Boolean,
    placeName: String? = null,
) {
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]

    SheetRow(
        icon = R.drawable.ic_viewer_date,
        title = dayTitle(item.takenAtMillis, locale, nowMillis = 0),
        subtitle = timeOfDay(context, item.takenAtMillis),
    )
    details?.coordinates?.let {
        SheetRow(
            icon = R.drawable.ic_viewer_location,
            title = placeName ?: stringResource(R.string.viewer_details_location),
            subtitle = coordinatesText(it, locale),
        )
    }
    if (details != null && (!details.camera.isEmpty || details.histogram != null)) {
        CameraCard(details.camera, details.histogram, locale)
    }
    SheetRow(R.drawable.ic_viewer_folder, item.name, folderText(item))
    HorizontalDivider()

    val size = listOfNotNull(
        item.sizeBytes.takeIf { it > 0 }?.let { Formatter.formatShortFileSize(context, it) },
        megapixels(item.width, item.height, locale)
            ?.takeUnless { item.isVideo }
            ?.let { stringResource(R.string.viewer_megapixels, it) },
        item.durationMillis.takeIf { item.isVideo && it > 0 }?.let { formatDuration(it, locale) },
    ).joinToString()
    val type = listOfNotNull(
        if (item.width > 0 && item.height > 0) {
            stringResource(R.string.viewer_dimensions, item.width, item.height)
        } else {
            null
        },
        typeName(item.mimeType),
    ).joinToString()
    val title = size.ifEmpty { type }
    if (title.isNotEmpty()) {
        SheetRow(R.drawable.ic_viewer_image, title, type.takeIf { size.isNotEmpty() && it.isNotEmpty() })
    }

    if (onRemoveLocation != null) {
        PillButton(
            text = stringResource(R.string.viewer_remove_location),
            onClick = onRemoveLocation,
            enabled = !saving,
            colors = PillButtonColors.of(MaterialTheme.colorScheme.onBackground, container = MaterialTheme.colorScheme.background),
            modifier = Modifier.fillMaxWidth().padding(top = TepalViewerSizes.StripGap),
        )
        Text(
            text = stringResource(if (saving) R.string.viewer_saving else R.string.viewer_remove_location_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun coordinatesText(at: Coordinates, locale: Locale) = stringResource(
    R.string.viewer_coordinates,
    formatCoordinate(at.latitude, locale),
    stringResource(if (at.latitude < 0) R.string.viewer_south else R.string.viewer_north),
    formatCoordinate(at.longitude, locale),
    stringResource(if (at.longitude < 0) R.string.viewer_west else R.string.viewer_east),
)

@Composable
private fun folderText(item: MediaItem): String {
    val volume = stringResource(
        if (item.album.volume == MediaStore.VOLUME_EXTERNAL_PRIMARY) {
            R.string.viewer_internal_storage
        } else {
            R.string.viewer_sd_card
        },
    )
    val path = item.album.relativePath.trim('/')
    return if (path.isEmpty()) volume else "$volume/$path"
}

@Composable
private fun CameraCard(camera: CameraDetails, histogram: List<Float>?, locale: Locale) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = TepalViewerSizes.StripRing)
            .background(MaterialTheme.colorScheme.background, RoundedCornerShape(TepalViewerSizes.CardRadius))
            .padding(TepalViewerSizes.CardPadding)
            .semantics(mergeDescendants = true) {},
        verticalArrangement = Arrangement.spacedBy(TepalViewerSizes.PillIconGap),
    ) {
        if (!camera.isEmpty) {
            Row(horizontalArrangement = Arrangement.spacedBy(TepalViewerSizes.RowGap)) {
                Text(
                    camera.name ?: stringResource(R.string.viewer_camera),
                    style = MaterialTheme.typography.titleSmall.copy(fontSize = TepalViewerSizes.TitleText),
                    modifier = Modifier.weight(1f),
                )
                camera.flashFired?.let {
                    Text(
                        stringResource(if (it) R.string.viewer_flash_fired else R.string.viewer_no_flash),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            camera.lens?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (histogram != null) Histogram(histogram)
        val values = cameraValues(camera, locale)
        if (values.isNotEmpty()) {
            FlowRow(
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                values.forEach {
                    Text(
                        it,
                        style = MaterialTheme.typography.labelMedium.copy(fontSize = TepalViewerSizes.SubtitleText),
                        modifier = Modifier.padding(end = TepalViewerSizes.PillIconGap),
                    )
                }
            }
        }
    }
}

@Composable
private fun cameraValues(camera: CameraDetails, locale: Locale): List<String> = listOfNotNull(
    camera.focalMillimetres?.let { stringResource(R.string.viewer_focal_length, formatFocal(it, locale)) },
    camera.aperture?.let { stringResource(R.string.viewer_aperture, formatAperture(it, locale)) },
    camera.exposureSeconds?.let {
        val (fraction, number) = formatExposure(it, locale)
        stringResource(if (fraction) R.string.viewer_exposure_fraction else R.string.viewer_exposure_seconds, number)
    },
    camera.iso?.let { stringResource(R.string.viewer_iso, it.toString()) },
    camera.exposureBias?.let { stringResource(R.string.viewer_ev, formatExposureBias(it, locale)) },
)

@Composable
private fun Histogram(bars: List<Float>) {
    val label = stringResource(R.string.viewer_histogram)
    Canvas(
        Modifier
            .fillMaxWidth()
            .height(TepalViewerSizes.HistogramHeight)
            .semantics { contentDescription = label },
    ) {
        val path = Path().apply {
            moveTo(0f, size.height)
            bars.forEachIndexed { i, bar -> lineTo(size.width * i / (bars.size - 1), size.height * (1 - bar)) }
            lineTo(size.width, size.height)
            close()
        }
        drawPath(path, TepalColors.HeroGreen)
    }
}
