package com.dculus.tepal.feature.viewer

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.annotation.Keep
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleOut
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModel
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import com.dculus.tepal.core.faces.FaceRepository
import com.dculus.tepal.core.media.AlbumKey
import com.dculus.tepal.core.media.MediaChanges
import com.dculus.tepal.core.media.MediaItem
import com.dculus.tepal.core.media.MediaRepository
import com.dculus.tepal.core.places.PlaceRepository
import com.dculus.tepal.core.search.SearchRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.serialization.Serializable

/** What the viewer swipes through. */
@Serializable
sealed interface ViewerSource {
    @Serializable
    data object Library : ViewerSource

    @Serializable
    data object Favourites : ViewerSource

    @Serializable
    data class Album(val key: AlbumKey) : ViewerSource

    @Serializable
    data class Place(val id: Int) : ViewerSource

    /** A handful of items picked out by another screen, to compare them. */
    @Serializable
    data class Group(val ids: List<Long>) : ViewerSource

    /** What a search for these words finds, worked out again here rather than carried as thousands of ids. */
    @Serializable
    data class Search(val query: String) : ViewerSource

    /** The photos that show all of these people. */
    @Serializable
    data class People(val ids: List<Long>) : ViewerSource

    /**
     * What a description found, in the order it was shown. Carried as ids, because asking the model again may give
     * other photos, and not the words, which are kept nowhere. There are at most a few hundred.
     */
    @Serializable
    data class Described(val ids: List<Long>) : ViewerSource
}

@Keep
@Serializable
enum class ViewerSourceKind { Library, Favourites, Album, Place, Group, Search, People, Described }

/** Flat, because type-safe navigation only takes simple values. Build it with [ViewerRoute.of]. */
@Serializable
data class ViewerRoute(
    val startId: Long,
    val kind: ViewerSourceKind,
    val volume: String = "",
    val relativePath: String = "",
    val placeId: Int = 0,
    val ids: List<Long> = emptyList(),
    val query: String = "",
) {
    val source: ViewerSource
        get() = when (kind) {
            ViewerSourceKind.Library -> ViewerSource.Library
            ViewerSourceKind.Favourites -> ViewerSource.Favourites
            ViewerSourceKind.Album -> ViewerSource.Album(AlbumKey(volume, relativePath))
            ViewerSourceKind.Place -> ViewerSource.Place(placeId)
            ViewerSourceKind.Group -> ViewerSource.Group(ids)
            ViewerSourceKind.Search -> ViewerSource.Search(query)
            ViewerSourceKind.People -> ViewerSource.People(ids)
            ViewerSourceKind.Described -> ViewerSource.Described(ids)
        }

    companion object {
        fun of(source: ViewerSource, startId: Long) = when (source) {
            ViewerSource.Library -> ViewerRoute(startId, ViewerSourceKind.Library)
            ViewerSource.Favourites -> ViewerRoute(startId, ViewerSourceKind.Favourites)
            is ViewerSource.Album ->
                ViewerRoute(startId, ViewerSourceKind.Album, source.key.volume, source.key.relativePath)
            is ViewerSource.Place -> ViewerRoute(startId, ViewerSourceKind.Place, placeId = source.id)
            is ViewerSource.Group -> ViewerRoute(startId, ViewerSourceKind.Group, ids = source.ids)
            is ViewerSource.Search -> ViewerRoute(startId, ViewerSourceKind.Search, query = source.query)
            is ViewerSource.People -> ViewerRoute(startId, ViewerSourceKind.People, ids = source.ids)
            is ViewerSource.Described -> ViewerRoute(startId, ViewerSourceKind.Described, ids = source.ids)
        }
    }
}

/** Hands the app's navigation the face groups that [viewerScreen] reads. */
@HiltViewModel
class ViewerFacesViewModel @Inject constructor(val faces: FaceRepository) : ViewModel()

/** What can be done with a video. The work itself is another feature's, so the app's navigation provides it. */
class VideoActions(
    val onTrim: (MediaItem) -> Unit,
    /** The second value is the time of the frame on screen, in microseconds. */
    val onSaveFrame: (MediaItem, Long) -> Unit,
    val onMakeSmaller: (MediaItem) -> Unit,
)

/** Something another feature can do with an open photo, offered under "Tools for this photo". */
class PhotoTool(@param:DrawableRes val icon: Int, @param:StringRes val label: Int, val onOpen: (MediaItem) -> Unit)

private const val CLOSE_SCALE = 0.9f

/**
 * The full screen viewer. It draws edge to edge, so the app must not put its bottom bar or padding around it.
 *
 * A null [onEdit] or [onAddToAlbum] leaves that action out altogether.
 */
fun NavGraphBuilder.viewerScreen(
    repository: MediaRepository,
    changes: MediaChanges,
    onBack: () -> Unit,
    onEdit: ((MediaItem) -> Unit)? = null,
    onAddToAlbum: ((MediaItem) -> Unit)? = null,
    showWhatsApp: () -> Boolean = { true },
    places: PlaceRepository? = null,
    video: VideoActions? = null,
    search: SearchRepository? = null,
    faces: FaceRepository? = null,
    photoTools: List<PhotoTool> = emptyList(),
) {
    composable<ViewerRoute>(
        enterTransition = { fadeIn() },
        // Predictive back drags this one, so the screen behind shows while the finger is down.
        popExitTransition = { fadeOut() + scaleOut(targetScale = CLOSE_SCALE) },
    ) { entry ->
        val route = remember(entry) { entry.toRoute<ViewerRoute>() }
        val context = LocalContext.current.applicationContext
        val model = viewModel<ViewerViewModel>(
            factory = viewModelFactory {
                initializer {
                    ViewerViewModel(
                        repository = repository,
                        changes = changes,
                        details = AndroidDetailsReader(context),
                        location = AndroidLocationRemover(context),
                        source = route.source,
                        startId = route.startId,
                        saved = createSavedStateHandle(),
                        showWhatsApp = showWhatsApp(),
                        places = places,
                        search = search,
                        faces = faces,
                    )
                }
            },
        )
        ViewerScreen(model, onBack, onEdit, onAddToAlbum, video, photoTools)
    }
}
