package com.dculus.tepal.feature.viewer

import android.graphics.drawable.Drawable
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.painter.Painter
import kotlin.math.roundToInt

/** Lets Compose draw one of Android's own animated drawables. Android decodes the frames off the main thread. */
class AnimatedDrawablePainter(private val drawable: Drawable) : Painter(), Drawable.Callback {
    private var frame by mutableIntStateOf(0)
    private val handler = Handler(Looper.getMainLooper())

    override val intrinsicSize = Size(
        drawable.intrinsicWidth.coerceAtLeast(1).toFloat(),
        drawable.intrinsicHeight.coerceAtLeast(1).toFloat(),
    )

    override fun DrawScope.onDraw() {
        // Read so that a new frame draws again.
        frame
        drawable.setBounds(0, 0, size.width.roundToInt(), size.height.roundToInt())
        drawIntoCanvas { drawable.draw(it.nativeCanvas) }
    }

    override fun invalidateDrawable(who: Drawable) {
        frame++
    }

    override fun scheduleDrawable(who: Drawable, what: Runnable, `when`: Long) {
        handler.postAtTime(what, who, `when`)
    }

    override fun unscheduleDrawable(who: Drawable, what: Runnable) {
        handler.removeCallbacks(what, who)
    }
}
