package com.example.register

import android.app.TimePickerDialog
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.ImageButton
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.switchmaterial.SwitchMaterial
import com.google.android.material.textfield.TextInputEditText
import java.io.*
import java.text.SimpleDateFormat
import java.util.*
import java.util.concurrent.Executor

class UnifiedSettingsActivity : BaseActivity() {

    private lateinit var settingsManager: SettingsManager
    private var notificationHour: Int = 14
    private var notificationMinute: Int = 0
    private lateinit var executor: Executor
    private lateinit var biometricPrompt: BiometricPrompt
    private lateinit var promptInfo: BiometricPrompt.PromptInfo

    private val createBackupLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == RESULT_OK) {
            result.data?.data?.let { uri ->
                if (BackupRestoreManager(this).backupData(uri)) {
                    Toast.makeText(this, "Full backup created successfully!", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(this, "Backup failed!", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private val restoreBackupLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == RESULT_OK) {
            result.data?.data?.let { uri ->
                if (BackupRestoreManager(this).restoreData(uri)) {
                    showRestartDialog()
                } else {
                    Toast.makeText(this, "Restore failed!", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private fun showRestartDialog() {
        AlertDialog.Builder(this)
            .setTitle("Restore Successful")
            .setMessage("Data restored successfully. The app needs to restart to apply changes.")
            .setPositiveButton("Restart") { _, _ ->
                val intent = Intent(this, SplashActivity::class.java)
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                startActivity(intent)
                Runtime.getRuntime().exit(0)
            }
            .setCancelable(false)
            .show()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_unified_settings)

        settingsManager = SettingsManager(this)
        executor = ContextCompat.getMainExecutor(this)

        val toolbar = findViewById<MaterialToolbar>(R.id.toolbar)
        setSupportActionBar(toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        toolbar.setNavigationOnClickListener { finish() }

        val etSchoolName = findViewById<TextInputEditText>(R.id.etSchoolName)
        val etTeacherName = findViewById<TextInputEditText>(R.id.etTeacherName)
        val etContactNumber = findViewById<TextInputEditText>(R.id.etContactNumber)
        val etFinePerAbsentee = findViewById<TextInputEditText>(R.id.etFinePerAbsentee)
        val switchSkipSunday = findViewById<SwitchMaterial>(R.id.switchSkipSunday)
        val switchSkipSaturday = findViewById<SwitchMaterial>(R.id.switchSkipSaturday)
        val btnSetTime = findViewById<Button>(R.id.btnSetTime)
        val etThreshold = findViewById<TextInputEditText>(R.id.etConsecutiveAbsentThreshold)
        val etSmsTemplate = findViewById<TextInputEditText>(R.id.etSmsTemplate)
        val switchSendSms = findViewById<SwitchMaterial>(R.id.switchSendSms)
        val switchBiometric = findViewById<SwitchMaterial>(R.id.switchBiometric)
        val switchClassReminders = findViewById<SwitchMaterial>(R.id.switchClassReminders)
        val btnSave = findViewById<Button>(R.id.btnSave)
        val btnBackup = findViewById<Button>(R.id.btnBackup)
        val btnRestore = findViewById<Button>(R.id.btnRestore)

        val btnEnglishTemplate = findViewById<Button>(R.id.btnEnglishTemplate)
        val btnUrduTemplate = findViewById<Button>(R.id.btnUrduTemplate)

        findViewById<ImageButton>(R.id.btnThemeBlue).setOnClickListener { changeTheme("blue") }
        findViewById<ImageButton>(R.id.btnThemeGreen).setOnClickListener { changeTheme("green") }
        findViewById<ImageButton>(R.id.btnThemePurple).setOnClickListener { changeTheme("purple") }
        findViewById<ImageButton>(R.id.btnThemeRed).setOnClickListener { changeTheme("red") }
        findViewById<ImageButton>(R.id.btnThemeOrange).setOnClickListener { changeTheme("orange") }

        // Load existing values
        etSchoolName.setText(settingsManager.schoolName)
        etTeacherName.setText(settingsManager.teacherName)
        etContactNumber.setText(settingsManager.contactNumber)
        etFinePerAbsentee.setText(settingsManager.finePerAbsentee.toString())
        switchSkipSunday.isChecked = settingsManager.skipSunday
        switchSkipSaturday.isChecked = settingsManager.skipSaturday
        notificationHour = settingsManager.notificationHour
        notificationMinute = settingsManager.notificationMinute
        btnSetTime.text = "Notification Time: ${settingsManager.getNotificationTime()}"
        etThreshold.setText(settingsManager.consecutiveAbsentThreshold.toString())
        etSmsTemplate.setText(settingsManager.smsTemplate)
        switchSendSms.isChecked = settingsManager.sendSmsDefault
        switchBiometric.isChecked = settingsManager.biometricEnabled
        switchClassReminders.isChecked = settingsManager.classReminders

        btnEnglishTemplate.setOnClickListener {
            etSmsTemplate.setText("Dear Parent, your child {name} has been marked {status} at {school} on {date}")
        }

        btnUrduTemplate.setOnClickListener {
            etSmsTemplate.setText("محترم والدین، آپ کا بچہ {نام} اسکول {اسکول} سے مورخہ {تاریخ} کو {صورتحال} ہے۔")
        }

        // Biometric Prompt Setup
        biometricPrompt = BiometricPrompt(this, executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    super.onAuthenticationError(errorCode, errString)
                    if (!settingsManager.biometricEnabled) {
                        switchBiometric.isChecked = false
                    }
                    Toast.makeText(applicationContext, "Authentication error: $errString", Toast.LENGTH_SHORT).show()
                }

                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    super.onAuthenticationSucceeded(result)
                    Toast.makeText(applicationContext, "Identity verified", Toast.LENGTH_SHORT).show()
                }

                override fun onAuthenticationFailed() {
                    super.onAuthenticationFailed()
                    if (!settingsManager.biometricEnabled) {
                        switchBiometric.isChecked = false
                    }
                    Toast.makeText(applicationContext, "Authentication failed", Toast.LENGTH_SHORT).show()
                }
            })

        promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle("Verify Identity")
            .setSubtitle("Confirm fingerprint or PIN to enable security")
            .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.DEVICE_CREDENTIAL)
            .build()

        switchBiometric.setOnCheckedChangeListener { _, isChecked ->
            if (isChecked && !settingsManager.biometricEnabled) {
                biometricPrompt.authenticate(promptInfo)
            }
        }

        btnSetTime.setOnClickListener {
            TimePickerDialog(this, { _, hour, minute ->
                notificationHour = hour
                notificationMinute = minute
                val calendar = Calendar.getInstance().apply {
                    set(Calendar.HOUR_OF_DAY, hour)
                    set(Calendar.MINUTE, minute)
                }
                val timeStr = SimpleDateFormat("hh:mm a", Locale.getDefault()).format(calendar.time)
                btnSetTime.text = "Notification Time: $timeStr"
            }, notificationHour, notificationMinute, false).show()
        }

        btnSave.setOnClickListener {
            settingsManager.schoolName = etSchoolName.text.toString().trim()
            settingsManager.teacherName = etTeacherName.text.toString().trim()
            settingsManager.contactNumber = etContactNumber.text.toString().trim()
            settingsManager.finePerAbsentee = etFinePerAbsentee.text.toString().toIntOrNull() ?: 0
            settingsManager.skipSunday = switchSkipSunday.isChecked
            settingsManager.skipSaturday = switchSkipSaturday.isChecked
            settingsManager.notificationHour = notificationHour
            settingsManager.notificationMinute = notificationMinute
            settingsManager.consecutiveAbsentThreshold = etThreshold.text.toString().toIntOrNull() ?: 3
            settingsManager.smsTemplate = etSmsTemplate.text.toString().trim()
            settingsManager.sendSmsDefault = switchSendSms.isChecked
            settingsManager.biometricEnabled = switchBiometric.isChecked
            settingsManager.classReminders = switchClassReminders.isChecked

            if (settingsManager.classReminders) {
                ClassReminderHelper.scheduleClassReminders(this)
            }

            Toast.makeText(this, "All settings saved successfully!", Toast.LENGTH_SHORT).show()
            finish()
        }

        btnBackup.setOnClickListener {
            val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "application/zip"
                putExtra(Intent.EXTRA_TITLE, "register_full_backup_${System.currentTimeMillis()}.zip")
            }
            createBackupLauncher.launch(intent)
        }

        btnRestore.setOnClickListener {
            AlertDialog.Builder(this)
                .setTitle("Restore Data")
                .setMessage("Warning: This will overwrite ALL your current app data and settings with the backup file. Do you want to continue?")
                .setPositiveButton("Restore") { _, _ ->
                    val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                        addCategory(Intent.CATEGORY_OPENABLE)
                        type = "application/zip"
                    }
                    restoreBackupLauncher.launch(intent)
                }
                .setNegativeButton("Cancel", null)
                .show()
        }
    }

    private fun changeTheme(color: String) {
        settingsManager.themeColor = color
        recreate()
    }

    // Removed performBackup and performRestore as they are replaced by BackupRestoreManager
}