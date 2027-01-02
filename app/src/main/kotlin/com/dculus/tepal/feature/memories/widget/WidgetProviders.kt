package com.dculus.tepal.feature.memories.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.os.Bundle
import dagger.hilt.android.EntryPointAccessors

/** What both widgets do: ask for a new picture, and stop all work once the last widget is gone. */
abstract class PhotoWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        if (appWidgetIds.isNotEmpty()) WidgetWork.ask(context)
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle,
    ) = WidgetWork.ask(context)

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        EntryPointAccessors.fromApplication(context.applicationContext, WidgetEntryPoint::class.java)
            .widgetStore()
            .forget(appWidgetIds)
    }

    /** Android calls this when the last widget of one kind is removed; the other kind may still be there. */
    override fun onDisabled(context: Context) {
        if (context.widgetIds().isEmpty) WidgetWork.cancel(context)
    }
}

class OnThisDayWidget : PhotoWidget()

class AlbumWidget : PhotoWidget()
