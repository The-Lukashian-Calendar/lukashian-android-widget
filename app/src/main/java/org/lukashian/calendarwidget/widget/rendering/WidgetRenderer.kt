package org.lukashian.calendarwidget.widget.rendering

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.Context
import android.widget.RemoteViews
import org.lukashian.calendarwidget.ACTION_WIDGET_GLOBAL_TAP
import org.lukashian.calendarwidget.Logger
import org.lukashian.calendarwidget.R
import org.lukashian.calendarwidget.data.loadCalendarInfo
import org.lukashian.calendarwidget.data.loadIndicator
import org.lukashian.calendarwidget.data.loadInstance
import org.lukashian.calendarwidget.data.scheduleCalendarInfoUpdate
import org.lukashian.calendarwidget.pi
import org.lukashian.calendarwidget.renderBeeps
import org.lukashian.calendarwidget.widget.LukashianWidget

private val logger = Logger(WidgetRenderer::class)
internal class WidgetRenderer

@SuppressLint("DefaultLocale")
internal fun renderAppWidget(
    context: Context,
    appWidgetManager: AppWidgetManager,
    appWidgetId: Int
) {
    logger.info("Rendering Widget $appWidgetId")

    val instance = context.loadInstance(appWidgetId)
    val indicator = context.loadIndicator(appWidgetId)
    val info = context.loadCalendarInfo(instance)

    // Construct the RemoteViews object
    val views = RemoteViews(context.packageName, R.layout.lukashian_widget)

    val now = info?.now()
    if (now == null) {
        scheduleCalendarInfoUpdate(context)
        views.setTextViewText(R.id.beeps_text, context.getString(R.string.loading))
        views.setTextViewText(R.id.day_year_text, "")
    } else {
        val beepsString = renderBeeps(now.beeps)
        val dayYearString = "${now.day} - ${now.year}"
        val instanceString = if (indicator) "  (${instance.name.lowercase().replaceFirstChar { it.titlecase() }})" else ""

        views.setTextViewText(R.id.beeps_text, beepsString)
        views.setTextViewText(R.id.day_year_text, dayYearString + instanceString)

        val clickPI = pi(PendingIntent::getBroadcast, context,
            iReceiverClass = LukashianWidget::class.java,
            iAction = ACTION_WIDGET_GLOBAL_TAP,
            piRequestCode = appWidgetId
        )
        views.setOnClickPendingIntent(R.id.widget_root, clickPI)
    }

    // Instruct the widget manager to update the widget
    appWidgetManager.updateAppWidget(appWidgetId, views)
}
