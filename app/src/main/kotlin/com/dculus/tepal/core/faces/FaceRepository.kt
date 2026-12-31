package com.dculus.tepal.core.faces

import android.app.Activity
import androidx.compose.runtime.Immutable
import com.dculus.tepal.core.media.MediaItem
import kotlinx.coroutines.flow.StateFlow

/** One face in one photo. The edges are parts of the upright picture, 0 to 1, with some room around the face. */
@Immutable
data class FaceCrop(val item: MediaItem, val left: Float, val top: Float, val right: Float, val bottom: Float)

/** Photos of one face, newest first. Never empty. */
@Immutable
data class Person(
    val id: Long,
    /** Null until the person using the app gives one. */
    val name: String?,
    /** The face shown for them. */
    val face: FaceCrop,
    val items: List<MediaItem>,
)

/** Two groups that may be one person. [second] would go into [first], which is the named or larger one. */
@Immutable
data class SamePair(val first: Person, val second: Person)

data class FaceIndex(
    /** Named people first, then the others, each with the most photos first. Without hidden ones. */
    val people: List<Person> = emptyList(),
    val hidden: List<Person> = emptyList(),
    /** Worth asking about, the likeliest first. */
    val pairs: List<SamePair> = emptyList(),
    /** Who is in a photo, by item id: ids from [people]. */
    val inPhoto: Map<Long, Set<Long>> = emptyMap(),
    /** False until the library and the saved groups have been read once. */
    val ready: Boolean = false,
) {
    val named: List<Person> get() = people.filter { it.name != null }
    val unnamed: List<Person> get() = people.filter { it.name == null }
}

sealed interface FacesState {
    /** The settings have not been read yet. */
    data object Unknown : FacesState

    data object Off : FacesState

    /** Google Play is fetching the face model. */
    data class Getting(val downloadedBytes: Long, val totalBytes: Long, val wait: Wait = Wait.None) : FacesState {
        /** What Play waits for. [Confirmation]: call [FaceRepository.confirmDownload]. */
        enum class Wait { None, Wifi, Confirmation }
    }

    data class GetFailed(val reason: Reason) : FacesState {
        /** [NotFromPlay]: this copy of Tepal did not come from Google Play, so Play has no model for it. */
        enum class Reason { NoSpace, NoNetwork, NotFromPlay, Other }
    }

    /** [checked] of [total] photos have been looked at. */
    data class On(val checked: Int, val total: Int, val activity: Activity) : FacesState {
        enum class Activity { Running, Paused, WaitingForCharger, WaitingForBattery, Done }
    }
}

/** What a change did, to take it back. Kept in memory only. */
interface FaceUndo

/** Everything about faces that a screen may use. Changes are saved before they return; false or null means not saved. */
interface FaceRepository {
    val state: StateFlow<FacesState>

    val index: StateFlow<FaceIndex>

    /** Fetches the model if needed, then starts. Also the way to try again after [FacesState.GetFailed]. */
    fun turnOn()

    /** Stops, then deletes all face data and the model. False if something is left; it is tried again at next start. */
    suspend fun turnOff(): Boolean

    /** Shows Google Play's own question about using mobile data. */
    fun confirmDownload(activity: Activity)

    fun setPaused(paused: Boolean)

    fun setOnlyWhileCharging(only: Boolean)

    /** While the scanning page is on screen photos are checked without waiting for a charger. */
    fun setWatched(watched: Boolean)

    /** Bytes used by face data and the model. */
    suspend fun spaceUsed(): Long

    /** A blank name takes the name away. */
    suspend fun rename(personId: Long, name: String): Boolean

    /** The face of [personId] in this photo becomes the one shown for them. */
    suspend fun setMainPhoto(personId: Long, itemId: Long): Boolean

    /** Everything of [from] goes to [into], which keeps its name, or takes the other's if it has none. */
    suspend fun join(from: Long, into: Long): FaceUndo?

    /** Never ask about these two again, and never join them by itself. */
    suspend fun notSame(first: Long, second: Long): Boolean

    suspend fun setHidden(personId: Long, hidden: Boolean): Boolean

    /** These photos do not show [personId]. They are never put back there by itself. */
    suspend fun takeOut(personId: Long, itemIds: Set<Long>): FaceUndo?

    suspend fun undo(change: FaceUndo): Boolean
}
