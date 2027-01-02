package com.dculus.tepal.feature.memories.widget

import android.app.PendingIntent
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Shader
import android.view.View
import android.widget.RemoteViews
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.createBitmap
import com.dculus.tepal.R
import com.dculus.tepal.core.data.ThemeChoice
import com.dculus.tepal.core.ui.TepalColors

/** A widget with its photo and two lines under it. */
internal fun Context.photoViews(
    picture: Bitmap,
    title: String?,
    subtitle: String?,
    description: String,
    onClick: PendingIntent,
) = RemoteViews(packageName, R.layout.widget_photo).apply {
    setImageViewBitmap(R.id.widget_picture, picture)
    setViewVisibility(R.id.widget_picture, View.VISIBLE)
    setViewVisibility(R.id.widget_caption, if (title == null) View.GONE else View.VISIBLE)
    setViewVisibility(R.id.widget_message, View.GONE)
    setTextViewText(R.id.widget_title, title)
    setTextViewText(R.id.widget_subtitle, subtitle)
    setViewVisibility(R.id.widget_subtitle, if (subtitle == null) View.GONE else View.VISIBLE)
    setContentDescription(R.id.widget_root, description)
    setOnClickPendingIntent(R.id.widget_root, onClick)
}

/** A widget with only words, in the colours of the theme the person chose. */
internal fun Context.messageViews(words: String, theme: ThemeChoice, onClick: PendingIntent) =
    RemoteViews(packageName, R.layout.widget_photo).apply {
        setViewVisibility(R.id.widget_picture, View.GONE)
        setViewVisibility(R.id.widget_caption, View.GONE)
        setViewVisibility(R.id.widget_message, View.VISIBLE)
        setTextViewText(R.id.widget_message, words)
        // For "Phone's setting" the layout's own colours follow the phone.
        val (card, ink) = when (theme) {
            ThemeChoice.System -> null to null
            ThemeChoice.Day -> R.drawable.widget_card_day to TepalColors.Ink
            ThemeChoice.Night -> R.drawable.widget_card_night to TepalColors.NightInk
            ThemeChoice.Tepal -> R.drawable.widget_card_tepal to TepalColors.OnDark
        }
        if (card != null && ink != null) {
            setInt(R.id.widget_message, "setBackgroundResource", card)
            setTextColor(R.id.widget_message, ink.toArgb())
        }
        setContentDescription(R.id.widget_root, words)
        setOnClickPendingIntent(R.id.widget_root, onClick)
    }

/** [source] cut to fill [width] by [height] from its middle, with round corners. */
internal fun roundedPicture(source: Bitmap, width: Int, height: Int, radius: Float): Bitmap {
    val result = createBitmap(width, height)
    val scale = maxOf(width.toFloat() / source.width, height.toFloat() / source.height)
    val shader = BitmapShader(source, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
    shader.setLocalMatrix(
        Matrix().apply {
            setScale(scale, scale)
            postTranslate((width - source.width * scale) / 2, (height - source.height * scale) / 2)
        },
    )
    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply { this.shader = shader }
    Canvas(result).drawRoundRect(0f, 0f, width.toFloat(), height.toFloat(), radius, radius, paint)
    return result
}
