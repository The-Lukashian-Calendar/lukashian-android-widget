package org.lukashian.calendarwidget.main

import android.Manifest
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager.PERMISSION_GRANTED
import android.os.Bundle
import android.view.inputmethod.EditorInfo
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import org.lukashian.calendarwidget.ACTION_TRIGGER_ALARM
import org.lukashian.calendarwidget.Logger
import org.lukashian.calendarwidget.R
import org.lukashian.calendarwidget.REQUEST_CODE_SHOW_MAIN_ACTIVITY
import org.lukashian.calendarwidget.REQUEST_CODE_TRIGGER_ALARM
import org.lukashian.calendarwidget.data.DEFAULT_ALARM_INSTANCE
import org.lukashian.calendarwidget.data.PREFS_KEY
import org.lukashian.calendarwidget.data.alarmEnabled
import org.lukashian.calendarwidget.data.loadAlarmBeeps
import org.lukashian.calendarwidget.data.loadAlarmEnabled
import org.lukashian.calendarwidget.data.loadAlarmInstance
import org.lukashian.calendarwidget.data.saveAlarmBeeps
import org.lukashian.calendarwidget.data.saveAlarmEnabled
import org.lukashian.calendarwidget.data.saveAlarmInstance
import org.lukashian.calendarwidget.databinding.LukashianMainBinding
import org.lukashian.calendarwidget.model.Instance
import org.lukashian.calendarwidget.pi
import org.lukashian.calendarwidget.renderBeeps
import java.time.ZonedDateTime

class LukashianMainActivity : AppCompatActivity() {

    private val logger = Logger(LukashianMainActivity::class)

    private lateinit var prefs: SharedPreferences
    private lateinit var binding: LukashianMainBinding

    private val prefListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == alarmEnabled()) {
            binding.alarmEnabledSwitch.isChecked = loadAlarmEnabled()
        }
    }

    override fun onCreate(icicle: Bundle?) {
        super.onCreate(icicle)

        logger.info("Main Activity Created")

        //Request permissions
        listOf(
            Manifest.permission.INTERNET,
            Manifest.permission.POST_NOTIFICATIONS,
            Manifest.permission.USE_EXACT_ALARM,
            Manifest.permission.USE_FULL_SCREEN_INTENT,
            Manifest.permission.FOREGROUND_SERVICE,
            Manifest.permission.FOREGROUND_SERVICE_MEDIA_PLAYBACK
        ).filter { ContextCompat.checkSelfPermission(this, it) != PERMISSION_GRANTED }
         .takeIf { it.isNotEmpty() }
         ?.let { registerForActivityResult(RequestMultiplePermissions(), {}).launch(it.toTypedArray()) }

        //Initialize UI
        binding = LukashianMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        prefs = getSharedPreferences(PREFS_KEY, MODE_PRIVATE)
        prefs.registerOnSharedPreferenceChangeListener(prefListener)

        //Set current values
        binding.alarmBeepsText.setText(renderBeeps(loadAlarmBeeps()))
        binding.alarmEnabledSwitch.isChecked = loadAlarmEnabled()
        when (loadAlarmInstance()) {
            Instance.EARTH -> binding.alarmInstanceRadioGroup.check(R.id.alarmRadioButtonEarth)
            Instance.MARS -> binding.alarmInstanceRadioGroup.check(R.id.alarmRadioButtonMars)
        }

        //Listeners
        binding.alarmBeepsText.setOnFocusChangeListener { view, hasFocus ->
            if (hasFocus) { //User goes to textfield
                view.post { //Show keyboard
                    WindowCompat.getInsetsController(window, view).show(WindowInsetsCompat.Type.ime())
                }
            } else { //User leaves textfield
                val rawText = binding.alarmBeepsText.text.toString()
                logger.info("Alarm Beeps entered: $rawText")

                val existingBeeps = loadAlarmBeeps()
                val beeps = rawText.toIntOrNull()?.takeIf { it in 0..<9999 } ?: existingBeeps

                binding.alarmBeepsText.setText(renderBeeps(beeps))

                if (beeps != existingBeeps) {
                    saveAlarmBeeps(beeps)
                    processUserAction()
                }
            }
        }
        binding.alarmBeepsText.setOnEditorActionListener { view, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE) { //User taps done on the keyboard
                view.clearFocus() //So that the focus change listener fires
                WindowCompat.getInsetsController(window, view).hide(WindowInsetsCompat.Type.ime()) //Hide keyboard
                true
            } else {
                false
            }
        }
        binding.alarmInstanceRadioGroup.setOnCheckedChangeListener { _, checkedId ->
            val chosenInstance = when (checkedId) {
                R.id.alarmRadioButtonEarth -> Instance.EARTH
                R.id.alarmRadioButtonMars -> Instance.MARS
                else -> DEFAULT_ALARM_INSTANCE
            }
            logger.info("Alarm Instance chosen: $chosenInstance")
            saveAlarmInstance(chosenInstance)
            processUserAction()
        }
        binding.alarmEnabledSwitch.setOnCheckedChangeListener { _, checked ->
            logger.info("Alarm enabled set: $checked")
            saveAlarmEnabled(checked)
            processUserAction(fromSwitch = true)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        prefs.unregisterOnSharedPreferenceChangeListener(prefListener)
    }

    private fun processUserAction(fromSwitch: Boolean = false) {
        val beeps = loadAlarmBeeps()
        val instance = loadAlarmInstance()
        val enabled = loadAlarmEnabled()

        val alarmManager = applicationContext.getSystemService(ALARM_SERVICE) as AlarmManager

        val triggerPI = pi(PendingIntent::getBroadcast, applicationContext,
            iReceiverClass = AlarmReceiver::class.java,
            iAction = ACTION_TRIGGER_ALARM,
            piRequestCode = REQUEST_CODE_TRIGGER_ALARM
        )

        if (!enabled) {
            if (fromSwitch) { //We don't want to show this after editing the beeps while disabled
                Toast.makeText(applicationContext, "Alarm disabled", Toast.LENGTH_SHORT).show()
            }
            logger.info("Cancelling alarm")
            alarmManager.cancel(triggerPI)
            return
        }

        /*
        TODO
        -First, figure out which lukashian day the alarm will be, either today or tomo, by comparing with current beeps
            -Utility function for getting current beeps, to share with widget?
        -Then, you now day and proportion of day when the alarm should go off, this then easily translates into an offset based on json data
        -This can then be translated into a UTC timestamp for the alarm
        -See WidgetRenderer.showLoading for which cases we have to handle in context of the alarm
            -Use Toast "Cannot set alarm because up-to-date calendar information could not be retrieved"
            -Do this while kicking off reload, just like widget renderer
            -Then immediately return
         */
        val triggerTime = ZonedDateTime.now().plusSeconds(10)

        val showPI = pi(PendingIntent::getActivity, applicationContext,
            iReceiverClass = LukashianMainActivity::class.java,
            piRequestCode = REQUEST_CODE_SHOW_MAIN_ACTIVITY
        )

        val alarmInfo = AlarmManager.AlarmClockInfo(triggerTime.toInstant().toEpochMilli(), showPI)

        alarmManager.setAlarmClock(alarmInfo, triggerPI)

        //TODO: test toast pixellation on real device, if needed, replace with small rounded TextView layout inside
        // a PopupWindow and dismiss it after ~2 seconds using view.postDelayed({ popup.dismiss() }, 2000).
        Toast.makeText(applicationContext, "Alarm set for ${renderBeeps(beeps)}", Toast.LENGTH_SHORT).show()

        //TODO: test every code path with release build on own phone (uninstall play store)
        //TODO: then, upload to test track and reinstall from there, test for a few days
        //TODO: then also Tell existing users that they have to re-add their widgets? (from email + dineke)
    }
}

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
