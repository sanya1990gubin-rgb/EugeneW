package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.widget.RemoteViews
import com.example.MainActivity
import com.example.R
import com.example.core.model.ThemeMode

/**
 * Виджет рабочего стола, один-в-один повторяющий полосу поиска EugeneW brauzer.
 * Поддерживает светлую/тёмную/системную тему и режим для слабых устройств (без полупрозрачности).
 */
class SearchBarWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        val views = buildRemoteViews(context)
        appWidgetIds.forEach { appWidgetId ->
            appWidgetManager.updateAppWidget(appWidgetId, views)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == Intent.ACTION_CONFIGURATION_CHANGED) {
            updateAllWidgets(context)
        }
    }

    companion object {
        const val ACTION_OPEN_SEARCH = "com.example.action.OPEN_SEARCH"
        const val ACTION_OPEN_BOOKMARKS = "com.example.action.OPEN_BOOKMARKS"

        private const val PREFS_NAME = "eugenew_browser_prefs"
        private const val KEY_THEME = "theme_mode"
        private const val KEY_LOW_END_MODE = "low_end_mode"

        private const val LIGHT_ICON_COLOR = 0xFF63636B.toInt()
        private const val LIGHT_PLACEHOLDER_COLOR = 0xB863636B.toInt()
        private const val DARK_ICON_COLOR = 0xFF9A9AA3.toInt()
        private const val DARK_PLACEHOLDER_COLOR = 0xB89A9AA3.toInt()

        fun updateAllWidgets(context: Context) {
            val appWidgetManager = AppWidgetManager.getInstance(context)
            val component = ComponentName(context, SearchBarWidgetProvider::class.java)
            val ids = appWidgetManager.getAppWidgetIds(component)
            if (ids.isEmpty()) return
            val views = buildRemoteViews(context)
            ids.forEach { id ->
                appWidgetManager.updateAppWidget(id, views)
            }
        }

        private fun buildRemoteViews(context: Context): RemoteViews {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val themeMode = ThemeMode.fromStorage(prefs.getString(KEY_THEME, null))
            val lowEndMode = prefs.getBoolean(KEY_LOW_END_MODE, false)

            val systemDark = (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                Configuration.UI_MODE_NIGHT_YES
            val isDark = when (themeMode) {
                ThemeMode.SYSTEM -> systemDark
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }

            val backgroundRes = when {
                isDark && lowEndMode -> R.drawable.widget_search_pill_dark_solid
                isDark -> R.drawable.widget_search_pill_dark
                lowEndMode -> R.drawable.widget_search_pill_light_solid
                else -> R.drawable.widget_search_pill_light
            }

            val iconColor = if (isDark) DARK_ICON_COLOR else LIGHT_ICON_COLOR
            val placeholderColor = if (isDark) DARK_PLACEHOLDER_COLOR else LIGHT_PLACEHOLDER_COLOR

            val views = RemoteViews(context.packageName, R.layout.widget_search_bar)
            views.setInt(R.id.widget_search_pill, "setBackgroundResource", backgroundRes)
            views.setInt(R.id.widget_search_icon, "setColorFilter", iconColor)
            views.setInt(R.id.widget_bookmark_button, "setColorFilter", iconColor)
            views.setTextColor(R.id.widget_search_placeholder, placeholderColor)

            // Нажатие на полосу поиска — сразу открывает панель поиска с клавиатурой
            val searchIntent = Intent(context, MainActivity::class.java).apply {
                action = ACTION_OPEN_SEARCH
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val searchPendingIntent = PendingIntent.getActivity(
                context,
                1001,
                searchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            views.setOnClickPendingIntent(R.id.widget_search_pill, searchPendingIntent)

            // Нажатие на кнопку избранного — сразу открывает закладки
            val bookmarksIntent = Intent(context, MainActivity::class.java).apply {
                action = ACTION_OPEN_BOOKMARKS
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val bookmarksPendingIntent = PendingIntent.getActivity(
                context,
                1002,
                bookmarksIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            views.setOnClickPendingIntent(R.id.widget_bookmark_button, bookmarksPendingIntent)

            return views
        }
    }
}
