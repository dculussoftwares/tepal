package com.dculus.tepal.core.faces

import android.content.Context
import android.graphics.Bitmap
import java.io.Closeable
import java.io.FileInputStream
import java.nio.channels.FileChannel

/** Where a face is, as parts of the picture from 0 to 1. */
data class FaceBox(val left: Float, val top: Float, val right: Float, val bottom: Float)

/**
 * Only finds faces: not who they are, and nothing is kept. It has nothing to do with face groups, and works without
 * them. Holds memory until closed. One thread at a time.
 */
interface FaceFinder : Closeable {
    /** [picture] is upright and not a hardware bitmap. */
    fun find(picture: Bitmap): List<FaceBox>
}

/** Built into the app itself, so that it needs no download. The face groups' pack has a copy of its own. */
private const val BUILT_IN_FINDER = "share/face_finder.tflite"

/** Lower than for face groups: one blur too many is better than a face shown. */
private const val MAYBE_A_FACE = 0.5f

private const val THREADS = 4

/** Throws when the model cannot be opened or run on this phone. */
fun openFaceFinder(context: Context): FaceFinder {
    val model = context.assets.openFd(BUILT_IN_FINDER).use { part ->
        // The stream only borrows the file, which [part] closes.
        FileInputStream(part.fileDescriptor).channel
            .map(FileChannel.MapMode.READ_ONLY, part.startOffset, part.declaredLength)
    }
    val finder = Finder(model, THREADS)
    return object : FaceFinder {
        override fun find(picture: Bitmap): List<FaceBox> = finder.findAll(Levels(picture), MAYBE_A_FACE).map {
            FaceBox(
                left = (it.x / picture.width).coerceIn(0f, 1f),
                top = (it.y / picture.height).coerceIn(0f, 1f),
                right = ((it.x + it.width) / picture.width).coerceIn(0f, 1f),
                bottom = ((it.y + it.height) / picture.height).coerceIn(0f, 1f),
            )
        }

        override fun close() = finder.close()
    }
}
