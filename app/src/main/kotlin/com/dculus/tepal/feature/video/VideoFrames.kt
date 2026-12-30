package com.dculus.tepal.feature.video

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn

/**
 * Small pictures along a video, for the trim strip, shown as they arrive. The frame at each place is decoded, not the
 * nearest key frame: some videos have so few that the strip would be one picture repeated.
 */
fun interface VideoFrames {
    fun strip(uri: Uri, durationMillis: Long, count: Int): Flow<List<Bitmap>>
}

private const val STRIP_PX = 200

internal class AndroidVideoFrames(private val context: Context, private val io: CoroutineDispatcher) : VideoFrames {
    override fun strip(uri: Uri, durationMillis: Long, count: Int): Flow<List<Bitmap>> = flow {
        val frames = mutableListOf<Bitmap>()
        try {
            MediaMetadataRetriever().use { retriever ->
                retriever.setDataSource(context, uri)
                repeat(count) { index ->
                    currentCoroutineContext().ensureActive()
                    val micros = durationMillis * 1_000 * index / count
                    retriever.getScaledFrameAtTime(micros, MediaMetadataRetriever.OPTION_CLOSEST, STRIP_PX, STRIP_PX)
                        ?.let { frames += it }
                    emit(frames.toList())
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // The strip is only a help; trimming works without it.
        }
    }.flowOn(io)
}
