package com.lifepilot.feature.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context

/**
 * Asks the Home screen app to add the Today widget. Android shows its own "Add to Home screen"
 * dialog; nothing is added without the user's tap. Some Home screen apps do not support this.
 */
object TodayWidgetPin {

    fun isSupported(context: Context): Boolean =
        context.getSystemService(AppWidgetManager::class.java)?.isRequestPinAppWidgetSupported == true

    fun request(context: Context): Boolean {
        val manager = context.getSystemService(AppWidgetManager::class.java) ?: return false
        if (!manager.isRequestPinAppWidgetSupported) return false
        return manager.requestPinAppWidget(ComponentName(context, TodayWidgetReceiver::class.java), null, null)
    }
}
