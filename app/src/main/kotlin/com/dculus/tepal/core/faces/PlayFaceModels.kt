package com.dculus.tepal.core.faces

import android.app.Activity
import android.content.Context
import android.content.res.AssetFileDescriptor
import com.dculus.tepal.core.faces.FacesState.GetFailed.Reason
import com.dculus.tepal.core.faces.FacesState.Getting.Wait
import com.google.android.gms.tasks.Task
import com.google.android.play.core.assetpacks.AssetPackException
import com.google.android.play.core.assetpacks.AssetPackManager
import com.google.android.play.core.assetpacks.AssetPackManagerFactory
import com.google.android.play.core.assetpacks.AssetPackState
import com.google.android.play.core.assetpacks.AssetPackStateUpdateListener
import com.google.android.play.core.assetpacks.model.AssetPackErrorCode
import com.google.android.play.core.assetpacks.model.AssetPackStatus
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import kotlin.coroutines.resume
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine

private const val PACK = "facemodel"
private const val FINDER = "faces/face_finder.tflite"
private const val PRINTER = "faces/face_print.tflite"

/**
 * Takes the models from the app itself when they were built into it, and otherwise from Google Play, which downloads
 * them on request. Play is told the name of the pack and nothing else. This is the only part of core/faces that has
 * anything to do with a network, and its library is not touched before face groups are turned on.
 */
internal class PlayFaceModels(
    private val context: Context,
    play: () -> AssetPackManager = { AssetPackManagerFactory.getInstance(context) },
) : FaceModels {
    private val packs by lazy(play)
    private val current = MutableStateFlow<ModelState>(ModelState.Missing)
    override val state: StateFlow<ModelState> = current.asStateFlow()

    private val listener = AssetPackStateUpdateListener { if (it.name() == PACK) show(it) }
    private var listening = false

    override fun get() {
        if (builtIn() || folder() != null) {
            current.value = ModelState.Ready
            return
        }
        current.value = ModelState.Getting(0, 0)
        try {
            listen(true)
            packs.fetch(listOf(PACK)).addOnCompleteListener { task ->
                if (task.isSuccessful) task.result.packStates()[PACK]?.let(::show) else fail(task.exception)
            }
        } catch (e: Exception) {
            fail(e)
        }
    }

    override fun confirm(activity: Activity) {
        try {
            packs.showConfirmationDialog(activity).addOnFailureListener {
                // No question was open. Asking again shows where things stand.
                get()
            }
        } catch (e: Exception) {
            fail(e)
        }
    }

    private fun show(pack: AssetPackState) {
        val wait = when (pack.status()) {
            AssetPackStatus.COMPLETED -> {
                listen(false)
                current.value = if (folder() != null) ModelState.Ready else ModelState.Failed(Reason.Other)
                return
            }
            AssetPackStatus.FAILED -> return fail(reasonFor(pack.errorCode()))
            AssetPackStatus.CANCELED -> return fail(Reason.Other)
            // An answer from before the request.
            AssetPackStatus.NOT_INSTALLED, AssetPackStatus.UNKNOWN -> return
            AssetPackStatus.WAITING_FOR_WIFI -> Wait.Wifi
            AssetPackStatus.REQUIRES_USER_CONFIRMATION -> Wait.Confirmation
            else -> Wait.None
        }
        // A late word about a download that was given up must not bring it back.
        if (listening) current.value = ModelState.Getting(pack.bytesDownloaded(), pack.totalBytesToDownload(), wait)
    }

    private fun fail(error: Exception?) = fail(reasonFor((error as? AssetPackException)?.errorCode))

    private fun fail(reason: Reason) {
        if (!listening) return
        listen(false)
        current.value = ModelState.Failed(reason)
    }

    @Synchronized
    private fun listen(on: Boolean) {
        if (on == listening) return
        listening = on
        if (on) packs.registerListener(listener) else packs.unregisterListener(listener)
    }

    override fun open(): ModelFiles? = try {
        if (builtIn()) {
            ModelFiles(map(context.assets.openFd(FINDER)), map(context.assets.openFd(PRINTER)))
        } else {
            folder()?.let { ModelFiles(map(File(it, FINDER)), map(File(it, PRINTER))) }
        }
    } catch (_: IOException) {
        null
    }

    override suspend fun bytes(): Long = when {
        builtIn() || current.value == ModelState.Missing -> 0
        else -> folder()?.let { File(it, FINDER).length() + File(it, PRINTER).length() } ?: 0
    }

    override suspend fun remove(): Boolean {
        if (builtIn()) {
            current.value = ModelState.Missing
            return true
        }
        return try {
            listen(false)
            current.value = ModelState.Missing
            packs.cancel(listOf(PACK))
            packs.removePack(PACK).finished() || folder() == null
        } catch (_: Exception) {
            false
        }
    }

    private fun builtIn(): Boolean = try {
        context.assets.openFd(FINDER).close()
        true
    } catch (_: IOException) {
        false
    }

    private fun folder(): File? = packs.getPackLocation(PACK)?.assetsPath()?.let(::File)
        ?.takeIf { File(it, FINDER).isFile && File(it, PRINTER).isFile }

    private fun map(file: File): ByteBuffer =
        FileInputStream(file).use { it.channel.map(FileChannel.MapMode.READ_ONLY, 0, it.channel.size()) }

    private fun map(asset: AssetFileDescriptor): ByteBuffer = asset.use { part ->
        // The stream only borrows the file, which [part] closes.
        FileInputStream(part.fileDescriptor).channel.map(FileChannel.MapMode.READ_ONLY, part.startOffset, part.declaredLength)
    }

    private suspend fun Task<*>.finished(): Boolean = suspendCancellableCoroutine { waiting ->
        addOnCompleteListener(Runnable::run) { waiting.resume(it.isSuccessful) }
    }
}

/** What to tell the person about one of Play's error codes. Null when it was no Play error. */
internal fun reasonFor(code: Int?): Reason = when (code) {
    AssetPackErrorCode.INSUFFICIENT_STORAGE -> Reason.NoSpace
    AssetPackErrorCode.NETWORK_ERROR -> Reason.NoNetwork
    AssetPackErrorCode.APP_UNAVAILABLE,
    AssetPackErrorCode.PACK_UNAVAILABLE,
    AssetPackErrorCode.API_NOT_AVAILABLE,
    AssetPackErrorCode.APP_NOT_OWNED,
    AssetPackErrorCode.UNRECOGNIZED_INSTALLATION,
    -> Reason.NotFromPlay
    else -> Reason.Other
}
