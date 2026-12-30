package com.dculus.tepal.feature.albums

import android.provider.MediaStore
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dculus.tepal.core.data.EmptyAlbum
import com.dculus.tepal.core.data.EmptyAlbumDao
import com.dculus.tepal.core.media.Album
import com.dculus.tepal.core.media.AlbumKey
import com.dculus.tepal.core.media.MediaRepository
import com.dculus.tepal.core.media.changes.AlbumNameProblem
import com.dculus.tepal.core.media.changes.AlbumNames
import com.dculus.tepal.core.stats.Feature
import com.dculus.tepal.core.stats.Stats
import com.dculus.tepal.core.stats.StatsEvent
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface NameProblem {
    data class Invalid(val problem: AlbumNameProblem) : NameProblem

    data object Taken : NameProblem
}

/** What is wrong with [typed] as the name of a new album; spaces around it are ignored. */
fun newAlbumProblem(typed: String, albums: List<Album>, favouritesName: String): NameProblem? {
    val name = typed.trim()
    AlbumNames.problem(name)?.let { return NameProblem.Invalid(it) }
    val path = AlbumNames.relativePath(name)
    val taken = name.equals(favouritesName, ignoreCase = true) || albums.any {
        it.name.equals(name, ignoreCase = true) ||
            (it.key.volume == MediaStore.VOLUME_EXTERNAL_PRIMARY && it.key.relativePath.equals(path, true))
    }
    return if (taken) NameProblem.Taken else null
}

@HiltViewModel
class NewAlbumViewModel(
    repository: MediaRepository,
    private val emptyAlbums: EmptyAlbumDao,
    private val clock: () -> Long,
) : ViewModel() {
    @Inject constructor(repository: MediaRepository, emptyAlbums: EmptyAlbumDao) :
        this(repository, emptyAlbums, System::currentTimeMillis)

    /** Null until the albums are known; a name cannot be checked before that. */
    val albums: StateFlow<List<Album>?> =
        repository.albums.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Calls [onCreated] once the album is stored, or does nothing if the name cannot be used. */
    fun create(typed: String, favouritesName: String, onCreated: (AlbumKey) -> Unit) {
        val known = albums.value ?: return
        if (newAlbumProblem(typed, known, favouritesName) != null) return
        // New albums are made on the phone; an SD card gets its folders from what is already on it.
        val key = AlbumKey(MediaStore.VOLUME_EXTERNAL_PRIMARY, AlbumNames.relativePath(typed.trim()))
        viewModelScope.launch {
            emptyAlbums.add(EmptyAlbum(key.volume, key.relativePath, clock()))
            Stats.log(StatsEvent.FeatureUsed(Feature.NewAlbum))
            onCreated(key)
        }
    }
}
