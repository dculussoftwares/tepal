package com.dculus.tepal.feature.privateshare

import android.os.StatFs
import android.system.ErrnoException
import android.system.OsConstants
import com.dculus.tepal.core.faces.FaceBox
import com.dculus.tepal.core.media.MediaItem
import java.io.File
import java.io.FileNotFoundException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/** The faces found in a photo as it was at [modifiedAt]. Null faces when it could not be looked at. */
data class FaceScan(val modifiedAt: Long, val faces: List<FaceBox>?)

/** Why a photo is not shared. */
enum class NotShared { Gone, NoMemory, NotClean, Faces, Unreadable }

data class Failure(val item: MediaItem, val why: NotShared)

sealed interface RunResult {
    data class Finished(val files: List<File>, val failed: List<Failure>, val smaller: Int) : RunResult

    /** Nothing is shared and nothing is left behind. */
    data object NoSpace : RunResult
}

/** Less free space than this when a copy fails means that was why. */
private const val LITTLE_SPACE = 30L * 1024 * 1024

/**
 * Makes a copy of each of [items] in [folder]. A photo that fails is left out and reported, never replaced by the
 * original. With blurring on, a photo the finder has not looked at is not shared.
 */
suspend fun makeCopies(
    pictures: SharePictures,
    items: List<MediaItem>,
    options: ShareOptions,
    scans: Map<Long, FaceScan>,
    marks: Map<Long, Marks>,
    folder: File,
    freeSpace: () -> Long = { StatFs(folder.path).availableBytes },
    onProgress: (done: Int) -> Unit,
): RunResult {
    val files = ArrayList<File>()
    val failed = ArrayList<Failure>()
    val names = HashSet<String>()
    var smaller = 0
    items.forEachIndexed { index, item ->
        currentCoroutineContext().ensureActive()
        onProgress(index)
        val faces = scans[item.id]?.takeIf { it.modifiedAt == item.modifiedAtSeconds }?.faces
        if (options.blurFaces && faces == null) {
            failed += Failure(item, NotShared.Faces)
            return@forEachIndexed
        }
        try {
            val copy = pictures.clean(
                item = item,
                options = options,
                ovals = { width, height ->
                    if (options.blurFaces) ovals(faces.orEmpty(), marks[item.id] ?: Marks(), width, height) else emptyList()
                },
                folder = folder,
                name = { extension ->
                    shareName(item.name.takeUnless { options.renameFiles }, files.size + 1, extension, names)
                },
            )
            files += copy.file
            names += copy.file.name.lowercase()
            if (copy.smaller) smaller++
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (isFull(e) || freeSpace() < LITTLE_SPACE) return RunResult.NoSpace
            failed += Failure(
                item,
                when (e) {
                    is FileNotFoundException -> NotShared.Gone
                    is NotCleanException -> NotShared.NotClean
                    else -> NotShared.Unreadable
                },
            )
        } catch (_: OutOfMemoryError) {
            failed += Failure(item, NotShared.NoMemory)
        }
    }
    return RunResult.Finished(files, failed, smaller)
}

private fun isFull(error: Throwable): Boolean =
    generateSequence(error) { it.cause }.any { it is ErrnoException && it.errno == OsConstants.ENOSPC }
