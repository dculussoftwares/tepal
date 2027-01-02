package com.dculus.tepal.core.describe

import android.app.Activity
import com.dculus.tepal.core.models.PackState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

sealed interface DescribeState {
    /** The settings have not been read yet. */
    data object Unknown : DescribeState

    data object Off : DescribeState

    /** On, but the model is not there yet. [pack] says how far it is, or why it failed. Never [PackState.Ready]. */
    data class Getting(val pack: PackState) : DescribeState

    /** [checked] of [total] photos have been looked at, and can be found. */
    data class On(val checked: Int, val total: Int, val activity: Activity) : DescribeState {
        enum class Activity {
            Running,

            /** Face groups are being made, which goes first. */
            WaitingForFaces,
            WaitingForCharger,
            WaitingForBattery,
            Done,
        }
    }
}

/** Everything about search by description that a screen may use. */
interface DescribeRepository {
    val state: StateFlow<DescribeState>

    /** Fetches the model if needed, then starts. Also the way to try again after a download failed. */
    fun turnOn()

    /** Stops, then deletes what is known about photos and the model. False if something is left; it is tried again at next start. */
    suspend fun turnOff(): Boolean

    /** Shows Google Play's own question about using mobile data. */
    fun confirmDownload(activity: Activity)

    fun setOnlyWhileCharging(only: Boolean)

    /** Bytes used by what is known about photos and the model. */
    suspend fun spaceUsed(): Long

    /**
     * Photos that fit [words], now and whenever the library or what is known about it changes. Null while this is off
     * or the model is missing. The words stay in memory, and only while this is collected.
     */
    fun find(words: String): Flow<Described?>

    /** Those of [examples] that have a best match or several less sure ones, in their order. None while this is off. */
    fun finding(examples: List<String>): Flow<List<String>>
}
