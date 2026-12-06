package org.lukashian.calendarwidget.main.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Context.ALARM_SERVICE
import org.lukashian.calendarwidget.ACTION_TRIGGER_ALARM
import org.lukashian.calendarwidget.Logger
import org.lukashian.calendarwidget.REQUEST_CODE_SHOW_MAIN_ACTIVITY
import org.lukashian.calendarwidget.REQUEST_CODE_TRIGGER_ALARM
import org.lukashian.calendarwidget.data.loadAlarmBeeps
import org.lukashian.calendarwidget.data.loadAlarmInstance
import org.lukashian.calendarwidget.data.loadCalendarInfo
import org.lukashian.calendarwidget.main.MainActivity
import org.lukashian.calendarwidget.model.NUMBER_OF_OFFSETS
import org.lukashian.calendarwidget.pi
import java.time.Instant

private val logger = Logger(AlarmScheduler::class)
internal class AlarmScheduler

internal fun alarmTriggerPI(context: Context) = pi(PendingIntent::getBroadcast, context,
    iReceiverClass = AlarmReceiver::class.java,
    iAction = ACTION_TRIGGER_ALARM,
    piRequestCode = REQUEST_CODE_TRIGGER_ALARM
)

internal fun scheduleAlarm(context: Context): Boolean {
    val beeps = context.loadAlarmBeeps()
    val instance = context.loadAlarmInstance()

    val info = context.loadCalendarInfo(instance)
    val now = info?.now()?.takeIf { beeps > it.beeps || it.dayIndex < NUMBER_OF_OFFSETS - 1 } ?: return false

    val dayIndex = if (beeps > now.beeps) now.dayIndex else (now.dayIndex + 1)
    val endOfPreviousDay = info.endOfPreviousDay(dayIndex)
    val startOfDay = info.startOfDay(dayIndex)
    val endOfDay = info.endOfDay(dayIndex)
    val totalSecondsOfDay = endOfDay - endOfPreviousDay
    val proportionPassed = beeps.toDouble() / 10000.toDouble()
    val passedSecondsOfDay = totalSecondsOfDay * proportionPassed
    val alarmTime = startOfDay + passedSecondsOfDay //Use startOfDay, because the alarm triggers when the specified second starts, not counting the second itself
    val alarmTimeMillis = (alarmTime * 1000).toLong()

    val showPI = pi(PendingIntent::getActivity, context,
        iReceiverClass = MainActivity::class.java,
        piRequestCode = REQUEST_CODE_SHOW_MAIN_ACTIVITY
    )

    logger.info("Scheduling Alarm for ${Instant.ofEpochMilli(alarmTimeMillis)}")
    val alarmManager = context.getSystemService(ALARM_SERVICE) as AlarmManager
    val alarmInfo = AlarmManager.AlarmClockInfo(alarmTimeMillis, showPI)
    alarmManager.setAlarmClock(alarmInfo, alarmTriggerPI(context))

    return true
}
