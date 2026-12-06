package org.lukashian.calendarwidget.main

import android.Manifest
import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager.PERMISSION_GRANTED
import android.os.Bundle
import android.view.KeyEvent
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
import org.lukashian.calendarwidget.data.DEFAULT_ALARM_INSTANCE
import org.lukashian.calendarwidget.data.PREFS_KEY
import org.lukashian.calendarwidget.data.alarmEnabled
import org.lukashian.calendarwidget.data.loadAlarmBeeps
import org.lukashian.calendarwidget.data.loadAlarmEnabled
import org.lukashian.calendarwidget.data.loadAlarmInstance
import org.lukashian.calendarwidget.data.saveAlarmBeeps
import org.lukashian.calendarwidget.data.saveAlarmEnabled
import org.lukashian.calendarwidget.data.saveAlarmInstance
import org.lukashian.calendarwidget.data.scheduleCalendarInfoUpdate
import org.lukashian.calendarwidget.databinding.LukashianMainBinding
import org.lukashian.calendarwidget.model.Instance
import org.lukashian.calendarwidget.renderBeeps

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
            Manifest.permission.FOREGROUND_SERVICE_MEDIA_PLAYBACK,
            Manifest.permission.RECEIVE_BOOT_COMPLETED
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
        binding.alarmBeepsText.setOnEditorActionListener { view, actionId, event ->
            val isSoftDone = actionId == EditorInfo.IME_ACTION_DONE
            val isHardwareEnter = event != null &&
                    event.action == KeyEvent.ACTION_DOWN &&
                    (event.keyCode == KeyEvent.KEYCODE_ENTER || event.keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER)

            if (isSoftDone || isHardwareEnter) {
                val rawText = binding.alarmBeepsText.text.toString()
                logger.info("Alarm Beeps entered: $rawText")

                val existingBeeps = loadAlarmBeeps()
                val beeps = rawText.toIntOrNull()?.takeIf { it in 0..9999 } ?: existingBeeps

                binding.alarmBeepsText.setText(renderBeeps(beeps))

                if (beeps != existingBeeps) {
                    saveAlarmBeeps(beeps)
                    processUserAction()
                }

                view.clearFocus()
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
        val enabled = loadAlarmEnabled()

        //Unschedule Alarm
        if (!enabled) {
            if (fromSwitch) { //We don't want to show this after editing the beeps or instance while disabled
                Toast.makeText(this, "Alarm disabled", Toast.LENGTH_SHORT).show()
            }
            logger.info("Cancelling alarm")
            val alarmManager = this.getSystemService(ALARM_SERVICE) as AlarmManager
            alarmManager.cancel(alarmTriggerPI(this))
            return
        }

        //Schedule Alarm
        val scheduled = scheduleAlarm(this)
        if (scheduled) {
            //TODO: test toast pixellation on real device, if needed, replace with small rounded TextView layout inside
            // a PopupWindow and dismiss it after ~2 seconds using view.postDelayed({ popup.dismiss() }, 2000).
            val beepsString = renderBeeps(loadAlarmBeeps())
            Toast.makeText(this, "Alarm set for $beepsString", Toast.LENGTH_SHORT).show()
        } else {
            scheduleCalendarInfoUpdate(this)
            Toast.makeText(this, "Cannot set alarm because calendar data could not be retrieved", Toast.LENGTH_LONG).show()
            saveAlarmEnabled(false)
            binding.alarmEnabledSwitch.isChecked = false
        }



        //TODO: coderabbit
        //TODO: test every code path with test track build on own phone (check whether users need to reinstall widgets)
        //TODO: if needed: Tell existing users that they have to re-add their widgets (from email + dineke)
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
