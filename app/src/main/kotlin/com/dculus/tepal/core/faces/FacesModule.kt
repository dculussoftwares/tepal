package com.dculus.tepal.core.faces

import android.app.Activity
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow

@Module
@InstallIn(SingletonComponent::class)
internal object FacesModule {
    @Provides
    @Singleton
    fun faces(): FaceRepository = NoFaces
}

/** Stands in until the engine is built. */
private object NoFaces : FaceRepository {
    override val state = MutableStateFlow<FacesState>(FacesState.Off)
    override val index = MutableStateFlow(FaceIndex(ready = true))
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
