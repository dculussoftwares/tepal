package com.dculus.tepal.feature.people

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import com.dculus.tepal.R
import com.dculus.tepal.core.faces.FacesState
import com.dculus.tepal.core.media.MediaItem
import com.dculus.tepal.core.ui.selection.ExtraAction
import com.dculus.tepal.core.ui.selection.SelectionState
import kotlinx.serialization.Serializable

/** The main entry: asks first when face groups are off, else the download, the progress or everyone found. */
@Serializable
data object PeopleRoute

@Serializable
data object PeopleSettingsRoute

/** The name of [personId] is also read by the view model. */
@Serializable
data class PersonRoute(val personId: Long)

@Serializable
internal data object PeopleScanRoute

@Serializable
internal data object SamePersonRoute

@Serializable
internal data object HiddenPeopleRoute

/**
 * The People pages.
 *
 * @param onOpen a photo on a person's page was tapped. The ids are that person, then the one chosen with "With X".
 * @param selectable puts the actions on selected photos around a page that lets people select them, with the page's
 * extra action first.
 */
fun NavGraphBuilder.peopleScreens(
    navController: NavHostController,
    onOpen: (MediaItem, personIds: List<Long>) -> Unit,
    selectable: @Composable (extra: ExtraAction?, content: @Composable (SelectionState) -> Unit) -> Unit,
) {
    fun go(route: Any) = navController.navigate(route) { launchSingleTop = true }
    fun back() {
        navController.popBackStack()
    }
    fun navigation() = PeopleNavigation(
        back = ::back,
        settings = { go(PeopleSettingsRoute) },
        person = { go(PersonRoute(it)) },
        progress = { go(PeopleScanRoute) },
        check = { go(SamePersonRoute) },
    )

    composable<PeopleRoute> {
        PeopleHomePage(hiltViewModel<PeopleViewModel>(), navigation())
    }
    composable<PeopleScanRoute> {
        PeopleScanPage(hiltViewModel<PeopleViewModel>(), navigation()) {
            navController.navigate(PeopleRoute) {
                popUpTo<PeopleRoute>()
                launchSingleTop = true
            }
        }
    }
    composable<SamePersonRoute> { entry ->
        SamePersonPage(hiltViewModel<PeopleViewModel>(peopleEntry(navController, entry)), ::back)
    }
    composable<PersonRoute> {
        val model = hiltViewModel<PersonViewModel>()
        val people = hiltViewModel<PeopleViewModel>()
        val state by people.state.collectAsStateWithLifecycle()
        val ui by model.ui.collectAsStateWithLifecycle()
        val name = ui.person?.name
        val label = if (name == null) {
            stringResource(R.string.people_not_unnamed)
        } else {
            stringResource(R.string.people_not, name)
        }
        val extra = remember(model, label) { ExtraAction(label, { items -> model.takeOut(items.map { it.id }.toSet()) }) }
        selectable(extra) { selection ->
            PersonPage(
                model,
                selection,
                soFar = (state as? FacesState.On)?.activity != FacesState.On.Activity.Done,
                onBack = ::back,
                onOpen = onOpen,
            )
        }
    }
    composable<PeopleSettingsRoute> {
        SettingsPage(
            hiltViewModel<PeopleSettingsViewModel>(),
            onBack = ::back,
            onTurnOn = { go(PeopleRoute) },
            onHidden = { go(HiddenPeopleRoute) },
            onProgress = { go(PeopleScanRoute) },
            // Back to where People was opened from.
            onTurnedOff = { if (!navController.popBackStack<PeopleRoute>(inclusive = true)) back() },
        )
    }
    composable<HiddenPeopleRoute> {
        HiddenPage(hiltViewModel<PeopleSettingsViewModel>(), ::back)
    }
}

/** "Same person?" shares the People page's memory of what was skipped. */
@Composable
private fun peopleEntry(navController: NavHostController, own: NavBackStackEntry): NavBackStackEntry =
    remember(own) { runCatching { navController.getBackStackEntry(PeopleRoute) }.getOrDefault(own) }
