package org.lukashian.calendarwidget.main.alarm

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.NotificationManager.IMPORTANCE_HIGH
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SYSTEM_EXEMPTED
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.IBinder
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import org.lukashian.calendarwidget.ACTION_STOP_ALARM_SOUND
import org.lukashian.calendarwidget.Logger
import org.lukashian.calendarwidget.R
import org.lukashian.calendarwidget.REQUEST_CODE_RING_ALARM
import org.lukashian.calendarwidget.REQUEST_CODE_STOP_ALARM_SOUND_FROM_NOTIFICATION
import org.lukashian.calendarwidget.data.loadAlarmBeeps
import org.lukashian.calendarwidget.pi
import org.lukashian.calendarwidget.renderBeeps

class AlarmService : Service() {

    companion object {
        const val ALARM_NOTIFICATION_ID = 1001
        const val ALARM_CHANNEL_ID = "alarm_channel"
    }

    private lateinit var notificationManager: NotificationManager
    private lateinit var audioManager: AudioManager
    private var mediaPlayer: MediaPlayer? = null
    private var vibrator: Vibrator? = null
    private var audioFocusRequest: AudioFocusRequest? = null

    private val logger = Logger(AlarmService::class)

    override fun onCreate() {
        super.onCreate()

        logger.info("AlarmService Created")

        notificationManager = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        audioManager = getSystemService(AUDIO_SERVICE) as AudioManager
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        logger.info("AlarmService Started")

        if (intent?.action == ACTION_STOP_ALARM_SOUND) {
            logger.info("Stop Alarm Sound Requested")
            stopAlarm()
            return START_NOT_STICKY
        }

        logger.info("Start Alarm Sound Requested")

        //Create Notification Channel
        val channel = NotificationChannel(ALARM_CHANNEL_ID, "Alarms", IMPORTANCE_HIGH).apply {
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            setSound(null, null)
            enableVibration(false) //Don't conflict with Vibrator
        }
        notificationManager.createNotificationChannel(channel)

        // Create the Intent for full-screen Ring Activity
        val ringPI = pi(PendingIntent::getActivity, applicationContext,
            iReceiverClass = AlarmRingActivity::class.java,
            iFlags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP,
            piRequestCode = REQUEST_CODE_RING_ALARM
        )

        //Create the Intent for stopping the Alarm Sound
        val stopSoundPI = pi(PendingIntent::getService, applicationContext,
            iReceiverClass = AlarmService::class.java,
            iAction = ACTION_STOP_ALARM_SOUND,
            piRequestCode = REQUEST_CODE_STOP_ALARM_SOUND_FROM_NOTIFICATION
        )

        // Build the notification with the full-screen intent attached
        val builder = NotificationCompat.Builder(applicationContext, ALARM_CHANNEL_ID)
            .setSmallIcon(R.drawable.alarm_ring)
            .setContentTitle("Lukashian Alarm - ${renderBeeps(applicationContext.loadAlarmBeeps())} beeps")
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setFullScreenIntent(ringPI, true)
            .setAutoCancel(false)
            .setSound(null)
            .setDeleteIntent(stopSoundPI) //Swipe away
            .addAction(R.drawable.alarm_off, "Dismiss", stopSoundPI) //Dismiss button

        //Show the notification to the user
        startForeground(ALARM_NOTIFICATION_ID, builder.build(), FOREGROUND_SERVICE_TYPE_SYSTEM_EXEMPTED)

        //Initialize Audio Attributes
        val audioAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        //Request Audio Focus
        val audioManager = getSystemService(AUDIO_SERVICE) as AudioManager
        audioFocusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
            .setAudioAttributes(audioAttributes)
            .setAcceptsDelayedFocusGain(false)
            .build()
        audioManager.requestAudioFocus(audioFocusRequest!!)

        //Sound the Alarm
        mediaPlayer = MediaPlayer().apply {
            setAudioAttributes(audioAttributes)
            setDataSource(applicationContext,
                RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                    ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                    ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            )
            isLooping = true
            prepare()
            start()
        }

        //Vibrate
        val vibratorManager = getSystemService(VIBRATOR_MANAGER_SERVICE) as VibratorManager
        vibrator = vibratorManager.defaultVibrator
        if (vibrator?.hasVibrator() == true) {
            // Pattern: 0ms delay, vibrate 500ms, pause 500ms (repeat starting at index 0)
            val timings = longArrayOf(0, 500, 500)
            val amplitudes = intArrayOf(0, VibrationEffect.DEFAULT_AMPLITUDE, 0)
            val effect = VibrationEffect.createWaveform(timings, amplitudes, 0)
            val attributes = VibrationAttributes.Builder()
                .setUsage(VibrationAttributes.USAGE_ALARM)
                .build()
            vibrator?.vibrate(effect, attributes)
        }

        return START_STICKY
    }

    private fun stopAlarm() {
        mediaPlayer?.apply {
            if (isPlaying) {
                stop()
            }
            release()
        }
        mediaPlayer = null
        audioFocusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
        vibrator?.cancel()

        stopSelf()
    }

    override fun onDestroy() {
        logger.info("AlarmService Destroyed")

        stopAlarm()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
