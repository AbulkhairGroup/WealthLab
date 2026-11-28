@file:Suppress("unused", "UNUSED_PARAMETER")
package android.appwidget

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews

/** Home-screen widget host plumbing (M15). */
open class AppWidgetProvider : BroadcastReceiver() {
    open fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {}
    open fun onAppWidgetOptionsChanged(context: Context, appWidgetManager: AppWidgetManager, appWidgetId: Int, newOptions: Any) {}
    open fun onDeleted(context: Context, appWidgetIds: IntArray) {}
    open fun onEnabled(context: Context) {}
    open fun onDisabled(context: Context) {}
    open fun onRestored(context: Context, oldWidgetIds: IntArray, newWidgetIds: IntArray) {}
    override fun onReceive(context: Context, intent: Intent) {}
}

open class AppWidgetManager {
    companion object {
        @JvmStatic fun getInstance(context: Context): AppWidgetManager = AppWidgetManager()
        const val INVALID_APPWIDGET_ID = 0
    }
    fun updateAppWidget(appWidgetId: Int, views: RemoteViews) {}
    fun updateAppWidget(appWidgetIds: IntArray, views: RemoteViews) {}
    fun getAppWidgetIds(provider: android.content.ComponentName): IntArray = IntArray(0)
    fun getAppWidgetInfo(appWidgetId: Int): Any? = null
}
