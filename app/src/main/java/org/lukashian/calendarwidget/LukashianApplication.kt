package org.lukashian.calendarwidget

import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.Intent.ACTION_BOOT_COMPLETED
import android.content.Intent.ACTION_SCREEN_ON
import android.content.IntentFilter
import androidx.core.content.ContextCompat
import org.lukashian.calendarwidget.data.loadAlarmEnabled
import org.lukashian.calendarwidget.data.saveAlarmEnabled
import org.lukashian.calendarwidget.data.scheduleCalendarInfoUpdate
import org.lukashian.calendarwidget.main.alarm.scheduleAlarm
import org.lukashian.calendarwidget.widget.rendering.updateAllWidgets

class LukashianApplication : Application() {
    private val logger = Logger(LukashianApplication::class)

    override fun onCreate() {
        super.onCreate()
        logger.info("Application Created")

        scheduleCalendarInfoUpdate(applicationContext)

        val filter = IntentFilter().apply {
            addAction(ACTION_SCREEN_ON)
        }

        ContextCompat.registerReceiver(
            applicationContext,
            ScreenReceiver(),
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
    }
}

internal class ScreenReceiver : BroadcastReceiver() {
    private val logger = Logger(ScreenReceiver::class)

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_SCREEN_ON -> {
                logger.info("Screen On received")
                updateAllWidgets(context)
            }
        }
    }
}

internal class BootReceiver : BroadcastReceiver() {
    private val logger = Logger(BootReceiver::class)

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_BOOT_COMPLETED -> {
                logger.info("Boot Completed received")
                val alarmEnabled = context.loadAlarmEnabled()
                if (alarmEnabled) {
                    val scheduled = scheduleAlarm(context)
                    if (!scheduled) {
                        scheduleCalendarInfoUpdate(context)
                        context.saveAlarmEnabled(false)
                    }
                }
            }
        }
    }
}
