package com.dculus.tepal.core.faces

import android.app.Activity
import com.dculus.tepal.core.media.MediaItem
import kotlinx.coroutines.flow.MutableStateFlow

/** Says what a test tells it to, for the screens that only read face groups. */
class LinkFaceRepository(
    state: FacesState = FacesState.Off,
    index: FaceIndex = FaceIndex(ready = true),
) : FaceRepository {
    override val state = MutableStateFlow(state)
    override val index = MutableStateFlow(index)
    override fun turnOn() = Unit
    override suspend fun turnOff() = true
    override fun confirmDownload(activity: Activity) = Unit
    override fun setPaused(paused: Boolean) = Unit
    override fun setOnlyWhileCharging(only: Boolean) = Unit
    override fun setWatched(watched: Boolean) = Unit
    override suspend fun spaceUsed() = 0L
    override suspend fun rename(personId: Long, name: String) = false
    override suspend fun setMainPhoto(personId: Long, itemId: Long) = false
    override suspend fun join(from: Long, into: Long): FaceUndo? = null
    override suspend fun notSame(first: Long, second: Long) = false
    override suspend fun setHidden(personId: Long, hidden: Boolean) = false
    override suspend fun takeOut(personId: Long, itemIds: Set<Long>): FaceUndo? = null
    override suspend fun undo(change: FaceUndo) = false
}

fun person(id: Long, name: String?, vararg items: MediaItem) =
    Person(id, name, FaceCrop(items.first(), 0f, 0f, 1f, 1f), items.toList())

fun facesOn() = FacesState.On(checked = 1, total = 1, activity = FacesState.On.Activity.Done)
