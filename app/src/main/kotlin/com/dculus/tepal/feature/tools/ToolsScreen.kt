package com.dculus.tepal.feature.tools

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dculus.tepal.R
import com.dculus.tepal.core.media.MediaRepository
import com.dculus.tepal.core.media.PhotoAccess
import com.dculus.tepal.core.ui.MessageCard
import com.dculus.tepal.core.ui.PillButton
import com.dculus.tepal.core.ui.ScreenTitle
import com.dculus.tepal.core.ui.SettingsButton
import com.dculus.tepal.core.ui.TepalRadii
import com.dculus.tepal.core.ui.TepalSizes
import com.dculus.tepal.core.ui.TepalToolSizes
import com.dculus.tepal.core.ui.openAppSettings
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

/**
 * What the Tools tab shows. Each tool is another feature's, so the app's navigation fills this in. A tool that is not
 * built is left out, and a part without tools has no title.
 */
class Tools(
    /** The large card at the top. */
    val hero: (@Composable () -> Unit)? = null,
    /** Two beside each other under "Change a photo". */
    val change: List<ToolCard> = emptyList(),
    /** Two beside each other under "Look back". Each draws nothing wider than its space. */
    val lookBack: List<@Composable () -> Unit> = emptyList(),
    /** Lines made with `ToolRow`, under "More tools". */
    val more: List<@Composable () -> Unit> = emptyList(),
)

/** A tool shown by a picture of what it does. The picture is decoration: the words say it all. */
class ToolCard(val title: String, val hint: String, val onOpen: () -> Unit, val picture: @Composable () -> Unit)

@HiltViewModel
class ToolsViewModel @Inject constructor(repository: MediaRepository) : ViewModel() {
    val access = repository.access
}

@Composable
fun ToolsScreen(
    tools: Tools,
    onSettings: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ToolsViewModel = hiltViewModel(),
) {
    val access by viewModel.access.collectAsStateWithLifecycle()
    ToolsContent(tools, access != PhotoAccess.None, onSettings, modifier)
}

@Composable
internal fun ToolsContent(tools: Tools, hasAccess: Boolean, onSettings: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    Column(modifier.fillMaxSize()) {
        ScreenTitle(stringResource(R.string.tab_tools)) { SettingsButton(onSettings) }
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = TepalSizes.ScreenPadding)
                .padding(top = TepalSizes.Space8, bottom = TepalSizes.Space16),
        ) {
            if (!hasAccess) {
                MessageCard(
                    R.drawable.ic_lock,
                    stringResource(R.string.photos_no_access_title),
                    stringResource(R.string.photos_no_access_ask),
                ) {
                    PillButton(stringResource(R.string.photos_open_settings), context::openAppSettings, Modifier.fillMaxWidth())
                }
                return@Column
            }
            tools.hero?.invoke()
            if (tools.change.isNotEmpty()) {
                Title(stringResource(R.string.tools_change))
                Pairs(tools.change.map { card -> { ToolPicture(card) } })
            }
            if (tools.lookBack.isNotEmpty()) {
                Title(stringResource(R.string.tools_look_back))
                Pairs(tools.lookBack)
            }
            if (tools.more.isNotEmpty()) {
                Title(stringResource(R.string.tools_more))
                MoreTools(tools.more)
            }
            Text(
                stringResource(R.string.tools_promise),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = TepalSizes.Space8)
                    .padding(top = TepalSizes.Space14),
            )
        }
    }
}

@Composable
private fun Title(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier
            .padding(top = TepalToolSizes.TitleTop, bottom = TepalSizes.Space8)
            .semantics { heading() },
    )
}

private const val ONE_COLUMN_FONT = 1.5f

/** Two in a row and equally high, or one below the other with very large text. One without a partner gets the row. */
@Composable
private fun Pairs(cards: List<@Composable () -> Unit>) {
    val across = if (LocalDensity.current.fontScale >= ONE_COLUMN_FONT) 1 else 2
    Column(verticalArrangement = Arrangement.spacedBy(TepalSizes.Space10)) {
        cards.chunked(across).forEach { row ->
            Row(
                horizontalArrangement = Arrangement.spacedBy(TepalSizes.Space10),
                modifier = Modifier.height(IntrinsicSize.Max),
            ) {
                row.forEach { card ->
                    Box(Modifier.weight(1f).fillMaxHeight(), propagateMinConstraints = true) { card() }
                }
            }
        }
    }
}

@Composable
private fun ToolPicture(card: ToolCard) {
    Surface(
        onClick = card.onOpen,
        shape = RoundedCornerShape(TepalToolSizes.CardRadius),
        color = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.semantics { role = Role.Button },
    ) {
        Column(Modifier.padding(TepalSizes.Space8)) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(TepalToolSizes.PictureHeight)
                    .clip(RoundedCornerShape(TepalToolSizes.PictureRadius)),
                propagateMinConstraints = true,
            ) { card.picture() }
            Text(
                card.title,
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier
                    .padding(horizontal = TepalToolSizes.CardTextInset)
                    .padding(top = TepalSizes.Space8),
            )
            Text(
                card.hint,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .padding(horizontal = TepalToolSizes.CardTextInset)
                    .padding(bottom = TepalSizes.Space4),
            )
        }
    }
}

@Composable
private fun MoreTools(rows: List<@Composable () -> Unit>) {
    Surface(
        shape = RoundedCornerShape(TepalRadii.Card),
        color = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(horizontal = TepalToolSizes.ListPadding, vertical = TepalSizes.Space4)) {
            rows.forEachIndexed { i, row ->
                row()
                if (i != rows.lastIndex) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
        }
    }
}
