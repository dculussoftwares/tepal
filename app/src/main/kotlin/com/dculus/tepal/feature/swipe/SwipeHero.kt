package com.dculus.tepal.feature.swipe

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.dculus.tepal.R
import com.dculus.tepal.core.data.SwipeChoiceDao
import com.dculus.tepal.core.media.MediaItem
import com.dculus.tepal.core.media.MediaRepository
import com.dculus.tepal.core.media.MediaState
import com.dculus.tepal.core.ui.LocalTepalPalette
import com.dculus.tepal.core.ui.MediaThumbnail
import com.dculus.tepal.core.ui.PillButton
import com.dculus.tepal.core.ui.PillButtonColors
import com.dculus.tepal.core.ui.TepalRadii
import com.dculus.tepal.core.ui.TepalSizes
import com.dculus.tepal.core.ui.TepalSwipeSizes
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.ZoneId
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

private const val PICTURES = 3

internal sealed interface HeroState {
    /** Loading, no access or no photos: there is no card. */
    data object None : HeroState

    data object AllDone : HeroState

    data class Month(val key: PileKey, val count: Int, val pictures: List<MediaItem>) : HeroState
}

@HiltViewModel
internal class SwipeHeroViewModel(
    repository: MediaRepository,
    dao: SwipeChoiceDao,
    work: CoroutineDispatcher,
    zone: () -> ZoneId,
) : ViewModel() {
    @Inject constructor(repository: MediaRepository, dao: SwipeChoiceDao) :
        this(repository, dao, Dispatchers.Default, ZoneId::systemDefault)

    private val library = repository.library.map { media ->
        (media as? MediaState.Ready)?.items?.let { it to entriesOf(it) }
    }

    val state = combine(library, dao.choices().catch { emit(emptyList()) }) { library, choices ->
        val (items, entries) = library ?: return@combine HeroState.None
        if (entries.isEmpty()) return@combine HeroState.None
        val pile = heroPile(pilesOf(entries, choices.associateBy { it.id }, zone()))
            ?: return@combine HeroState.AllDone
        val wanted = pile.undecided.take(PICTURES)
        val found = items.filter { it.id in wanted }.associateBy { it.id }
        HeroState.Month(pile.key, pile.undecided.size, wanted.mapNotNull(found::get))
    }.flowOn(work).stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MILLIS), HeroState.None)

    private companion object {
        const val STOP_MILLIS = 5_000L
    }
}

/** The large card on Tools. @param onOpen opens Swipe to clean, on a pile's cards or, with null, on the list. */
@Composable
fun SwipeHeroCard(onOpen: (pile: String?) -> Unit) {
    val viewModel = hiltViewModel<SwipeHeroViewModel>()
    val state by viewModel.state.collectAsStateWithLifecycle()
    HeroCard(state, onOpen)
}

@Composable
internal fun HeroCard(state: HeroState, onOpen: (pile: String?) -> Unit) {
    if (state == HeroState.None) return
    val palette = LocalTepalPalette.current
    val month = state as? HeroState.Month
    // Very large words need the whole width.
    val stack = month != null && LocalDensity.current.fontScale < TepalSwipeSizes.HIDE_STACK_AT_FONT_SCALE
    Surface(
        onClick = { onOpen(null) },
        shape = RoundedCornerShape(TepalRadii.Hero),
        color = palette.hero,
        contentColor = palette.onHero,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .heightIn(min = if (month != null) TepalSwipeSizes.HeroHeight else TepalSizes.MinTouchTarget)
                .padding(TepalSizes.Space20),
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(R.string.swipe_title),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.semantics { heading() },
                )
                if (month == null) {
                    Text(stringResource(R.string.swipe_hero_all_done), style = MaterialTheme.typography.titleMedium)
                    Text(
                        stringResource(R.string.swipe_hero_all_done_hint),
                        style = MaterialTheme.typography.bodySmall,
                    )
                } else {
                    Text(
                        String.format(LocalConfiguration.current.locales[0], "%,d", month.count),
                        style = MaterialTheme.typography.displaySmall,
                    )
                    Text(
                        stringResource(R.string.swipe_hero_in, shortPileName(month.key)),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    PillButton(
                        stringResource(R.string.swipe_hero_start),
                        { onOpen(month.key.text) },
                        Modifier.padding(top = TepalSizes.Space12),
                        colors = PillButtonColors.onHero(),
                    )
                }
            }
            if (stack) Stack(month!!.pictures)
        }
    }
}

/** Up to three pictures, fanned out. The middle one is on top. */
@Composable
private fun Stack(pictures: List<MediaItem>) {
    Box(
        Modifier
            .size(TepalSwipeSizes.HeroStackWidth, TepalSwipeSizes.HeroStackHeight)
            .clearAndSetSemantics {},
    ) {
        val shape = RoundedCornerShape(TepalSwipeSizes.HeroPictureRadius)
        // Left, right, then the middle over both.
        listOf(1 to 0, 2 to 2, 0 to 1).forEach { (picture, place) ->
            val item = pictures.getOrNull(picture) ?: return@forEach
            MediaThumbnail(
                item,
                Modifier
                    .offset(
                        x = TepalSwipeSizes.HeroPictureStep * place,
                        y = if (place == 1) 0.dp else TepalSwipeSizes.HeroPictureDrop,
                    )
                    .rotate((place - 1) * TepalSwipeSizes.HERO_PICTURE_TILT)
                    .size(TepalSwipeSizes.HeroPictureWidth, TepalSwipeSizes.HeroPictureHeight)
                    .shadow(TepalSizes.Space4, shape)
                    .clip(shape),
            )
        }
    }
}
