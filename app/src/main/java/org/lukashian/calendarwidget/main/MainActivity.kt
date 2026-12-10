package org.lukashian.calendarwidget.main

import android.Manifest
import android.app.AlarmManager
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
import org.lukashian.calendarwidget.databinding.MainBinding
import org.lukashian.calendarwidget.main.alarm.alarmTriggerPI
import org.lukashian.calendarwidget.main.alarm.scheduleAlarm
import org.lukashian.calendarwidget.model.Instance
import org.lukashian.calendarwidget.renderBeeps

class MainActivity : AppCompatActivity() {

    private val logger = Logger(MainActivity::class)

    private lateinit var prefs: SharedPreferences
    private lateinit var binding: MainBinding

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
            Manifest.permission.VIBRATE,
            Manifest.permission.FOREGROUND_SERVICE,
            Manifest.permission.FOREGROUND_SERVICE_SYSTEM_EXEMPTED,
            Manifest.permission.RECEIVE_BOOT_COMPLETED
        ).filter { ContextCompat.checkSelfPermission(this, it) != PERMISSION_GRANTED }
         .takeIf { it.isNotEmpty() }
         ?.let { registerForActivityResult(RequestMultiplePermissions(), {}).launch(it.toTypedArray()) }

        //Initialize UI
        binding = MainBinding.inflate(layoutInflater)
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
        val saveBeeps: () -> Boolean = {
            val rawText = binding.alarmBeepsText.text.toString()
            logger.info("Alarm Beeps entered: $rawText")

            val existingBeeps = loadAlarmBeeps()
            val beeps = rawText.toIntOrNull()?.takeIf { it in 0..9999 } ?: existingBeeps

            binding.alarmBeepsText.setText(renderBeeps(beeps))
            binding.alarmBeepsText.clearFocus()
            WindowCompat.getInsetsController(window, binding.alarmBeepsText).hide(WindowInsetsCompat.Type.ime()) //Hide keyboard

            val beepsChanged = beeps != existingBeeps
            if (beepsChanged) {
                saveAlarmBeeps(beeps)
            }
            beepsChanged
        }
        binding.alarmBeepsText.setOnEditorActionListener { _, actionId, event ->
            val isSoftDone = actionId == EditorInfo.IME_ACTION_DONE
            val isHardwareEnter = event != null &&
                    event.action == KeyEvent.ACTION_DOWN &&
                    (event.keyCode == KeyEvent.KEYCODE_ENTER || event.keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER)

            if (isSoftDone || isHardwareEnter) {
                val beepsChanged = saveBeeps()
                if (beepsChanged) {
                    //If already enabled, process it, otherwise, turn it on and let switch process it
                    if (loadAlarmEnabled()) processUserAction() else binding.alarmEnabledSwitch.isChecked = true
                }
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
            saveBeeps()
            saveAlarmInstance(chosenInstance)

            //If already enabled, process it, otherwise, turn it on and let switch process it
            if (loadAlarmEnabled()) processUserAction() else binding.alarmEnabledSwitch.isChecked = true
        }
        binding.alarmEnabledSwitch.setOnCheckedChangeListener { _, checked ->
            logger.info("Alarm enabled set: $checked")
            saveBeeps()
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
            val beepsString = renderBeeps(loadAlarmBeeps())
            Toast.makeText(this, "Alarm set for $beepsString", Toast.LENGTH_SHORT).show()
        } else {
            scheduleCalendarInfoUpdate(this)
            Toast.makeText(this, "Cannot set alarm because calendar data could not be retrieved", Toast.LENGTH_LONG).show()
            saveAlarmEnabled(false)
            binding.alarmEnabledSwitch.isChecked = false
        }
    }
}
