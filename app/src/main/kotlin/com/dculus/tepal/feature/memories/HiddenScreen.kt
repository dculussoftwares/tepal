package com.dculus.tepal.feature.memories

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.dculus.tepal.R
import com.dculus.tepal.core.memories.HiddenStore
import com.dculus.tepal.core.memories.HiddenThing
import com.dculus.tepal.core.ui.DateLabels
import com.dculus.tepal.core.ui.SubPageHeader
import com.dculus.tepal.core.ui.TepalSizes
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
class HiddenViewModel @Inject constructor(private val store: HiddenStore) : ViewModel() {
    /** Null while it is being read. */
    val things = store.things.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun showAgain(thing: HiddenThing) {
        viewModelScope.launch { store.showAgain(thing) }
    }
}

@Composable
internal fun HiddenContent(
    things: List<HiddenThing>?,
    onBack: () -> Unit,
    onShowAgain: (HiddenThing) -> Unit,
    modifier: Modifier = Modifier,
) {
    val locale = LocalConfiguration.current.locales[0]
    Column(modifier.fillMaxSize()) {
        SubPageHeader(stringResource(R.string.memories_hidden), onBack)
        if (things == null) return@Column
        LazyColumn(
            Modifier
                .fillMaxSize()
                .padding(horizontal = TepalSizes.ScreenPadding),
        ) {
            if (things.isEmpty()) {
                item {
                    Text(
                        stringResource(R.string.memories_hidden_none),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = TepalSizes.Space16),
                    )
                }
            }
            items(things, key = { "${it.kind} ${it.key}" }) { thing ->
                val name = if (thing.kind == HiddenThing.Kind.Day) {
                    runCatching { DateLabels(locale).date(LocalDate.parse(thing.key)) }.getOrDefault(thing.key)
                } else {
                    thing.label
                }
                val kind = stringResource(
                    when (thing.kind) {
                        HiddenThing.Kind.Day -> R.string.memories_kind_day
                        HiddenThing.Kind.Person -> R.string.memories_kind_person
                        HiddenThing.Kind.Place -> R.string.memories_kind_place
                        HiddenThing.Kind.Album -> R.string.memories_kind_album
                    },
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(TepalSizes.Space12),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = TepalSizes.MinTouchTarget)
                        .padding(vertical = TepalSizes.Space8),
                ) {
                    Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}) {
                        Text(name, style = MaterialTheme.typography.titleMedium)
                        Text(
                            kind,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    val label = stringResource(R.string.memories_show_again_named, name)
                    TextButton(
                        onClick = { onShowAgain(thing) },
                        modifier = Modifier.heightIn(min = TepalSizes.MinTouchTarget)
                            .semantics { contentDescription = label },
                    ) {
                        Text(
                            stringResource(R.string.memories_show_again),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.secondary,
                        )
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
        }
    }
}

@Composable
internal fun HiddenScreen(onBack: () -> Unit, viewModel: HiddenViewModel) {
    val things by viewModel.things.collectAsStateWithLifecycle()
    HiddenContent(things, onBack, viewModel::showAgain)
}
