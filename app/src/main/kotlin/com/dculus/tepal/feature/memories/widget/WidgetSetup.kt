package com.dculus.tepal.feature.memories.widget

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.dculus.tepal.R
import com.dculus.tepal.core.data.SettingsStore
import com.dculus.tepal.core.media.Album
import com.dculus.tepal.core.media.AlbumKey
import com.dculus.tepal.core.media.MediaRepository
import com.dculus.tepal.core.media.PhotoAccess
import com.dculus.tepal.core.ui.PillButton
import com.dculus.tepal.core.ui.PillButtonColors
import com.dculus.tepal.core.ui.SideBySide
import com.dculus.tepal.core.ui.TepalSizes
import com.dculus.tepal.core.ui.TepalTheme
import com.dculus.tepal.core.ui.look
import com.dculus.tepal.core.ui.setThemeBarIcons
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
class WidgetSetupViewModel @Inject constructor(
    media: MediaRepository,
    settings: SettingsStore,
    private val updater: WidgetUpdater,
) : ViewModel() {
    val access = media.access
    val settings = settings.settings

    /** Albums with a photo in them. */
    val albums = media.albums.map { albums -> albums.filter { it.cover != null } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun draw() {
        viewModelScope.launch { updater.update() }
    }
}

/** What Android shows before a widget is put on the home screen. */
@AndroidEntryPoint
class WidgetSetupActivity : ComponentActivity() {
    @Inject lateinit var store: WidgetStore

    @Inject lateinit var updater: WidgetUpdater

    private val model: WidgetSetupViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        val result = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
        // Leaving without adding takes the widget away again.
        setResult(Activity.RESULT_CANCELED, result)
        val ids = widgetIds()
        val isAlbum = id in ids.albums
        if (!isAlbum && id !in ids.memories) {
            finish()
            return
        }
        setContent {
            val saved by model.settings.collectAsStateWithLifecycle()
            val theme = saved?.theme ?: return@setContent
            val access by model.access.collectAsStateWithLifecycle()
            val albums by model.albums.collectAsStateWithLifecycle()
            val look = theme.look()
            window.setThemeBarIcons(dark = !look.isDark)
            TepalTheme(look) {
                SetupContent(
                    isAlbum = isAlbum,
                    hasAccess = access != PhotoAccess.None,
                    albums = albums,
                    chosen = store.album(id),
                    onCancel = ::finish,
                    onAdd = { album ->
                        if (album != null) store.setAlbum(id, album)
                        WidgetWork.ask(applicationContext)
                        model.draw()
                        setResult(Activity.RESULT_OK, result)
                        finish()
                    },
                )
            }
        }
    }
}

@Composable
internal fun SetupContent(
    isAlbum: Boolean,
    hasAccess: Boolean,
    albums: List<Album>,
    chosen: AlbumKey?,
    onCancel: () -> Unit,
    onAdd: (AlbumKey?) -> Unit,
) {
    // Saved as two words: the key itself cannot be.
    var volume by rememberSaveable { mutableStateOf(chosen?.volume) }
    var path by rememberSaveable { mutableStateOf(chosen?.relativePath) }
    val album = albums.firstOrNull { it.key.volume == volume && it.key.relativePath == path }?.key
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.safeDrawingPadding().padding(TepalSizes.ScreenPadding),
        ) {
            LazyColumn(Modifier.weight(1f).widthIn(max = TepalSizes.ContentMaxWidth)) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(TepalSizes.Space12)) {
                        Text(
                            stringResource(R.string.widget_setup_title),
                            style = MaterialTheme.typography.headlineMedium,
                            modifier = Modifier.semantics { heading() },
                        )
                        Text(stringResource(R.string.widget_setup_warning), style = MaterialTheme.typography.titleMedium)
                        val about = when {
                            !hasAccess -> R.string.widget_setup_no_access
                            !isAlbum -> R.string.widget_setup_memories
                            albums.isEmpty() -> R.string.widget_setup_no_albums
                            else -> R.string.widget_setup_album
                        }
                        Text(stringResource(about), style = MaterialTheme.typography.bodyLarge)
                    }
                }
                if (isAlbum && hasAccess) {
                    items(albums, key = { "${it.key.volume}/${it.key.relativePath}" }) {
                        AlbumChoiceRow(it, it.key == album) {
                            volume = it.key.volume
                            path = it.key.relativePath
                        }
                    }
                }
            }
            SideBySide(Modifier.fillMaxWidth().padding(top = TepalSizes.Space12)) {
                PillButton(
                    stringResource(R.string.widget_setup_cancel),
                    onCancel,
                    colors = PillButtonColors.soft(),
                )
                PillButton(
                    stringResource(R.string.widget_setup_add),
                    { onAdd(album) },
                    enabled = hasAccess && (!isAlbum || album != null),
                )
            }
        }
    }
}

@Composable
private fun AlbumChoiceRow(album: Album, selected: Boolean, onSelect: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(TepalSizes.Space12),
        modifier = Modifier
            .fillMaxWidth()
            .selectable(selected, role = Role.RadioButton, onClick = onSelect)
            .heightIn(min = TepalSizes.MinTouchTarget)
            .padding(vertical = TepalSizes.Space8),
    ) {
        RadioButton(selected, onClick = null)
        Text(album.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
    }
}
