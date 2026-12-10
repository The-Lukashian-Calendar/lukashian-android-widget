package org.lukashian.calendarwidget.main.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import org.lukashian.calendarwidget.ACTION_TRIGGER_ALARM
import org.lukashian.calendarwidget.Logger
import org.lukashian.calendarwidget.data.saveAlarmEnabled

internal class AlarmReceiver : BroadcastReceiver() {
    private val logger = Logger(AlarmReceiver::class)

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_TRIGGER_ALARM -> {
                logger.info("Trigger Alarm received")
                context.saveAlarmEnabled(false)
                ContextCompat.startForegroundService(context, Intent(context, AlarmService::class.java))
            }
        }
    }
}
