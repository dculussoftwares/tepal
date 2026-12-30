package com.dculus.tepal.feature.editor.edit

import androidx.exifinterface.media.ExifInterface
import androidx.exifinterface.media.ExifInterface as E
import java.io.File
import java.io.InputStream

/**
 * Carries the facts about a photo over to its edited copy. Left out on purpose: the orientation and size (the pixels
 * are already turned), the embedded thumbnail (it would show the old picture), XMP (it can describe a gain map or
 * video that the copy does not have) and maker notes (they hold positions inside the old file).
 */
private val COPIED_TAGS = listOf(
    E.TAG_DATETIME, E.TAG_DATETIME_ORIGINAL, E.TAG_DATETIME_DIGITIZED,
    E.TAG_OFFSET_TIME, E.TAG_OFFSET_TIME_ORIGINAL, E.TAG_OFFSET_TIME_DIGITIZED,
    E.TAG_SUBSEC_TIME, E.TAG_SUBSEC_TIME_ORIGINAL, E.TAG_SUBSEC_TIME_DIGITIZED,
    E.TAG_MAKE, E.TAG_MODEL, E.TAG_SOFTWARE, E.TAG_ARTIST, E.TAG_COPYRIGHT, E.TAG_IMAGE_DESCRIPTION,
    E.TAG_USER_COMMENT, E.TAG_CAMERA_OWNER_NAME, E.TAG_BODY_SERIAL_NUMBER,
    E.TAG_LENS_MAKE, E.TAG_LENS_MODEL, E.TAG_LENS_SERIAL_NUMBER, E.TAG_LENS_SPECIFICATION,
    E.TAG_F_NUMBER, E.TAG_APERTURE_VALUE, E.TAG_MAX_APERTURE_VALUE, E.TAG_EXPOSURE_TIME,
    E.TAG_SHUTTER_SPEED_VALUE, E.TAG_EXPOSURE_BIAS_VALUE, E.TAG_EXPOSURE_MODE, E.TAG_EXPOSURE_PROGRAM,
    E.TAG_EXPOSURE_INDEX, E.TAG_PHOTOGRAPHIC_SENSITIVITY, E.TAG_SENSITIVITY_TYPE, E.TAG_ISO_SPEED,
    E.TAG_FOCAL_LENGTH, E.TAG_FOCAL_LENGTH_IN_35MM_FILM, E.TAG_DIGITAL_ZOOM_RATIO, E.TAG_FLASH,
    E.TAG_WHITE_BALANCE, E.TAG_METERING_MODE, E.TAG_LIGHT_SOURCE, E.TAG_SCENE_CAPTURE_TYPE,
    E.TAG_BRIGHTNESS_VALUE, E.TAG_SUBJECT_DISTANCE, E.TAG_SUBJECT_DISTANCE_RANGE, E.TAG_SENSING_METHOD,
    E.TAG_CONTRAST, E.TAG_SATURATION, E.TAG_SHARPNESS, E.TAG_GAIN_CONTROL, E.TAG_CUSTOM_RENDERED,
    E.TAG_EXIF_VERSION,
    E.TAG_GPS_VERSION_ID, E.TAG_GPS_LATITUDE, E.TAG_GPS_LATITUDE_REF, E.TAG_GPS_LONGITUDE, E.TAG_GPS_LONGITUDE_REF,
    E.TAG_GPS_ALTITUDE, E.TAG_GPS_ALTITUDE_REF, E.TAG_GPS_TIMESTAMP, E.TAG_GPS_DATESTAMP,
    E.TAG_GPS_PROCESSING_METHOD, E.TAG_GPS_SPEED, E.TAG_GPS_SPEED_REF, E.TAG_GPS_TRACK, E.TAG_GPS_TRACK_REF,
    E.TAG_GPS_IMG_DIRECTION, E.TAG_GPS_IMG_DIRECTION_REF, E.TAG_GPS_DEST_BEARING, E.TAG_GPS_DEST_BEARING_REF,
    E.TAG_GPS_H_POSITIONING_ERROR, E.TAG_GPS_MAP_DATUM,
)

/** Writes into [copy], a freshly encoded [width] x [height] file that has no EXIF of its own. */
fun copyExif(original: InputStream, copy: File, width: Int, height: Int, isSrgb: Boolean) {
    val from = ExifInterface(original)
    val to = ExifInterface(copy)
    COPIED_TAGS.forEach { tag -> from.getAttribute(tag)?.let { to.setAttribute(tag, it) } }
    to.setAttribute(E.TAG_ORIENTATION, E.ORIENTATION_NORMAL.toString())
    to.setAttribute(E.TAG_IMAGE_WIDTH, width.toString())
    to.setAttribute(E.TAG_IMAGE_LENGTH, height.toString())
    to.setAttribute(E.TAG_PIXEL_X_DIMENSION, width.toString())
    to.setAttribute(E.TAG_PIXEL_Y_DIMENSION, height.toString())
    // 1 is sRGB; anything wider is "uncalibrated" and described by the colour profile in the file.
    to.setAttribute(E.TAG_COLOR_SPACE, if (isSrgb) "1" else "65535")
    to.saveAttributes()
}
