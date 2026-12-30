package com.dculus.tepal.feature.editor.edit

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapRegionDecoder
import android.graphics.Canvas
import android.graphics.ColorMatrixColorFilter
import android.graphics.ColorSpace
import android.graphics.Gainmap
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.RectF
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.core.graphics.createBitmap
import java.io.File
import java.io.IOException
import kotlin.coroutines.CoroutineContext
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlinx.coroutines.ensureActive

private const val STRIP_BYTES = 16 * 1024 * 1024
private const val GAINMAP_PIXELS = 16_000_000L

/** The size a save will have, and whether it had to be made smaller to fit in memory. */
data class OutputSize(val width: Int, val height: Int, val reduced: Boolean)

fun outputSize(image: SourceImage, params: EditParams, maxPixels: Long): OutputSize {
    val area = cropArea(image, params)
    // Decoding whole needs the source in memory beside the result.
    val allowed = if (image.byStrips) maxPixels else maxPixels / 2
    val pixels = area.width().toLong() * area.height()
    if (pixels <= allowed) return OutputSize(area.width(), area.height(), false)
    val scale = sqrt(allowed.toDouble() / pixels)
    return OutputSize(max(1, (area.width() * scale).toInt()), max(1, (area.height() * scale).toInt()), true)
}

/** The crop in pixels of the picture after it is turned. */
private fun cropArea(image: SourceImage, params: EditParams): Rect {
    val (width, height) = image.orientation.rotated(params.turns).size(image.width, image.height)
    return params.crop.toPixels(width, height)
}

/**
 * Draws the edited picture from [file] at [size]. Strips keep the memory needed to little more than the result
 * itself. Stops between strips when [context] is cancelled.
 */
fun render(
    file: File,
    image: SourceImage,
    params: EditParams,
    size: OutputSize,
    context: CoroutineContext,
    painter: TextPainter,
    onProgress: (Float) -> Unit = {},
): Bitmap {
    val source = ByteSource { file.inputStream() }
    val total = image.orientation.rotated(params.turns)
    val turned = cropArea(image, params)
    val area = total.sourceRect(turned, image.width, image.height)

    // Source pixels to result pixels: turn, move the crop to the corner, then shrink if needed.
    val matrix = total.matrix(image.width, image.height).apply {
        postTranslate(-turned.left.toFloat(), -turned.top.toFloat())
        postScale(size.width.toFloat() / turned.width(), size.height.toFloat() / turned.height())
    }
    var sample = 1
    while (turned.width() / (sample * 2) >= size.width && turned.height() / (sample * 2) >= size.height) sample *= 2

    val paint = Paint().apply {
        // Replace, never blend: overlapping strips must not add up transparency.
        xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC)
        isFilterBitmap = size.reduced
        params.colorMatrix()?.let { colorFilter = ColorMatrixColorFilter(it) }
    }

    val result = if (image.byStrips) {
        renderStrips(file, area, matrix, size, sample, paint, context, onProgress).also {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE && keepsGainmap(image, params)) {
                copyGainmap(file, image, area, total, it)
            }
        }
    } else {
        val whole = SourceImage.decodeWhole(source, image, sample)
        try {
            val result = blank(size, whole.hasAlpha(), SourceImage.outputColorSpace(whole.colorSpace))
            val canvas = Canvas(result)
            canvas.concat(matrix)
            whole.density = Bitmap.DENSITY_NONE
            canvas.drawBitmap(whole, null, Rect(0, 0, image.width, image.height), paint)
            result
        } finally {
            whole.recycle()
        }
    }
    drawTexts(result, image, params, turned, painter)
    return result
}

/** Onto the finished picture, so words are never cut where strips meet. Colour changes leave them alone. */
private fun drawTexts(into: Bitmap, image: SourceImage, params: EditParams, turned: Rect, painter: TextPainter) {
    if (params.texts.isEmpty()) return
    val canvas = Canvas(into)
    canvas.scale(into.width.toFloat() / turned.width(), into.height.toFloat() / turned.height())
    canvas.translate(-turned.left.toFloat(), -turned.top.toFloat())
    canvas.concat(Orientation(turns = params.turns).matrix(image.shownWidth, image.shownHeight))
    painter.draw(canvas, params.texts, image.shownWidth, image.shownHeight)
}

private fun blank(size: OutputSize, hasAlpha: Boolean, colorSpace: ColorSpace): Bitmap =
    createBitmap(size.width, size.height, Bitmap.Config.ARGB_8888, hasAlpha, colorSpace)
        .apply { density = Bitmap.DENSITY_NONE }

private fun renderStrips(
    file: File,
    area: Rect,
    matrix: android.graphics.Matrix,
    size: OutputSize,
    sample: Int,
    paint: Paint,
    context: CoroutineContext,
    onProgress: (Float) -> Unit,
): Bitmap {
    @Suppress("DEPRECATION") // The replacement needs Android 12.
    val decoder = BitmapRegionDecoder.newInstance(file.path, false) ?: throw IOException("unreadable")
    try {
        val options = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val first = decoder.decodeRegion(Rect(area.left, area.top, area.left + 1, area.top + 1), options)
            ?: throw IOException("unreadable")
        val colorSpace = SourceImage.outputColorSpace(first.colorSpace)
        options.inPreferredColorSpace = colorSpace
        val result = blank(size, first.hasAlpha(), colorSpace)
        first.recycle()

        val canvas = Canvas(result)
        canvas.concat(matrix)
        val rows = (STRIP_BYTES / (area.width() * 4L)).toInt().coerceIn(64, 1024) / 64 * 64
        // When shrinking, filtering reads across a strip's edge, so strips overlap a little.
        val margin = if (size.reduced) 2 * sample else 0
        var top = area.top
        while (top < area.bottom) {
            context.ensureActive()
            val strip = Rect(area.left, max(area.top, top - margin), area.right, min(area.bottom, top + rows + margin))
            val pixels = decoder.decodeRegion(strip, options) ?: throw IOException("unreadable")
            pixels.density = Bitmap.DENSITY_NONE
            canvas.drawBitmap(pixels, null, RectF(strip), paint)
            pixels.recycle()
            top += rows
            onProgress(min(1f, (top - area.top).toFloat() / area.height()))
        }
        return result
    } finally {
        decoder.recycle()
    }
}

/**
 * An Ultra HDR gain map says how much brighter each place may be on an HDR screen. Cropping and turning it with the
 * picture stays correct. Changing colours or writing on it would not, so then it is left out and the copy is an
 * ordinary photo.
 */
private fun keepsGainmap(image: SourceImage, params: EditParams) =
    image.mimeType == "image/jpeg" && params.colorMatrix() == null && params.texts.isEmpty()

@RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
private fun copyGainmap(file: File, image: SourceImage, area: Rect, turn: Orientation, into: Bitmap) {
    var sample = 1
    while (image.width.toLong() / sample * (image.height / sample) > GAINMAP_PIXELS) sample *= 2
    val options = BitmapFactory.Options().apply { inSampleSize = sample }
    val base = BitmapFactory.decodeFile(file.path, options) ?: return
    val from = base.gainmap
    if (from == null) {
        base.recycle()
        return
    }
    val contents = from.gainmapContents
    val scaleX = contents.width.toFloat() / image.width
    val scaleY = contents.height.toFloat() / image.height
    val x = (area.left * scaleX).roundToInt().coerceIn(0, contents.width - 1)
    val y = (area.top * scaleY).roundToInt().coerceIn(0, contents.height - 1)
    val width = (area.width() * scaleX).roundToInt().coerceIn(1, contents.width - x)
    val height = (area.height() * scaleY).roundToInt().coerceIn(1, contents.height - y)
    val cut = Bitmap.createBitmap(contents, x, y, width, height, turn.matrix(width, height), false)
    into.gainmap = Gainmap(cut).apply {
        from.ratioMin.let { setRatioMin(it[0], it[1], it[2]) }
        from.ratioMax.let { setRatioMax(it[0], it[1], it[2]) }
        from.gamma.let { setGamma(it[0], it[1], it[2]) }
        from.epsilonSdr.let { setEpsilonSdr(it[0], it[1], it[2]) }
        from.epsilonHdr.let { setEpsilonHdr(it[0], it[1], it[2]) }
        displayRatioForFullHdr = from.displayRatioForFullHdr
        minDisplayRatioForHdrTransition = from.minDisplayRatioForHdrTransition
    }
    base.recycle()
}
