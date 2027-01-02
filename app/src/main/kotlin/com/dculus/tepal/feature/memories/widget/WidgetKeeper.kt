package com.dculus.tepal.feature.memories.widget

import android.content.Context
import com.dculus.tepal.core.data.SettingsStore
import com.dculus.tepal.core.media.AppVisibility
import com.dculus.tepal.core.memories.HiddenStore
import dagger.Lazy
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.launch

/**
 * Keeps the widgets right while the app runs: on coming to the front and leaving it, and at once when something is
 * hidden or the theme changes. Does nothing on a phone without a widget.
 */
@Singleton
class WidgetKeeper internal constructor(
    private val visibility: AppVisibility,
    private val hidden: Lazy<HiddenStore>,
    private val settings: Lazy<SettingsStore>,
    private val hasWidgets: () -> Boolean,
    private val update: suspend () -> Unit,
    private val keepDaily: () -> Unit,
    private val dispatcher: CoroutineDispatcher,
) {
    @Inject constructor(
        @ApplicationContext context: Context,
        visibility: AppVisibility,
        hidden: Lazy<HiddenStore>,
        settings: Lazy<SettingsStore>,
        updater: Lazy<WidgetUpdater>,
    ) : this(
        visibility,
        hidden,
        settings,
        hasWidgets = { !context.widgetIds().isEmpty },
        update = { updater.get().update() },
        keepDaily = { WidgetWork.keep(context) },
        dispatcher = Dispatchers.Default,
    )

    fun start() {
        CoroutineScope(SupervisorJob() + dispatcher).launch {
            merge(
                // The first value of each is how things already are.
                visibility.visible.drop(1),
                hidden.get().things.drop(1),
                settings.get().settings.filterNotNull().map { it.theme to it.whatsAppInPhotos }
                    .distinctUntilChanged().drop(1),
            ).collect {
                if (!hasWidgets()) return@collect
                keepDaily()
                update()
            }
        }
    }
}
