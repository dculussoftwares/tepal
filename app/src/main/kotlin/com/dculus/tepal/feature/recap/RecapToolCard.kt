package com.dculus.tepal.feature.recap

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import coil3.compose.AsyncImage
import com.dculus.tepal.R
import com.dculus.tepal.core.data.SettingsStore
import com.dculus.tepal.core.media.MediaItem
import com.dculus.tepal.core.media.MediaRepository
import com.dculus.tepal.core.media.MediaState
import com.dculus.tepal.core.ui.TepalColors
import com.dculus.tepal.core.ui.TepalRecapSizes
import com.dculus.tepal.core.ui.TepalSizes
import com.dculus.tepal.core.ui.TepalToolSizes
import com.dculus.tepal.core.ui.thumbnailRequest
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.ZoneId
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

internal data class Offered(val year: Int, val picture: MediaItem?)

internal fun offered(counted: Counted): Offered? {
    val year = offeredYear(counted.years, counted.today) ?: return null
    return Offered(year, choose(counted.all.filter { it.date.year == year }, 1, emptyMap()).firstOrNull())
}

@HiltViewModel
internal class RecapCardViewModel @Inject constructor(repository: MediaRepository, settings: SettingsStore) : ViewModel() {
    /** Null while no year has enough photos. */
    val offered = combine(
        repository.library,
        settings.settings.filterNotNull().map { it.whatsAppInPhotos }.distinctUntilChanged(),
    ) { library, showWhatsApp ->
        (library as? MediaState.Ready)?.let {
            offered(count(it, showWhatsApp, ZoneId.systemDefault(), System.currentTimeMillis()))
        }
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), null)
}

/** The card for "Look back" on the Tools tab, or null when no year has enough photos. */
@Composable
fun recapToolCard(onOpen: () -> Unit): (@Composable () -> Unit)? {
    val offered by hiltViewModel<RecapCardViewModel>().offered.collectAsStateWithLifecycle()
    val shown = offered ?: return null
    return { RecapToolCard(shown, onOpen) }
}

@Composable
internal fun RecapToolCard(offered: Offered, onOpen: () -> Unit) {
    Surface(
        onClick = onOpen,
        shape = RoundedCornerShape(TepalToolSizes.CardRadius),
        color = TepalColors.ActionGreen,
        contentColor = TepalColors.OnDark,
        modifier = Modifier.semantics { role = Role.Button },
    ) {
        Box(Modifier.heightIn(min = TepalRecapSizes.ToolCardHeight), propagateMinConstraints = false) {
            offered.picture?.let {
                AsyncImage(
                    model = thumbnailRequest(LocalContext.current, it, TepalRecapSizes.TOOL_PICTURE_PIXELS),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.matchParentSize(),
                )
            }
            Column(
                Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color.Transparent, TepalRecapSizes.Shade)))
                    .padding(horizontal = TepalSizes.Space14)
                    .padding(top = TepalRecapSizes.ShadeTop, bottom = TepalSizes.Space12),
            ) {
                Text(
                    stringResource(R.string.recap_title, offered.year.toString()),
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(stringResource(R.string.recap_tool_hint), style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
