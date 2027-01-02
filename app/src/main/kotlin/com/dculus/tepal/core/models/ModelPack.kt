package com.dculus.tepal.core.models

import android.app.Activity
import java.nio.ByteBuffer
import kotlinx.coroutines.flow.StateFlow

/** Where the files of a model are. */
sealed interface PackState {
    /** Not on the phone, and nobody has asked for them. */
    data object Missing : PackState

    data class Getting(val downloadedBytes: Long, val totalBytes: Long, val wait: Wait = Wait.None) : PackState {
        enum class Wait {
            None,
            Wifi,

            /** Google Play wants to ask something first: call [ModelPack.confirm]. */
            Confirmation,
        }
    }

    data class Failed(val reason: Reason) : PackState {
        enum class Reason { NoSpace, NoNetwork, NotFromPlay, Other }
    }

    data object Ready : PackState
}

/**
 * Model files that Google Play downloads only when somebody turns on what needs them. Builds that are not from Play
 * carry them inside the app, and then nothing is downloaded.
 */
interface ModelPack {
    val state: StateFlow<PackState>

    /** Looks whether the files are there, without downloading. Call it before relying on [state] after a start. */
    fun check()

    /** Makes the files ready, downloading them if they are not on the phone. Only after the person agreed. */
    fun get()

    /** Shows Google Play's question, if it is waiting for an answer. */
    fun confirm(activity: Activity)

    /** One of the pack's files, mapped and not copied. Null when it is not there after all. */
    fun open(file: String): ByteBuffer?

    /** Bytes that [remove] would free. */
    suspend fun bytes(): Long

    /** Stops a download and deletes what was downloaded. False if that did not work. */
    suspend fun remove(): Boolean
}
