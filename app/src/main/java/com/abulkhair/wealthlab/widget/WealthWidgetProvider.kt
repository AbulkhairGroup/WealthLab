package com.abulkhair.wealthlab.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.RemoteViews
import com.abulkhair.wealthlab.MainActivity
import com.abulkhair.wealthlab.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Home-screen widget (M15, DB93–DB100): month summary (earned / living / net) + quick-add deep link.
 * It follows the active theme, respects the privacy eye, refreshes on data change (throttled by
 * WorkManager's own scheduling plus [WidgetRefresh.refreshAll]), and has a designed error state.
 */
class WealthWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        WidgetRefresh.refreshAll(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == WidgetRefresh.ACTION_REFRESH) WidgetRefresh.refreshAll(context)
    }
}

/** Broadcast entry point used by repositories after a write (throttled: at most one refresh in flight). */
class WidgetRefreshReceiver : android.content.BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        WidgetRefresh.refreshAll(context)
    }
}

object WidgetRefresh {

    const val ACTION_REFRESH = "com.abulkhair.wealthlab.ACTION_WIDGET_REFRESH"
    private const val PREFS = "wealthlab_widget"
    private const val KEY_LAST_REFRESH = "lastRefresh"
    private const val THROTTLE_MS = 5_000L

    /** Ask the system to redraw every widget instance (cheap, throttled, safe to call anywhere). */
    fun request(context: Context) {
        val intent = Intent(context, WidgetRefreshReceiver::class.java).setAction(ACTION_REFRESH)
        context.sendBroadcast(intent)
    }

    fun refreshAll(context: Context) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        if (now - prefs.getLong(KEY_LAST_REFRESH, 0) < THROTTLE_MS) return
        prefs.edit().putLong(KEY_LAST_REFRESH, now).apply()

        val manager = AppWidgetManager.getInstance(context)
        val ids = manager.getAppWidgetIds(ComponentName(context, WealthWidgetProvider::class.java))
        if (ids.isEmpty()) return

        val app = context.applicationContext as com.abulkhair.wealthlab.WealthLabApp
        val scope = CoroutineScope(Dispatchers.IO)
        scope.launch {
            runCatching {
                val container = app.container
                val prefsFlow = container.prefs.flow.first()
                val profileId = prefsFlow.activeProfileId
                if (profileId == 0L) {
                    ids.forEach { manager.updateAppWidget(it, errorView(context)) }
                    return@launch
                }
                container.accounting.setBaseCurrency(profileId, prefsFlow.baseCurrency)
                val insights = com.abulkhair.wealthlab.domain.engine.InsightsEngine(
                    container.store, container.accounting, prefsFlow.baseCurrency
                )
                val snap = insights.snapshot(profileId, container.goldPrices())
                val spec = com.abulkhair.wealthlab.ui.theme.ThemeCatalogue.byId(prefsFlow.themeId)
                fun money(v: Long): String =
                    if (prefsFlow.hideAmounts) "•••"
                    else com.abulkhair.wealthlab.core.money.Money.format(v, prefsFlow.baseCurrency, prefsFlow.easternDigits, prefsFlow.isArabic)
                val views = RemoteViews(context.packageName, R.layout.widget_wealthlab).apply {
                    setTextViewText(R.id.widget_title, if (prefsFlow.isArabic) "مصنع الثروة" else "WealthLab")
                    setTextViewText(R.id.widget_earned_label, if (prefsFlow.isArabic) "القبض" else "Earned")
                    setTextViewText(R.id.widget_spent_label, if (prefsFlow.isArabic) "المصروف" else "Spent")
                    setTextViewText(R.id.widget_net_label, if (prefsFlow.isArabic) "الصافي" else "Net")
                    setTextViewText(R.id.widget_earned, money(snap.month.earnedIncomeMinor))
                    setTextViewText(R.id.widget_spent, money(snap.month.livingExpenseMinor))
                    setTextViewText(R.id.widget_net, money(snap.month.netCashflowMinor))
                    setInt(R.id.widget_root, "setBackgroundColor", spec.background.toInt())
                    setTextViewTextSize(R.id.widget_title, android.util.TypedValue.COMPLEX_UNIT_SP, 13f)
                    setOnClickPendingIntent(R.id.widget_root, activityIntent(context, "home"))
                    setOnClickPendingIntent(R.id.widget_add, activityIntent(context, "add/expense"))
                    setOnClickPendingIntent(R.id.widget_earned, activityIntent(context, "details/profile/$profileId"))
                }
                ids.forEach { manager.updateAppWidget(it, views) }
            }.onFailure {
                ids.forEach { manager.updateAppWidget(it, errorView(context)) }
            }
        }
    }

    private fun activityIntent(context: Context, route: String): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            data = Uri.parse("wealthlab://$route")
        }
        return PendingIntent.getActivity(context, route.hashCode(), intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    /** DB99: a designed error state with retry. */
    private fun errorView(context: Context): RemoteViews =
        RemoteViews(context.packageName, R.layout.widget_wealthlab).apply {
            setTextViewText(R.id.widget_title, "WealthLab")
            setTextViewText(R.id.widget_earned_label, "—")
            setTextViewText(R.id.widget_spent_label, "—")
            setTextViewText(R.id.widget_net_label, "—")
            setTextViewText(R.id.widget_net, context.getString(R.string.widget_retry))
            setOnClickPendingIntent(R.id.widget_add, activityIntent(context, "home"))
        }
}
