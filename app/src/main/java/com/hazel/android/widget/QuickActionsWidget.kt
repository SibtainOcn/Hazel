package com.hazel.android.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.util.Log
import android.widget.RemoteViews
import com.hazel.android.HazelActivity
import com.hazel.android.R

/** Home-screen widget: Paste a copied link, or open Downloads. */
class QuickActionsWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) =
        WidgetActions.update(context, manager, ids, R.layout.widget_quick_actions) { views ->
            views.setOnClickPendingIntent(
                R.id.action_paste,
                PendingIntent.getActivity(
                    context, 5001, WidgetClipActivity.intent(context),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            )
            views.setOnClickPendingIntent(R.id.action_history, WidgetActions.openApp(context, "history", 5004))
        }
}

/** Home-screen widget: open the Trimmer or the Converter. */
class ToolsWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) =
        WidgetActions.update(context, manager, ids, R.layout.widget_tools) { views ->
            views.setOnClickPendingIntent(R.id.action_trimmer, WidgetActions.openApp(context, "trimmer", 5006))
            views.setOnClickPendingIntent(R.id.action_converter, WidgetActions.openApp(context, "converter", 5005))
        }
}

internal object WidgetActions {
    fun update(context: Context, manager: AppWidgetManager, ids: IntArray, layout: Int, bind: (RemoteViews) -> Unit) {
        runCatching {
            val views = RemoteViews(context.packageName, layout).also(bind)
            ids.forEach { manager.updateAppWidget(it, views) }
        }.onFailure { Log.w("Hazel", "Widget update failed", it) }
    }

    fun openApp(context: Context, route: String, requestCode: Int): PendingIntent =
        PendingIntent.getActivity(
            context, requestCode,
            Intent(context, HazelActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .putExtra(HazelActivity.EXTRA_NAVIGATE_TO, route),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
}
