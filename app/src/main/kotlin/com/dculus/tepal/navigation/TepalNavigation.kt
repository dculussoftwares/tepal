package com.dculus.tepal.navigation

import android.widget.Toast
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.dculus.tepal.R
import com.dculus.tepal.core.data.SettingsStore
import com.dculus.tepal.core.media.AlbumKey
import com.dculus.tepal.core.media.MediaChanges
import com.dculus.tepal.core.media.MediaItem
import com.dculus.tepal.core.media.MediaRepository
import com.dculus.tepal.core.memories.OpenRequest
import com.dculus.tepal.core.memories.OpenRequests
import com.dculus.tepal.core.stats.Feature
import com.dculus.tepal.core.stats.Stats
import com.dculus.tepal.core.stats.StatsEvent
import com.dculus.tepal.core.ui.LocalTepalPalette
import com.dculus.tepal.core.ui.TransferCard
import com.dculus.tepal.core.ui.TransferRequests
import com.dculus.tepal.core.ui.transferCardShown
import com.dculus.tepal.core.ui.selection.ExtraAction
import com.dculus.tepal.core.ui.selection.SelectionState
import com.dculus.tepal.feature.albums.AlbumFilter
import com.dculus.tepal.feature.albums.CopyMoveRoute
import com.dculus.tepal.feature.albums.albumsScreens
import com.dculus.tepal.feature.albums.albumsTab
import com.dculus.tepal.feature.albums.openAlbum
import com.dculus.tepal.feature.albums.openAllAlbums
import com.dculus.tepal.feature.albums.rememberCopyMove
import com.dculus.tepal.feature.bin.BinRoute
import com.dculus.tepal.feature.bin.binDestination
import com.dculus.tepal.feature.cleanup.CleanUpRoute
import com.dculus.tepal.feature.cleanup.CleanUpToolRow
import com.dculus.tepal.feature.cleanup.cleanUpScreen
import com.dculus.tepal.feature.clearer.ClearerPicture
import com.dculus.tepal.feature.clearer.ClearerRoute
import com.dculus.tepal.feature.clearer.clearerScreen
import com.dculus.tepal.feature.editor.EditorRoute
import com.dculus.tepal.feature.editor.editorScreen
import com.dculus.tepal.feature.memories.HiddenMemoriesRoute
import com.dculus.tepal.feature.memories.MemoriesRoute
import com.dculus.tepal.feature.memories.memoriesScreens
import com.dculus.tepal.feature.memories.rememberMemoriesRow
import com.dculus.tepal.feature.memories.rememberOnThisDayCard
import com.dculus.tepal.feature.people.PeopleRoute
import com.dculus.tepal.feature.people.PeopleSettingsRoute
import com.dculus.tepal.feature.people.PersonRoute
import com.dculus.tepal.feature.people.peopleScreens
import com.dculus.tepal.feature.photos.photosDestination
import com.dculus.tepal.feature.phototext.PhotoTextRoute
import com.dculus.tepal.feature.phototext.PhotoTextToolRow
import com.dculus.tepal.feature.phototext.photoTextScreen
import com.dculus.tepal.feature.places.PlacesRoute
import com.dculus.tepal.feature.places.PlaceRoute
import com.dculus.tepal.feature.places.PlacesViewModel
import com.dculus.tepal.feature.places.placesScreens
import com.dculus.tepal.feature.recap.RecapRoute
import com.dculus.tepal.feature.recap.recapScreen
import com.dculus.tepal.feature.recap.recapToolCard
import com.dculus.tepal.feature.privateshare.PRIVATE_SHARE_MOST
import com.dculus.tepal.feature.privateshare.PrivateShareRoute
import com.dculus.tepal.feature.privateshare.PrivateShareToolRow
import com.dculus.tepal.feature.privateshare.privateShareScreen
import com.dculus.tepal.feature.search.DescribeRoute
import com.dculus.tepal.feature.search.SearchViewModel
import com.dculus.tepal.feature.search.describeScreen
import com.dculus.tepal.feature.search.searchDestination
import com.dculus.tepal.feature.select.SelectionScaffold
import com.dculus.tepal.feature.select.SelectionViewModel
import com.dculus.tepal.feature.settings.openSettings
import com.dculus.tepal.feature.settings.settingsScreens
import com.dculus.tepal.feature.swipe.SwipeHeroCard
import com.dculus.tepal.feature.swipe.SwipeRoute
import com.dculus.tepal.feature.swipe.swipeScreen
import com.dculus.tepal.feature.tools.PickPhotosRoute
import com.dculus.tepal.feature.tools.ToolCard
import com.dculus.tepal.feature.tools.Tools
import com.dculus.tepal.feature.tools.pickPhotos
import com.dculus.tepal.feature.tools.toolsTab
import com.dculus.tepal.feature.video.SmallerRoute
import com.dculus.tepal.feature.video.TrimRoute
import com.dculus.tepal.feature.video.rememberSaveFrame
import com.dculus.tepal.feature.video.videoScreens
import com.dculus.tepal.feature.viewer.PhotoTool
import com.dculus.tepal.feature.viewer.VideoActions
import com.dculus.tepal.feature.viewer.ViewerFacesViewModel
import com.dculus.tepal.feature.viewer.ViewerRoute
import com.dculus.tepal.feature.viewer.ViewerSource
import com.dculus.tepal.feature.viewer.shareIntent
import com.dculus.tepal.feature.viewer.tryStart
import com.dculus.tepal.feature.viewer.viewerScreen
import kotlinx.serialization.Serializable

@Serializable
internal data object TabsRoute

/** For [PickPhotosRoute]: which tool photos are being chosen for. */
private const val PRIVATE_SHARE_TOOL = "private-share"
private const val TEXT_TOOL = "text"
private const val CLEARER_TOOL = "clearer"

/** Full screen destinations are beside the tabs, not inside them, so opening one never resizes the grid behind it. */
@Composable
fun TepalNavigation(
    repository: MediaRepository,
    changes: MediaChanges,
    settings: SettingsStore,
    opens: OpenRequests,
) {
    val navController = rememberNavController()
    val context = LocalContext.current.applicationContext
    val entry by navController.currentBackStackEntryAsState()
    // The picker is a sheet over a page; the page decides where the transfer card goes.
    val page = if (entry?.destination?.hasRoute<CopyMoveRoute>() == true) {
        navController.previousBackStackEntry
    } else {
        entry
    }
    // The tabs show the card above their bottom bar, other pages at the bottom. The editor's tools need that room.
    val cardBelow = page != null && !page.destination.hasRoute<TabsRoute>() &&
        !page.destination.hasRoute<EditorRoute>() && !page.destination.hasRoute<ClearerRoute>() && transferCardShown()
    val copyMove = rememberCopyMove(navController)
    val saveFrame = rememberSaveFrame()
    val videoActions = VideoActions(
        onTrim = { navController.navigate(TrimRoute(it.id)) { launchSingleTop = true } },
        onSaveFrame = saveFrame,
        onMakeSmaller = { navController.navigate(SmallerRoute(it.id)) { launchSingleTop = true } },
    )
    val openBin = { navController.navigate(BinRoute) { launchSingleTop = true } }
    val openPeople = { navController.navigate(PeopleRoute) { launchSingleTop = true } }
    val openMemory = { years: Int -> navController.navigate(MemoriesRoute(years)) { launchSingleTop = true } }
    // The story shares from outside any activity of its own.
    val activity = LocalContext.current
    val faces = hiltViewModel<ViewerFacesViewModel>().faces
    val places = hiltViewModel<PlacesViewModel>()
    val placeIndex = places.index.collectAsStateWithLifecycle()
    // For the viewer opened from a search; the tab has a model of its own.
    val search = hiltViewModel<SearchViewModel>().search

    TransferRequests()
    val request by opens.pending.collectAsStateWithLifecycle()
    // After the NavHost below has its graph.
    LaunchedEffect(request) {
        when (val asked = request ?: return@LaunchedEffect) {
            is OpenRequest.Memory -> {
                // A story already open would stay on its own year.
                navController.popBackStack<MemoriesRoute>(inclusive = true)
                openMemory(asked.yearsAgo)
            }
            is OpenRequest.Photo -> navController.navigate(
                ViewerRoute.of(ViewerSource.Album(asked.album), asked.id),
            ) { launchSingleTop = true }
        }
        opens.pending.value = null
    }
    TrackScreens(navController)
    // The viewer is dark in every theme, and so must be what is around the card below it.
    val overMedia = page?.destination?.run { hasRoute<ViewerRoute>() || hasRoute<MemoriesRoute>() } == true
    Surface(color = if (overMedia) LocalTepalPalette.current.media else MaterialTheme.colorScheme.background) {
        Column {
            Box(
                Modifier
                    .weight(1f)
                    .then(if (cardBelow) Modifier.consumeWindowInsets(WindowInsets.navigationBars) else Modifier),
            ) {
                NavHost(
                    navController = navController,
                    startDestination = TabsRoute,
                    enterTransition = { fadeIn() },
                    exitTransition = { ExitTransition.None },
                    popEnterTransition = { EnterTransition.None },
                    popExitTransition = { fadeOut() },
                ) {
                    composable<TabsRoute> {
                        Tabs(
                            onOpen = { navController.view(ViewerSource.Library, it) },
                            onOpenAlbum = navController::openAlbum,
                            onSeeAll = navController::openAllAlbums,
                            onOpenBin = openBin,
                            onOpenPlaces = { navController.navigate(PlacesRoute) { launchSingleTop = true } },
                            hasPlaces = { placeIndex.value.places.isNotEmpty() },
                            onOpenFound = { item, query -> navController.view(ViewerSource.Search(query), item) },
                            onOpenDescribed = { item, ids -> navController.view(ViewerSource.Described(ids), item) },
                            onDescribe = { navController.navigate(DescribeRoute) { launchSingleTop = true } },
                            onOpenPlace = { navController.navigate(PlaceRoute(it)) { launchSingleTop = true } },
                            onAddToAlbum = { copyMove(it, null) },
                            onSettings = navController::openSettings,
                            onOpenMemory = openMemory,
                            tools = {
                                val recap = recapToolCard { navController.navigate(RecapRoute) { launchSingleTop = true } }
                                Tools(
                                    lookBack = listOfNotNull(recap, rememberOnThisDayCard(openMemory)),
                                    hero = {
                                        SwipeHeroCard { navController.navigate(SwipeRoute(it)) { launchSingleTop = true } }
                                    },
                                    change = listOf(
                                        ToolCard(
                                            stringResource(R.string.clearer_title),
                                            stringResource(R.string.clearer_hint),
                                            onOpen = {
                                                navController.navigate(PickPhotosRoute(CLEARER_TOOL)) { launchSingleTop = true }
                                            },
                                        ) { ClearerPicture() },
                                    ),
                                    more = listOf(
                                        { CleanUpToolRow({ navController.navigate(CleanUpRoute) { launchSingleTop = true } }) },
                                        {
                                            PrivateShareToolRow {
                                                navController.navigate(
                                                    PickPhotosRoute(PRIVATE_SHARE_TOOL, PRIVATE_SHARE_MOST),
                                                ) { launchSingleTop = true }
                                            }
                                        },
                                        { PhotoTextToolRow { navController.navigate(PickPhotosRoute(TEXT_TOOL)) { launchSingleTop = true } } },
                                    ),
                                )
                            },
                            onOpenPeople = openPeople,
                            onOpenPerson = { navController.navigate(PersonRoute(it)) { launchSingleTop = true } },
                        )
                    }
                    recapScreen(onBack = { navController.popBackStack<RecapRoute>(inclusive = true) })
                    memoriesScreens(
                        onCloseStory = { navController.popBackStack<MemoriesRoute>(inclusive = true) },
                        onShare = { activity.tryStart(shareIntent(it)) },
                        onView = { ids, id ->
                            navController.navigate(ViewerRoute.of(ViewerSource.Group(ids), id)) { launchSingleTop = true }
                        },
                        onBackFromHidden = { navController.popBackStack<HiddenMemoriesRoute>(inclusive = true) },
                    )
                    describeScreen(onBack = { navController.popBackStack<DescribeRoute>(inclusive = true) })
                    cleanUpScreen(
                        onBack = { navController.popBackStack<CleanUpRoute>(inclusive = true) },
                        onView = { ids, id ->
                            navController.navigate(ViewerRoute.of(ViewerSource.Group(ids), id)) { launchSingleTop = true }
                        },
                        selectable = { check, content -> Selectable(onAddToAlbum = null, check, content = content) },
                    )
                    swipeScreen(
                        onBack = { navController.popBackStack<SwipeRoute>(inclusive = true) },
                        onView = { navController.view(ViewerSource.Group(listOf(it.id)), it) },
                    )
                    albumsScreens(
                        navController,
                        onOpen = { item, album ->
                            navController.view(album?.let(ViewerSource::Album) ?: ViewerSource.Favourites, item)
                        },
                        copyMove = copyMove,
                        selectable = { content -> Selectable({ copyMove(it, null) }, content = content) },
                    )
                    peopleScreens(
                        navController,
                        onOpen = { item, ids -> navController.view(ViewerSource.People(ids), item) },
                        selectable = { extra, content ->
                            Selectable({ copyMove(it, null) }, extraAction = extra, content = content)
                        },
                    )
                    placesScreens(
                        navController,
                        onOpen = { item, place -> navController.view(ViewerSource.Place(place), item) },
                        selectable = { content -> Selectable({ copyMove(it, null) }, content = content) },
                    )
                    binDestination(
                        repository,
                        changes,
                        onBack = { navController.popBackStack<BinRoute>(inclusive = true) },
                    )
                    viewerScreen(
                        repository,
                        changes,
                        onBack = { navController.popBackStack<ViewerRoute>(inclusive = true) },
                        onEdit = { item -> navController.navigate(EditorRoute(item.id)) { launchSingleTop = true } },
                        onAddToAlbum = { item -> copyMove(listOf(item), null) },
                        showWhatsApp = { settings.settings.value?.whatsAppInPhotos ?: false },
                        places = places.repository,
                        video = videoActions,
                        search = search,
                        faces = faces,
                        photoTools = listOf(
                            PhotoTool(R.drawable.ic_private_share, R.string.private_share) {
                                navController.navigate(PrivateShareRoute(listOf(it.id))) { launchSingleTop = true }
                            },
                            PhotoTool(R.drawable.ic_photo_text, R.string.phototext_title) { item ->
                                navController.navigate(PhotoTextRoute(item.id)) { launchSingleTop = true }
                            },
                            PhotoTool(R.drawable.ic_clearer, R.string.clearer_title) {
                                navController.navigate(ClearerRoute(it.id)) { launchSingleTop = true }
                            },
                        ),
                    )
                    clearerScreen(
                        onClose = { navController.popBackStack<ClearerRoute>(inclusive = true) },
                        onSaved = {
                            Stats.log(StatsEvent.FeatureUsed(Feature.MadeClearer))
                            Toast.makeText(context, R.string.clearer_saved, Toast.LENGTH_SHORT).show()
                        },
                    )
                    photoTextScreen(
                        onBack = { navController.popBackStack<PhotoTextRoute>(inclusive = true) },
                        onCopied = { Stats.log(StatsEvent.FeatureUsed(Feature.TextCopied)) },
                    )
                    pickPhotos(onBack = { navController.popBackStack<PickPhotosRoute>(inclusive = true) }) { tool, photos ->
                        when (tool) {
                            CLEARER_TOOL -> navController.navigate(ClearerRoute(photos.first().id)) {
                                popUpTo<PickPhotosRoute> { inclusive = true }
                            }
                            TEXT_TOOL -> navController.navigate(PhotoTextRoute(photos.first().id)) {
                                popUpTo<PickPhotosRoute> { inclusive = true }
                            }
                            PRIVATE_SHARE_TOOL -> navController.navigate(PrivateShareRoute(photos.map { it.id })) {
                                popUpTo<PickPhotosRoute> { inclusive = true }
                            }
                        }
                    }
                    privateShareScreen(onBack = { navController.popBackStack<PrivateShareRoute>(inclusive = true) })
                    videoScreens(onClose = { navController.popBackStack() })
                    settingsScreens(
                        navController,
                        openBin,
                        onOpenHidden = { navController.navigate(HiddenMemoriesRoute) { launchSingleTop = true } },
                        onOpenPeople = openPeople,
                        onOpenPeopleSettings = {
                            navController.navigate(PeopleSettingsRoute) { launchSingleTop = true }
                        },
                        onDescribe = { navController.navigate(DescribeRoute) { launchSingleTop = true } },
                    )
                    editorScreen(
                        onClose = { navController.popBackStack<EditorRoute>(inclusive = true) },
                        onSaved = {
                            Stats.log(StatsEvent.FeatureUsed(Feature.EditSaved))
                            Toast.makeText(context, R.string.editor_saved, Toast.LENGTH_SHORT).show()
                        },
                    )
                }
            }
            if (cardBelow) TransferCard(Modifier.navigationBarsPadding())
        }
    }
}

private fun NavHostController.view(source: ViewerSource, item: MediaItem) =
    navigate(ViewerRoute.of(source, item.id)) { launchSingleTop = true }

/** A full screen page whose photos can be selected. Each page has a selection of its own. */
@Composable
private fun Selectable(
    onAddToAlbum: ((List<MediaItem>) -> Unit)?,
    beforeDelete: (suspend (List<MediaItem>) -> List<MediaItem>)? = null,
    extraAction: ExtraAction? = null,
    content: @Composable (SelectionState) -> Unit,
) {
    val model = hiltViewModel<SelectionViewModel>()
    SelectionScaffold(
        model,
        onAddToAlbum = onAddToAlbum,
        beforeDelete = beforeDelete,
        extraAction = extraAction,
    ) { padding ->
        Box(Modifier.padding(padding).consumeWindowInsets(padding)) { content(model.selection) }
    }
}

@Composable
private fun Tabs(
    onOpen: (MediaItem) -> Unit,
    onOpenAlbum: (AlbumKey?) -> Unit,
    onSeeAll: (AlbumFilter) -> Unit,
    onOpenBin: () -> Unit,
    onOpenPlaces: () -> Unit,
    hasPlaces: () -> Boolean,
    onOpenFound: (MediaItem, String) -> Unit,
    onOpenDescribed: (MediaItem, List<Long>) -> Unit,
    onDescribe: () -> Unit,
    onOpenPlace: (Int) -> Unit,
    onAddToAlbum: (List<MediaItem>) -> Unit,
    onSettings: () -> Unit,
    tools: @Composable () -> Tools,
    onOpenPeople: () -> Unit,
    onOpenPerson: (Long) -> Unit,
    onOpenMemory: (Int) -> Unit,
) {
    val navController = rememberNavController()
    val entry by navController.currentBackStackEntryAsState()
    val selected = TopLevelTab.entries.firstOrNull { tab ->
        entry?.destination?.hierarchy?.any { it.hasRoute(tab.route::class) } == true
    } ?: TopLevelTab.Photos
    TrackScreens(navController)

    val selecting = hiltViewModel<SelectionViewModel>()

    SelectionScaffold(
        model = selecting,
        aboveBar = { TransferCard() },
        bottomBar = { TepalBottomBar(selected, onSelect = navController::switchTo) },
        onAddToAlbum = onAddToAlbum,
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = PhotosRoute,
            enterTransition = { EnterTransition.None },
            exitTransition = { ExitTransition.None },
            modifier = Modifier.padding(padding).consumeWindowInsets(padding),
        ) {
            photosDestination(selecting.selection, onOpen, onSettings, onOpenPeople) {
                rememberMemoriesRow(onOpenMemory)
            }
            albumsTab(
                onOpenAlbum,
                onSeeAll,
                onOpenBin,
                onSettings,
                onOpenPlaces,
                hasPlaces,
                onOpenPeople = onOpenPeople,
                onOpenPerson = onOpenPerson,
            )
            searchDestination(
                selecting.selection,
                onOpenFound,
                onOpenAlbum,
                onOpenPlace,
                onSettings,
                onOpenPerson,
                onOpenPeople,
                onOpenDescribed,
                onDescribe,
            )
            toolsTab(onSettings, tools)
        }
    }
}

private fun NavHostController.switchTo(tab: TopLevelTab) {
    navigate(tab.route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}
