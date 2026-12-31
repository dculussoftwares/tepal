package com.dculus.tepal.core.faces

import android.app.Activity
import kotlinx.coroutines.flow.StateFlow

/** Where the two model files are. */
internal sealed interface ModelState {
    /** Not on the phone, and nobody has asked for them. */
    data object Missing : ModelState

    data class Getting(
        val downloadedBytes: Long,
        val totalBytes: Long,
        val wait: FacesState.Getting.Wait = FacesState.Getting.Wait.None,
    ) : ModelState

    data class Failed(val reason: FacesState.GetFailed.Reason) : ModelState

    data object Ready : ModelState
}

internal interface FaceModels {
    val state: StateFlow<ModelState>

    /** Makes the models ready, downloading them if they are not on the phone. */
    fun get()

    /** Shows Google Play's question, if it is waiting for an answer. */
    fun confirm(activity: Activity)

    /** Null when they are not there after all. */
    fun open(): ModelFiles?

    /** Bytes that [remove] would free. */
    suspend fun bytes(): Long

    /** Stops a download and deletes what was downloaded. False if that did not work. */
    suspend fun remove(): Boolean
}
