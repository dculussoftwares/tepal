package com.dculus.tepal.core.models

import android.app.Activity
import android.content.Context
import android.content.res.AssetFileDescriptor
import com.dculus.tepal.core.models.PackState.Failed.Reason
import com.dculus.tepal.core.models.PackState.Getting.Wait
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

/**
 * The pack [name] with [files], given by their path inside it. Play is told the name of the pack and nothing else, and
 * its library is not touched before [get], unless an earlier [get] has to be looked up by [check].
 */
class PlayModelPack(
    private val context: Context,
    private val name: String,
    private val files: List<String>,
    play: () -> AssetPackManager = { AssetPackManagerFactory.getInstance(context) },
) : ModelPack {
    private val packs by lazy(play)
    private val current = MutableStateFlow<PackState>(PackState.Missing)
    override val state: StateFlow<PackState> = current.asStateFlow()

    private val listener = AssetPackStateUpdateListener { if (it.name() == name) show(it) }
    private var listening = false

    override fun check() {
        val there = try {
            builtIn() || folder() != null
        } catch (_: Exception) {
            false
        }
        if (there) {
            current.value = PackState.Ready
        } else if (current.value == PackState.Ready) {
            current.value = PackState.Missing
        }
    }

    override fun get() {
        check()
        if (current.value == PackState.Ready) return
        current.value = PackState.Getting(0, 0)
        try {
            listen(true)
            packs.fetch(listOf(name)).addOnCompleteListener { task ->
                if (task.isSuccessful) task.result.packStates()[name]?.let(::show) else fail(task.exception)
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
                current.value = if (folder() != null) PackState.Ready else PackState.Failed(Reason.Other)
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
        if (listening) current.value = PackState.Getting(pack.bytesDownloaded(), pack.totalBytesToDownload(), wait)
    }

    private fun fail(error: Exception?) = fail(reasonFor((error as? AssetPackException)?.errorCode))

    private fun fail(reason: Reason) {
        if (!listening) return
        listen(false)
        current.value = PackState.Failed(reason)
    }

    @Synchronized
    private fun listen(on: Boolean) {
        if (on == listening) return
        listening = on
        if (on) packs.registerListener(listener) else packs.unregisterListener(listener)
    }

    override fun open(file: String): ByteBuffer? = try {
        if (builtIn()) map(context.assets.openFd(file)) else folder()?.let { map(File(it, file)) }
    } catch (_: IOException) {
        null
    }

    override suspend fun bytes(): Long = when {
        current.value == PackState.Missing || builtIn() -> 0
        else -> folder()?.let { folder -> files.sumOf { File(folder, it).length() } } ?: 0
    }

    override suspend fun remove(): Boolean {
        if (builtIn()) {
            current.value = PackState.Missing
            return true
        }
        return try {
            listen(false)
            current.value = PackState.Missing
            packs.cancel(listOf(name))
            packs.removePack(name).finished() || folder() == null
        } catch (_: Exception) {
            false
        }
    }

    private fun builtIn(): Boolean = try {
        files.forEach { context.assets.openFd(it).close() }
        true
    } catch (_: IOException) {
        false
    }

    private fun folder(): File? = packs.getPackLocation(name)?.assetsPath()?.let(::File)
        ?.takeIf { folder -> files.all { File(folder, it).isFile } }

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
